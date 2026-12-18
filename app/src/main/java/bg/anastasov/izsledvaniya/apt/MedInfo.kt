package bg.anastasov.izsledvaniya.apt

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Справка за лекарство, добавка или хомеопатия: действие, начин на прием, съвети и внимание.
 * Идва от справочника meds.json (вграден + обновява се от GitHub), Open Food Facts по баркод и Уикипедия.
 */
data class Info(
    val id: String = "",
    val kind: String = "",
    val title: String = "",
    val what: String = "",
    val how: String = "",
    val whenTo: String = "",
    val food: String = "",
    val tips: List<String> = emptyList(),
    val warn: List<String> = emptyList(),
    val markers: List<String> = emptyList(),
    val dose: String = "",
    /** От интернет: съставки, количество, марка и откъде е взето. */
    val ingredients: String = "",
    val wiki: String = "",
    val sources: List<Pair<String, String>> = emptyList(),
)

/** Какво се намери по баркода в аптека от търсачката; [sure] = от страница на българска аптека. */
data class WebHit(val name: String, val url: String, val shop: String, val sure: Boolean)

/** Какво се намери по баркода в Open Food Facts. */
data class Product(val name: String, val brand: String, val quantity: String, val ingredients: String, val url: String)

object MedInfo {
    private const val URL_RAW = "https://raw.githubusercontent.com/ivo831012/izsledvaniya/main/meds.json"
    private var items: List<Info> = emptyList()
    private var words: List<Pair<String, Info>> = emptyList()
    private var loaded = false

    private fun file(ctx: Context) = File(ctx.filesDir, "meds.json")

    private fun list(a: JSONArray?) = a?.let { x -> (0 until x.length()).map { x.getString(it) } } ?: emptyList()

