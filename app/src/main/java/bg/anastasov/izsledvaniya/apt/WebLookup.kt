package bg.anastasov.izsledvaniya.apt

import java.net.URLDecoder
import java.util.Base64

/**
 * Името на лекарството по баркода от търсачка и страница на българска аптека.
 * Тук е само четенето на HTML (без Android), за да се проверява с тестове.
 */
object WebLookup {
    /** Българските аптеки и дрогерии, на които вярваме за името. */
    private val shops = listOf(
        "framar.bg" to "Framar", "sopharmacy.bg" to "SOpharmacy", "remedium.bg" to "Ремедиум", "mareshki" to "Марешки",
        "benu.bg" to "Benu", "subra.bg" to "Субра", "aptekamedea" to "Медея", "pharmnet.bg" to "Pharmnet",
        "zdravnitza" to "Здравница", "epharm.bg" to "ePharm", "apteka.bg" to "Аптека.бг", "lillydrogerie.bg" to "Лили",
        "dm-drogeriemarkt.bg" to "dm", "vitaon.bg" to "Vitaon", "pharmastore.bg" to "Pharmastore", "gpharm" to "Gpharm",
    )

    fun host(url: String): String = url.substringAfter("://", url).substringBefore('/').substringBefore('?').substringBefore(':').lowercase().removePrefix("www.")

    /** Аптека ли е: от списъка или .bg адрес с „apteka/pharm/farm“ в името. */
    fun shopOf(url: String): String? {
        val h = host(url)
        shops.firstOrNull { h.contains(it.first) }?.let { return it.second }
        if (h.endsWith(".bg") && Regex("apte|pharm|farm|lekarstv|drogerie").containsMatchIn(h)) return h
        return null
    }

    fun decode(s: String): String = s
        .replace(Regex("&#x([0-9a-fA-F]+);")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value }
        .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value }
        .replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&nbsp;", " ").replace("&ndash;", "–").replace("&mdash;", "—").replace("&reg;", "®").replace("&trade;", "™")
        .replace("&amp;", "&")

    private fun text(html: String) = decode(html.replace(Regex("<[^>]+>"), " ")).replace(Regex("\\s+"), " ").trim()

    private fun attr(tag: String, name: String): String? =
        Regex("\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE).find(tag)?.let { it.groupValues[2].ifEmpty { it.groupValues[3] } }

    /** Резултатите от DuckDuckGo (html.duckduckgo.com): адрес и заглавие. */
    fun ddgLinks(html: String): List<Pair<String, String>> =
        Regex("<a\\b([^>]*)>(.*?)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(html).mapNotNull { m ->
            val tag = m.groupValues[1]
            if (attr(tag, "class")?.contains("result__a") != true) return@mapNotNull null
            var href = decode(attr(tag, "href") ?: return@mapNotNull null)
            if (href.contains("uddg=")) href = URLDecoder.decode(href.substringAfter("uddg=").substringBefore('&'), "UTF-8")
            if (href.startsWith("//")) href = "https:$href"
            if (!href.startsWith("http") || host(href).endsWith("duckduckgo.com")) null else href to text(m.groupValues[2])
        }.distinctBy { it.first }.toList()

    /** Резултатите от Bing: адрес и заглавие (разопакова и пренасочването bing.com/ck/a). */
    fun bingLinks(html: String): List<Pair<String, String>> =
        Regex("<li[^>]*class=\"b_algo[^\"]*\"[^>]*>.*?<h2[^>]*>\\s*<a\\b([^>]*)>(.*?)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html).mapNotNull { m ->
                var href = decode(attr(m.groupValues[1], "href") ?: return@mapNotNull null)
                if (host(href).endsWith("bing.com") && href.contains("u=a1")) {
                    val enc = href.substringAfter("u=a1").substringBefore('&')
                    href = runCatching { String(Base64.getUrlDecoder().decode(enc.padEnd((enc.length + 3) / 4 * 4, '='))) }.getOrDefault("")
                }
                if (!href.startsWith("http")) null else href to text(m.groupValues[2])
            }.distinctBy { it.first }.toList()

    /** Името на продукта от страницата: <h1>, после og:title, после <title>. */
    fun pageName(html: String): String {
        val h1 = Regex("<h1\\b[^>]*>(.*?)</h1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(html)?.groupValues?.get(1)?.let { text(it) }.orEmpty()
        if (h1.count { it.isLetter() } >= 3 && h1.length <= 140) return h1
        Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }
            .firstOrNull { attr(it, "property") == "og:title" || attr(it, "name") == "og:title" }
            ?.let { attr(it, "content") }?.let { decode(it).trim() }?.takeIf { it.isNotEmpty() }?.let { return it }
        return Regex("<title\\b[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(html)?.groupValues?.get(1)?.let { text(it) }.orEmpty()
    }

    private val junk = Regex(
        "(?iu)(?<![\\p{L}\\d])(цена|цени|купи|купете|поръчай|онлайн|online|аптека|аптеки|pharmacy|доставка|в наличност|наличност|промоция|намаление|отстъпка|безплатна|buy|price)(?![\\p{L}\\d])"
    )

    /** Почиства заглавието: маха името на сайта, „цена“, „купи онлайн“ и подобни. */
    fun clean(title: String, code: String = ""): String {
        val t = decode(title).replace(Regex("[®™©]"), "").replace(Regex("\\s+"), " ").trim()
        val parts = t.split(Regex("\\s+[|–—]\\s+|\\s+-\\s+|\\s*::\\s*|\\s+·\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val site = Regex("(?iu)(\\.bg|\\.com|framar|sopharmacy|remedium|марешки|mareshki|benu|субра|subra|аптек|pharm|drogerie|bing|duckduckgo)")
        val good = parts.filter { p -> !site.containsMatchIn(p) || p.count { it.isLetter() } > 30 }
            .map { p -> junk.replace(p, " ").replace(Regex("^\\s*[:,.]\\s*|\\s*[:,.]\\s*$"), "").replace(Regex("\\s+"), " ").trim() }
            .map { p -> if (code.isNotEmpty()) p.replace(code, "").trim() else p }
            .filter { p -> p.count { it.isLetter() } >= 3 }
        val name = good.firstOrNull() ?: return ""
        // Думите с ГЛАВНИ БУКВИ (от 4 букви нагоре) → малки; IU, D3, B12 и марките остават.
        return name.split(' ').joinToString(" ") { w ->
            val l = w.filter { it.isLetter() }
            if (l.length >= 4 && l == l.uppercase()) w.lowercase() else w
        }.replaceFirstChar { it.uppercase() }
    }

    /** Кои резултати да отворим: аптеките първо, по реда на търсачката. */
    fun pick(links: List<Pair<String, String>>): List<Pair<String, String>> = links.filter { shopOf(it.first) != null }
}