    private fun parse(text: String): List<Info> {
        val a = JSONObject(text).getJSONArray("items")
        val out = ArrayList<Info>()
        val w = ArrayList<Pair<String, Info>>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val it = Info(
                o.optString("id"), o.optString("kind"), o.optString("title"), o.optString("what"), o.optString("how"),
                o.optString("when"), o.optString("food"), list(o.optJSONArray("tips")), list(o.optJSONArray("warn")),
                list(o.optJSONArray("markers")), o.optString("dose")
            )
            out += it
            list(o.optJSONArray("words")).forEach { k -> w += k.lowercase() to it }
        }
        words = w.sortedByDescending { it.first.length }
        return out
    }

    fun init(ctx: Context) {
        if (loaded) return
        val f = file(ctx)
        val text = if (f.exists()) f.readText() else runCatching { ctx.assets.open("meds.json").bufferedReader().use { it.readText() } }.getOrNull()
        text?.let { t -> runCatching { items = parse(t) } }
        loaded = true
    }

    /** Обновява справочника от GitHub (веднъж на ден е достатъчно). */
    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val f = file(ctx)
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < 20 * 3600_000L) return@runCatching
            val text = get("$URL_RAW?t=${System.currentTimeMillis() / 3600000}") ?: return@runCatching
            val parsed = parse(text)
            if (parsed.isNotEmpty()) { f.writeText(text); items = parsed }
        }
    }

    private fun hit(name: String, w: String): Boolean {
        if (w.length > 4) return name.contains(w)
        // Къси думи (d3, k2, b12, c30) – само като отделна дума.
        return Regex("(^|[^\\p{L}\\p{N}])" + Regex.escape(w) + "($|[^\\p{L}\\p{N}])").containsMatchIn(name)
    }

    /** Справката от справочника по име (и вид). */
    fun local(ctx: Context, m: Med): Info? {
        init(ctx)
        if (m.kind == MedKind.HOMEO) return items.firstOrNull { it.id == "homeo" }
        val n = (m.name + " " + m.strength).lowercase()
        return words.firstOrNull { (w, _) -> hit(n, w) }?.second
    }

    // ---------- интернет ----------

    private fun get(url: String): String? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 12000; useCaches = false
            setRequestProperty("User-Agent", "Izsledvaniya-Android/1.0 (ivo831012@users.noreply.github.com)")
        }
        if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
    }.getOrNull()

    /** Продукт по баркод: Open Food Facts, Open Beauty Facts, Open Products Facts, после UPCitemdb. */
    suspend fun byBarcode(raw: String): Product? = withContext(Dispatchers.IO) {
        val code = raw.trim().let { if (it.length == 14 && it.startsWith("0")) it.drop(1) else it }
        if (!code.all { it.isDigit() } || code.length !in listOf(8, 12, 13)) return@withContext null
        for (host in listOf("world.openfoodfacts.org", "world.openbeautyfacts.org", "world.openproductsfacts.org")) {
            val text = get("https://$host/api/v2/product/$code.json?fields=product_name,product_name_bg,generic_name,brands,quantity,ingredients_text,ingredients_text_bg") ?: continue
            val p = runCatching {
                val o = JSONObject(text)
                if (o.optInt("status") != 1) return@runCatching null
                val p = o.getJSONObject("product")
                val name = p.optString("product_name_bg").ifBlank { p.optString("product_name") }.ifBlank { p.optString("generic_name") }.trim()
                if (name.isEmpty()) null else Product(
                    name, p.optString("brands").substringBefore(',').trim(), p.optString("quantity").trim(),
                    p.optString("ingredients_text_bg").ifBlank { p.optString("ingredients_text") }.trim().take(600),
                    "https://$host/product/$code"
                )
            }.getOrNull()
            if (p != null) return@withContext p
        }
        // UPCitemdb (безплатно, до 100 търсения на ден).
        get("https://api.upcitemdb.com/prod/trial/lookup?upc=$code")?.let { text ->
            runCatching {
                val it0 = JSONObject(text).optJSONArray("items")?.optJSONObject(0) ?: return@runCatching null
                val title = it0.optString("title").trim()
                if (title.isEmpty()) null else Product(title, it0.optString("brand").trim(), "", it0.optString("description").trim().take(600), "https://www.upcitemdb.com/upc/$code")
            }.getOrNull()
        }
    }

    private const val UA_BROWSER = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    /** Страница като браузър (търсачките и аптеките не отговарят на „роботи“). */
    private fun page(url: String, limit: Int = 800_000): String? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 7000; readTimeout = 9000; useCaches = false; instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA_BROWSER)
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
            setRequestProperty("Accept-Language", "bg-BG,bg;q=0.9,en;q=0.6")
        }
        if (c.responseCode !in 200..299) return@runCatching null
        val bytes = c.inputStream.use { inp ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (out.size() < limit) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
            out.toByteArray()
        }
        val head = String(bytes, 0, minOf(bytes.size, 6000), Charsets.ISO_8859_1)
        val cs = c.contentType?.substringAfter("charset=", "")?.trim()?.trim('"')?.ifEmpty { null }
            ?: Regex("charset=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1) ?: "UTF-8"
        String(bytes, runCatching { charset(cs) }.getOrDefault(Charsets.UTF_8))
    }.getOrNull()

    /**
     * Баркодът в търсачка (DuckDuckGo, после Bing) → първата българска аптека в резултатите → името от страницата ѝ.
     * Ако аптека няма, връща заглавието на първия резултат като несигурно предложение.
     */
    suspend fun byWeb(raw: String): WebHit? = withContext(Dispatchers.IO) {
        val code = raw.trim()
        if (code.length < 8 || !code.all { it.isDigit() }) return@withContext null
        val q = URLEncoder.encode(code, "UTF-8")
        val engines: List<() -> List<Pair<String, String>>> = listOf(
            { page("https://html.duckduckgo.com/html/?q=$q&kl=bg-bg")?.let { WebLookup.ddgLinks(it) }.orEmpty() },
            { page("https://www.bing.com/search?q=$q&cc=bg&setlang=bg")?.let { WebLookup.bingLinks(it) }.orEmpty() },
        )
        var guess: WebHit? = null
        for (engine in engines) {
            val links = runCatching { engine() }.getOrDefault(emptyList())
            for ((url, title) in WebLookup.pick(links).take(3)) {
                val shop = WebLookup.shopOf(url) ?: continue
                val name = page(url)?.let { WebLookup.clean(WebLookup.pageName(it), code) }.orEmpty().ifEmpty { WebLookup.clean(title, code) }
                if (name.isNotEmpty()) return@withContext WebHit(name, url, shop, true)
            }
            if (guess == null) links.firstOrNull()?.let { (u, t) ->
                WebLookup.clean(t, code).takeIf { it.isNotEmpty() }?.let { guess = WebHit(it, u, WebLookup.host(u), false) }
            }
        }
        guess
    }

    /** Кратко описание от българската Уикипедия (по активното вещество или името). */
    suspend fun wiki(term: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        val q = term.trim().split(Regex("\\s+")).take(2).joinToString(" ").trim()
        if (q.length < 3) return@withContext null
        // Търсене → първата статия → резюме.
        val search = get("https://bg.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=1&srsearch=" + URLEncoder.encode(q, "UTF-8"))
            ?: return@withContext null
        val title = runCatching {
            JSONObject(search).getJSONObject("query").getJSONArray("search").getJSONObject(0).getString("title")
        }.getOrNull() ?: return@withContext null
        val sum = get("https://bg.wikipedia.org/api/rest_v1/page/summary/" + URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20"))
            ?: return@withContext null
        runCatching {
            val o = JSONObject(sum)
            if (o.optString("type") == "disambiguation") return@runCatching null
            val ex = o.optString("extract").trim()
            // Само ако статията наистина е за вещество/лекарство/растение.
            val medical = Regex("лекарств|вещество|витамин|минерал|медикамент|антибиотик|хормон|аналгетик|растение|ензим|киселина|добавка|елемент|съединение", RegexOption.IGNORE_CASE).containsMatchIn(ex)
            if (ex.isEmpty() || !medical) null else ex.take(700) to o.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page").orEmpty()
        }.getOrNull()
    }

    /** Всичко за лекарството: справочник + Уикипедия. Пази се в кеша на аптечката. */
    suspend fun full(ctx: Context, m: Med): Info {
        val base = local(ctx, m) ?: Info(title = m.name)
        val term = if (base.id.isNotEmpty() && base.id != "homeo") base.title else m.name
        val w = if (m.kind == MedKind.HOMEO) null else wiki(term)
        val src = ArrayList<Pair<String, String>>()
        if (base.id.isNotEmpty()) src += "Справочник на „Изследвания“" to "https://github.com/ivo831012/izsledvaniya/blob/main/meds.json"
        w?.let { if (it.second.isNotEmpty()) src += "Уикипедия" to it.second }
        return base.copy(wiki = w?.first.orEmpty(), sources = src)
    }

    // ---------- кеш на телефона (за да не се тегли всеки път) ----------

    private fun cacheFile(ctx: Context) = File(ctx.filesDir, "apt_info.json")

    fun cached(ctx: Context, key: String): Info? = runCatching {
        val o = JSONObject(cacheFile(ctx).readText()).optJSONObject(key) ?: return null
        Info(
            o.optString("id"), o.optString("kind"), o.optString("title"), o.optString("what"), o.optString("how"),
            o.optString("when"), o.optString("food"), list(o.optJSONArray("tips")), list(o.optJSONArray("warn")),
            list(o.optJSONArray("markers")), o.optString("dose"), o.optString("ing"), o.optString("wiki"),
            list(o.optJSONArray("src")).mapNotNull { s -> s.split("\t").takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        )
    }.getOrNull()

    fun keep(ctx: Context, key: String, i: Info) = runCatching {
        val f = cacheFile(ctx)
        val root = if (f.exists()) JSONObject(f.readText()) else JSONObject()
        root.put(key, JSONObject().apply {
            put("id", i.id); put("kind", i.kind); put("title", i.title); put("what", i.what); put("how", i.how); put("when", i.whenTo)
            put("food", i.food); put("tips", JSONArray(i.tips)); put("warn", JSONArray(i.warn)); put("markers", JSONArray(i.markers))
            put("dose", i.dose); put("ing", i.ingredients); put("wiki", i.wiki); put("src", JSONArray(i.sources.map { "${it.first}\t${it.second}" }))
        })
        f.writeText(root.toString())
    }

    fun key(m: Med) = m.kind.name + ":" + m.name.trim().lowercase()
}
