package bg.anastasov.izsledvaniya.data

/** Text helpers shared by the parser and the marker index. */
object Text {
    // Cyrillic letters that look like Latin ones: OCR and labs mix them freely.
    private val look = mapOf(
        'а' to 'a', 'в' to 'b', 'е' to 'e', 'к' to 'k', 'м' to 'm', 'н' to 'h', 'о' to 'o',
        'р' to 'p', 'с' to 'c', 'т' to 't', 'у' to 'y', 'х' to 'x', 'ѕ' to 's', 'і' to 'i'
    )

    fun norm(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s.lowercase()) sb.append(look[ch] ?: ch)
        return sb.toString().replace(' ', ' ').replace(Regex("\\s+"), " ").trim()
    }

    fun num(s: String): Double? = s.replace(',', '.').toDoubleOrNull()
}

/** One value read from a result sheet, before and after the user checks it. */
data class Reading(
    val markerId: String,
    val value: Double,
    val unit: String,
    val lo: Double?,
    val hi: Double?,
    val raw: String,
    /** A word result ("отрицателен", "++", "10-12") when the lab did not write a plain number. */
    val text: String? = null
)

class ParsedSheet(val readings: List<Reading>, val date: String?, val lab: String?)

/** Reads marker values out of the plain text of a lab sheet (from a page, a PDF or OCR). */
object Parser {
    private const val NUM = "\\d+(?:[.,]\\d+)?"
    // A value is a number standing on its own, not the "12" in "B12" or the "4" in "fT4".
    private val valueRe = Regex("([<>≤≥]?)\\s*(?<![\\p{L}\\d.,^])($NUM)(?![\\p{L}\\d^])")
    private val rangeRe = Regex("($NUM)\\s*[-–—÷]\\s*($NUM)")
    // Text is normalized, so "до" reads "дo" and "над" reads "haд".
    private val upToRe = Regex("(?:<=|≤|<|д[оo]|up to)\\s*($NUM)")
    private val fromRe = Regex("(?:>=|≥|>|[нh][аa]д)\\s*($NUM)")
    private val unitRe = Regex("^\\s*([a-zA-Zµμ/%*^0-9.ⁿ\\u0400-\\u04FF]{1,14}(?:/[a-zA-Zµμ0-9.\\u0400-\\u04FF]{1,8})?)")
    private val dateRe = Regex("\\b(\\d{1,2})[./-](\\d{1,2})[./-](20\\d{2})\\b")
    private val skip = listOf("директен", "индиректен", "свързан", "несвързан", "direct")

    fun detectLab(text: String): String? {
        val t = text.lowercase()
        return when {
            "цибалаб" in t || "cibalab" in t -> "Цибалаб"
            "рамус" in t || "ramus" in t -> "Рамус"
            "неоклиник" in t || "neoclinic" in t || "neo clinic" in t -> "Неоклиник"
            "щерев" in t || "shterev" in t -> "Д-р Щерев"
            "синево" in t || "synevo" in t -> "Синево"
            "бодимед" in t || "bodimed" in t -> "Бодимед"
            "лина" in t && "лаб" in t -> "ЛинаЛаб"
            else -> null
        }
    }

    private fun iso(m: MatchResult): String? {
        val (d, mo, y) = m.destructured
        val di = d.toInt(); val mi = mo.toInt()
        if (di !in 1..31 || mi !in 1..12) return null
        return "%s-%02d-%02d".format(y, mi, di)
    }

    /** The date the sample was taken: a date on a "взимане/проба" line wins; a birth date never counts. */
    fun detectDate(text: String): String? {
        val lines = text.lines()
        val sampleKeys = listOf("взиман", "вземан", "проба", "пробата", "изследван", "регистрац", "дата на резулт")
        for (l in lines) {
            val low = l.lowercase()
            if ("ражд" in low) continue
            if (sampleKeys.any { it in low }) dateRe.find(l)?.let { m -> iso(m)?.let { return it } }
        }
        for (l in lines) {
            if ("ражд" in l.lowercase()) continue
            dateRe.findAll(l).forEach { m -> iso(m)?.let { return it } }
        }
        return null
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit()

    private val compactCache = HashMap<List<Pair<String, Marker>>, List<Pair<String, Marker>>>()
    private fun compactIndex(index: List<Pair<String, Marker>>) = compactCache.getOrPut(index) {
        index.map { (a, m) -> a.replace(" ", "") to m }.sortedByDescending { it.first.length }
    }

    /**
     * Finds the longest known alias in a normalized line. Spaces are ignored, because PDFs from some labs
     * break words apart ("Левкоц ити", "С ред ен обем"). Returns the marker and where its name ends in the line.
     */
    fun findMarker(nline: String, index: List<Pair<String, Marker>> = Markers.aliasIndex): Pair<Marker, Int>? {
        val sb = StringBuilder(nline.length); val map = ArrayList<Int>(nline.length)
        nline.forEachIndexed { i, ch -> if (ch != ' ') { sb.append(ch); map += i } }
        val c = sb.toString()
        // The name that starts first wins ("HDL-cholesterol" is HDL, not "cholesterol"); on a tie, the longer one.
        var best: Triple<Int, Int, Marker>? = null
        for ((alias, m) in compactIndex(index)) {
            if (alias.isEmpty()) continue
            var from = 0
            while (true) {
                val i = c.indexOf(alias, from)
                if (i < 0) break
                val e = i + alias.length
                // Word edges are checked in the real line, where the spaces still are.
                val s0 = map[i]; val e0 = map[e - 1] + 1
                val okStart = s0 == 0 || !nline[s0 - 1].isLetter()
                val okEnd = e0 >= nline.length || !nline[e0].isLetter() || !alias.last().isLetter()
                if (okStart && okEnd) {
                    val b = best
                    if (b == null || s0 < b.first || s0 == b.first && e0 > b.second) best = Triple(s0, e0, m)
                    break
                }
                from = i + 1
            }
        }
        val b = best ?: return null
        if (b.third.id == "bil" && skip.any { Text.norm(it).replace(" ", "") in c }) return null
        return b.third to b.second
    }

    private val urineWords = listOf("урин", "urine", "седимент", "sediment")
    private val otherSections = listOf("хематолог", "hematolog", "haematolog", "биохим", "biochem", "хормон", "метаболит", "metabolit",
        "вирусолог", "virolog", "витамини", "имунолог", "серолог", "коагулац")

    fun parse(text: String): ParsedSheet {
        // "20.10^6" on sperm sheets means "20 million": keep the 20.
        val clean = text.replace(Regex("(\\d+)[.,]10\\^\\d+"), "$1")
        val lines = clean.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val found = LinkedHashMap<String, Reading>()
        val sperm = lines.any { "спермограм" in it.lowercase().replace(" ", "") }
        var urine = false
        val used = HashSet<Int>()
        for ((idx, line) in lines.withIndex()) {
            val n = Text.norm(line)
            val low = line.lowercase().replace(" ", "")
            if (sperm) {
                val hit = findMarker(n, Markers.spermIndex)
                if (hit != null) {
                    val (m, end) = hit
                    if (!found.containsKey(m.id)) readRest(m, n.substring(end), line)?.let { found[m.id] = fixRef(m, it); used += idx }
                    continue
                }
            }
            // Section headers switch the meaning of words like "глюкоза" and "левкоцити".
            val uHit = findMarker(n, Markers.urineIndex)
            if (urineWords.any { it in low } && (uHit == null || uHit.first.id == "u_sed" && !hasValue(n.substring(uHit.second)))) { urine = true; continue }
            if (otherSections.any { it in low } && findMarker(n) == null) { urine = false; continue }
            if (urine && uHit != null) {
                val (m, end) = uHit
                if (found.containsKey(m.id)) continue
                var rest = n.substring(end)
                var k = idx + 1
                while (!hasValue(rest) && k < lines.size && k <= idx + 2) {
                    val next = Text.norm(lines[k]); if (findMarker(next, Markers.urineIndex) != null) break
                    rest += " " + next; k++
                }
                readUrine(m, rest, line)?.let { found[m.id] = it; used += idx }
                continue
            }
            var (marker0, end) = findMarker(n) ?: continue
            // "Средна концентрация на хемоглобин" starts both MCH and MCHC; the code on the next line decides.
            if (marker0.id == "mch" || marker0.id == "mchc") {
                val here = n.replace(" ", "")
                val both = if ("mch" in here) here else (here + (lines.getOrNull(idx + 1)?.let { Text.norm(it) } ?: "").replace(" ", ""))
                if ("mchc" in both) marker0 = Markers.byId["mchc"]!! else if ("mch" in both) marker0 = Markers.byId["mch"]!!
            }
            // The rest of the line after the name; values sometimes sit on the next line or two.
            var rest = n.substring(end)
            var k = idx + 1
            while (valueRe.find(clean(rest)) == null && k < lines.size && k <= idx + 2) {
                val next = Text.norm(lines[k])
                val nm = findMarker(next)
                if (nm != null && found.containsKey(nm.first.id).not()) break
                rest += " " + next; k++
            }
            var r = readRest(marker0, rest, line) ?: continue
            if (r.lo == null && r.hi == null) {
                var extra = ""
                var j = k
                while (j < lines.size && j <= k + 1) {
                    val nx = Text.norm(lines[j])
                    if (findMarker(nx) != null) break
                    extra += " " + nx
                    if ("референт" in lines[j].lowercase() || rangeRe.containsMatchIn(nx)) {
                        readRest(marker0, rest + " " + extra, line)?.let { if (it.lo != null || it.hi != null) r = it }
                        break
                    }
                    j++
                }
            }
            var marker = marker0
            // Percent or count? "NEU #", "abs count", "-бр." mean the count.
            Markers.diffAbs[marker.id]?.let { absId ->
                val tail = (n.substring(end) + " " + rest).lowercase()
                val isPct = "%" in n || r.unit == "%"
                val isAbs = !isPct && ("#" in tail || "abs" in tail || "бp" in tail || r.unit.equals("G/L", true) || r.unit.contains("10^9"))
                if (isAbs) { marker = Markers.byId[absId]!!; r = r.copy(markerId = absId, unit = "G/L") }
            }
            if (found.containsKey(marker.id)) continue
            found[marker.id] = r; used += idx
        }
        // Anything else that looks like "name  value  unit  low - high" is kept under the lab's own name.
        for ((idx, line) in lines.withIndex()) {
            if (idx in used) continue
            val n = Text.norm(line)
            if (findMarker(n) != null || findMarker(n, Markers.urineIndex) != null) continue
            readUnknown(line)?.let { r -> if (!found.containsKey(r.markerId)) found[r.markerId] = r }
        }
        return ParsedSheet(found.values.toList(), detectDate(clean), detectLab(clean))
    }

    private fun fixRef(m: Marker, r: Reading): Reading =
        if (m.refLo != null || m.refHi != null) r.copy(lo = m.refLo, hi = m.refHi) else r

    // Qualitative urine results, written after normalizing (so in look-alike Latin).
    private val okWords = listOf("(-) negative", "(-)negative", "negative", "neg", "отрицателен", "normal", "нормален", "неувеличен",
        "none", "не се откриват", "not detected", "ед. ерит", "единични").map { Text.norm(it) }
    private val badWords = listOf("positive", "pos", "положителен", "увеличен").map { Text.norm(it) }
    private val urineNum = Regex("(?<![\\p{L}\\d.,])(\\+{0,4}\\d+(?:[.,]\\d+)?(?:\\s*-\\s*\\d+(?:[.,]\\d+)?)?|\\+{1,4}(?!\\)))(?![\\p{L}\\d])")

    private fun hasValue(rest: String): Boolean =
        urineNum.containsMatchIn(rest) || okWords.any { it in rest } || badWords.any { it in rest }

    /** Urine values are often words: "neg", "(-) negative", "неувеличен", "++", or a range like "10-12". */
    private fun readUrine(m: Marker, restIn: String, raw: String): Reading? {
        // Drop the English name and "(spot urine)": keep what follows the first word that is a value.
        val rest = restIn.replace(Regex("д\\s+[оo](?=\\s*\\d)"), "дo").replace(Regex("\\(spot urine\\)|spot urine|\\burine\\b"), " ")
        var bestPos = Int.MAX_VALUE; var text: String? = null; var value = 0.0; var endPos = 0
        for (w in okWords + badWords) {
            val i = rest.indexOf(w)
            if (i in 0 until bestPos && (i == 0 || !rest[i - 1].isLetter())) {
                bestPos = i; endPos = i + w.length
                text = when {
                    w in badWords -> "положителен"
                    w.contains("ед") || w.contains("единич") -> "единични"
                    w.contains("none") || w.contains("не") && w.contains("откр") || w.contains("detected") -> "не се откриват"
                    w.contains("norm") || w.contains("увелич") || w.contains("hopm") || w.contains("heyb") -> "в норма"
                    else -> "отрицателен"
                }
                value = if (w in badWords) 1.0 else 0.0
            }
        }
        urineNum.find(rest)?.let { nm ->
            if (nm.range.first < bestPos) {
                bestPos = nm.range.first; endPos = nm.range.last + 1
                val t = nm.groupValues[1].replace(" ", "")
                val nums = Regex("\\d+(?:[.,]\\d+)?").findAll(t).mapNotNull { Text.num(it.value) }.toList()
                value = nums.maxOrNull() ?: 0.0
                text = if (t.startsWith("+") || t.contains("-")) t else null
                if (t.all { it == '+' }) { value = t.length.toDouble(); text = t }
            }
        }
        if (bestPos == Int.MAX_VALUE) return null
        val after = rest.substring(endPos)
        var lo: Double? = null; var hi: Double? = null
        // The reference column: "4.5-8.0", "до 3 на поле", "<4/поле".
        val rr = rangeRe.find(after); val up = upToRe.find(after); val fr = fromRe.find(after)
        val first = listOfNotNull(rr, up, fr).minByOrNull { it.range.first }
        when (first) {
            null -> {}
            rr -> { lo = Text.num(rr!!.groupValues[1]); hi = Text.num(rr.groupValues[2]) }
            up -> hi = Text.num(up!!.groupValues[1])
            fr -> lo = Text.num(fr!!.groupValues[1])
        }
        if (text != null && text!!.first().isLetter()) { lo = null; hi = null }
        if (text != null && text!!.startsWith("+")) { lo = null; hi = null }
        return Reading(m.id, value, "", lo, hi, raw, text)
    }

    /** "25(OH)" in a vitamin D name is not a value; a spaced "д о" is "до". */
    private fun clean(s: String) = s.replace(Regex("д\\s+[оo](?=\\s*\\d)"), "дo").replace(Regex("\\(?25[- ]?\\(?[o0]h\\)?\\)?"), " ")

    private fun readRest(marker: Marker, restIn: String, raw: String): Reading? {
        // Drop a leading flag such as "(h)" or "*" that some labs put before the value.
        val rest = clean(restIn)
            .replace(Regex("^[\\s:*()hl↑↓!]+(?=[<>≤≥\\d])"), "")
        val vm = valueRe.find(rest) ?: return null
        val value = Text.num(vm.groupValues[2]) ?: return null
        // Skip a high/low flag written after the value ("11,2 H G/L").
        val after = rest.substring(vm.range.last + 1).replace(Regex("^\\s*(?:\\(?[hlb]\\)?|[*↑↓!]+)(?=\\s)"), "")
        var unit = unitRe.find(after)?.groupValues?.get(1)?.trim().orEmpty()
        if (unit.startsWith("10^") || unit.startsWith("x10^")) unit = if ("12" in unit.take(6)) "T/L" else "G/L"
        else if (unit.isNotEmpty() && unit.first().isDigit()) unit = ""
        val afterUnit = if (unit.isEmpty()) after else after.substringAfter(unit.lowercase(), after.substringAfter("/l", after))
        var lo: Double? = null; var hi: Double? = null
        // Several norms can follow ("до 6.0; регулиран диабет 6 - 7"): the first one written is the norm.
        val rr = rangeRe.find(afterUnit); val up = upToRe.find(afterUnit); val fr = fromRe.find(afterUnit)
        when (listOfNotNull(rr, up, fr).minByOrNull { it.range.first }) {
            null -> {}
            rr -> {
                lo = Text.num(rr!!.groupValues[1]); hi = Text.num(rr.groupValues[2])
                if (lo != null && hi != null && lo > hi) { val t = lo; lo = hi; hi = t }
            }
            up -> hi = Text.num(up!!.groupValues[1])
            fr -> lo = Text.num(fr!!.groupValues[1])
        }
        // Case is lost in normalizing: "G/l" (cells) and "g/l" (grams) look the same, so trust the marker's own unit.
        val u = if (unit.equals(marker.unit, ignoreCase = true)) marker.unit else prettyUnit(unit).ifEmpty { marker.unit }
        return Reading(marker.id, value, u, lo, hi, raw)
    }

    private val genericRe = Regex("^\\s*([\\p{L}][\\p{L}0-9 ()/,.%+\\-]{2,60}?)\\s+(?:blood|serum|plasma|кръв|серум|плазма|урина|urine)?\\s*([<>]?\\s*$NUM)\\s+(\\S{1,12})?\\s*($NUM)\\s*[-–—]\\s*($NUM)", RegexOption.IGNORE_CASE)
    private val junk = listOf("дата", "тел", "егн", "възраст", "id", "уин", "филиал", "шифър", "страница", "page", "лекар", "адрес", "№")

    private fun readUnknown(line: String): Reading? {
        val m = genericRe.find(line) ?: return null
        var name = m.groupValues[1].trim().trimEnd('/', '-', ',', '.', ' ')
        val low = name.lowercase()
        if (junk.any { low.startsWith(it) } || name.count { it.isLetter() } < 3) return null
        name = name.substringBefore("/").trim().ifEmpty { name }
        val value = Text.num(m.groupValues[2].replace(Regex("[<>\\s]"), "")) ?: return null
        val unit = m.groupValues[3].takeIf { it.isNotBlank() && !it.first().isDigit() }.orEmpty()
        var lo = Text.num(m.groupValues[4]); var hi = Text.num(m.groupValues[5])
        if (lo != null && hi != null && lo > hi) { val t = lo; lo = hi; hi = t }
        return Reading("x:" + name.lowercase(), value, prettyUnit(unit.lowercase()).ifEmpty { unit }, lo, hi, line)
    }

    /** Units come back through the look-alike map; turn them back into readable Latin/Greek. */
    fun prettyUnit(u: String): String {
        if (u.isEmpty()) return u
        val back = mapOf('μ' to 'µ')
        val s = u.map { back[it] ?: it }.joinToString("")
        val known = listOf("g/l", "t/l", "l/l", "g/dl", "mmol/l", "µmol/l", "umol/l", "nmol/l", "pmol/l", "ng/ml", "µg/l", "ug/l",
            "u/l", "iu/l", "mu/l", "miu/l", "mui/l", "µiu/ml", "uiu/ml", "mg/l", "mg/dl", "mm/h", "fl", "pg", "%", "ml/min", "x10^9/l", "x10^12/l")
        val k = known.firstOrNull { it == s.lowercase() } ?: return s
        return k.replace("mmol/l", "mmol/L").replace("µmol/l", "µmol/L").replace("umol/l", "µmol/L")
            .replace("nmol/l", "nmol/L").replace("pmol/l", "pmol/L").replace("ng/ml", "ng/mL")
            .replace("µg/l", "µg/L").replace("ug/l", "µg/L").replace("iu/l", "IU/L").replace("miu/l", "mIU/L")
            .replace("mui/l", "mIU/L").replace("mu/l", "mU/L").replace("u/l", "U/L").replace("µiu/ml", "µIU/mL")
            .replace("uiu/ml", "µIU/mL").replace("mg/l", "mg/L").replace("mg/dl", "mg/dL").replace("g/dl", "g/dL")
            .replace("ml/min", "mL/min").replace("x10^9/l", "G/L").replace("x10^12/l", "T/L")
            .replace("g/l", "g/L").replace("t/l", "T/L").replace("l/l", "L/L").replace("fl", "fL")
    }
}

/** Login details printed on a lab's slip ("талон"/"картонче"), read by OCR. */
data class SlipLogin(val lab: String?, val user: String, val pass: String, val url: String? = null)

object SlipReader {
    private val userKeys = listOf("потребител", "username", "user", "login", "потр", "код", "номер", "№", " id")
    private val passKeys = listOf("парола", "password", "pass", "пин", "pin")

    // The login itself: 4+ letters/digits, hyphens allowed inside ("1-11257094"). Short words such as "ID" are skipped.
    private val token = Regex("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*").let { r -> object { fun find(s: String) = r.findAll(s).firstOrNull { it.value.length >= 4 }; fun all(s: String) = r.findAll(s).filter { it.value.length >= 4 }.toList() } }

    fun read(text: String): SlipLogin {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // A table: "Потребител ID | Парола" on one line, both values under it in the same order.
        for ((i, l) in lines.withIndex()) {
            val low = l.lowercase()
            val u = userKeys.filter { it != " id" }.map { low.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: continue
            val p = passKeys.map { low.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: continue
            if (token.all(l).isNotEmpty()) continue // values are on this same line
            val vals = lines.getOrNull(i + 1)?.let { token.all(it) }.orEmpty()
            if (vals.size >= 2) {
                val (first, second) = vals[0].value to vals[1].value
                return SlipLogin(Parser.detectLab(text), if (u < p) first else second, if (u < p) second else first)
            }
        }
        fun valueAfter(keys: List<String>, skipLine: Int = -1): Pair<String, Int> {
            for ((i, l) in lines.withIndex()) {
                if (i == skipLine) continue
                val low = l.lowercase()
                val key = keys.firstOrNull { low.contains(it) } ?: continue
                val after = l.substring(low.indexOf(key) + key.length)
                token.find(after)?.let { return it.value to i }
                if (i + 1 < lines.size) token.find(lines[i + 1])?.let { return it.value to i }
            }
            return "" to -1
        }
        val (p, pLine) = valueAfter(passKeys)
        val pass = p
        var user = valueAfter(userKeys, pLine).first
        if (user.isEmpty()) {
            // Fall back to the longest run of digits on the slip.
            user = Regex("\\d{5,}").findAll(text).maxByOrNull { it.value.length }?.value.orEmpty()
        }
        return SlipLogin(Parser.detectLab(text), user, pass)
    }

    /**
     * From the layout: the login and the password are the two codes on one row (left = user, right = password),
     * and an iLab number like "1-11257094" is always the user.
     */
    fun fromLayout(words: List<Word>): Pair<String, String>? {
        val codes = words.map { it.copy(text = it.text.trim('|', ',', '.', ':', ';')) }
            // Logins are long codes; short numbers (a phone split in parts, a date) are not.
            .filter { w -> w.text.length >= 6 && w.text.count { it.isDigit() } >= 6 && w.text.all { it.isLetterOrDigit() || it == '-' } }
        if (codes.size < 2) return null
        val ilab = codes.firstOrNull { Regex("^\\d{1,2}-\\d{5,}$").matches(it.text) }
        // Pairs on the same row, closest first.
        val pairs = codes.flatMap { a -> codes.filter { b -> b !== a && b.cx > a.cx && Math.abs(b.cy - a.cy) < 0.7 * maxOf(a.h, b.h) }.map { b -> a to b } }
            .sortedBy { (a, b) -> b.cx - a.cx }
        val row = (if (ilab != null) pairs.firstOrNull { it.first === ilab || it.second === ilab } else null) ?: pairs.firstOrNull()
        if (row != null) {
            val (l, r) = row
            return if (ilab === r) r.text to l.text else l.text to r.text
        }
        if (ilab != null) {
            val other = codes.filter { it !== ilab }.minByOrNull { Math.abs(it.cy - ilab.cy) + Math.abs(it.cx - ilab.cx) } ?: return null
            return ilab.text to other.text
        }
        // One under the other (Рамус: "Потребител ID: …" then "Парола: …"): the upper is the user.
        // Only the two codes closest to each other count, so a phone number lower on the slip does not get in.
        val byY = codes.sortedBy { it.cy }
        val pair = byY.zipWithNext().filter { (a, b) -> b.cy - a.cy < 4 * maxOf(a.h, b.h) }.minByOrNull { (a, b) -> b.cy - a.cy }
        if (pair != null) return pair.first.text to pair.second.text
        return null
    }

    private val confusable = mapOf('0' to "8ODQ69", '8' to "0B3", '1' to "7lI", '5' to "6S", '6' to "50", '9' to "0")

    /** Two readers disagree on a digit or two (a dotted 0 read as 8): trust ML Kit's same-shaped token. */
    fun fix(login: SlipLogin, ml: String): SlipLogin {
        if (ml.isBlank()) return login
        val cands = token.all(ml).map { it.value }
        fun best(v: String): String {
            if (v.isEmpty()) return v
            return cands.filter { it.length == v.length && it != v }.firstOrNull { c ->
                val diff = c.indices.filter { c[it] != v[it] }
                diff.size in 1..3 && diff.all { i -> confusable[c[i]]?.contains(v[i]) == true || confusable[v[i]]?.contains(c[i]) == true }
            } ?: v
        }
        // Also: Tesseract lost the "1-" in front, ML Kit has it.
        fun prefix(v: String) = cands.firstOrNull { it.length > v.length && it.endsWith(v) && it.contains('-') } ?: v
        return login.copy(user = prefix(best(login.user)), pass = best(login.pass))
    }
}

/** A word read from a photo and its box. */
data class Word(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cx get() = (left + right) / 2.0
    val cy get() = (top + bottom) / 2.0
    val h get() = (bottom - top).toDouble()
}

/** Puts text pieces with their corners back into rows, undoing the tilt of the photo. */
object Rows {
    class Piece(val text: String, val x0: Double, val y0: Double, val x1: Double, val y1: Double, val h: Double)

    fun join(pieces: List<Piece>): String {
        if (pieces.isEmpty()) return ""
        // The tilt: the median slope of the longer pieces.
        val slopes = pieces.filter { it.x1 - it.x0 > 60 }.map { (it.y1 - it.y0) / (it.x1 - it.x0) }.sorted()
        val k = if (slopes.isEmpty()) 0.0 else slopes[slopes.size / 2]
        val h = pieces.map { Math.abs(it.h) }.sorted()[pieces.size / 2].coerceAtLeast(8.0)
        // Where each piece would be on a straight sheet.
        val placed = pieces.map { p -> p to ((p.y0 + Math.abs(p.h) / 2) - k * p.x0) }.sortedBy { it.second }
        val rows = ArrayList<MutableList<Pair<Piece, Double>>>()
        for (pp in placed) {
            val last = rows.lastOrNull()
            if (last != null && pp.second - last.map { it.second }.average() < 0.6 * h) last += pp else rows += mutableListOf(pp)
        }
        return rows.joinToString("\n") { r -> r.sortedBy { it.first.x0 }.joinToString(" ") { it.first.text } }
    }
}

/**
 * A photographed sheet read twice — Tesseract (Cyrillic names) and ML Kit (sure digits) — and merged:
 * the same digits with a decimal point win, values that make no sense against the norm are fixed.
 */
object PhotoMerge {
    private val numRe = Regex("\\d+(?:[.,]\\d+)?")
    private fun digits(s: String) = s.filter { it.isDigit() }.trimStart('0').ifEmpty { "0" }
    private fun digits(v: Double): String = digits(plain(v))
    private fun plain(v: Double): String = java.math.BigDecimal(v).setScale(6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    private fun plausible(r: Reading): Boolean {
        val lo = r.lo; val hi = r.hi
        if (r.text != null) return true
        return when {
            lo != null && hi != null -> r.value >= lo * 0.3 && r.value <= hi * 3
            hi != null -> r.value <= hi * 6
            lo != null -> r.value >= lo * 0.2 && r.value <= lo * 50
            else -> true
        }
    }

    /** "478" for a norm of 4.30–5.75 is 4.78: the decimal point was lost. */
    fun fixScale(r: Reading): Reading {
        if (r.text != null || plausible(r) || r.value != Math.floor(r.value)) return r
        for (k in 1..3) {
            val v = r.value / Math.pow(10.0, k.toDouble())
            if (plausible(r.copy(value = v))) return r.copy(value = Math.round(v * 1000) / 1000.0)
        }
        return r
    }

    /** Numbers ML Kit saw with a decimal point, by their digits. */
    private fun dotted(ml: String): Map<String, List<Double>> = numRe.findAll(ml).map { it.value }
        .filter { it.contains('.') || it.contains(',') }.mapNotNull { s -> s.replace(',', '.').toDoubleOrNull()?.let { digits(s) to it } }
        .groupBy({ it.first }, { it.second })

    private fun pick(r: Reading, dots: Map<String, List<Double>>, intsSeen: Set<String>): Reading {
        if (r.text != null) return r
        var out = r
        fun fix(v: Double?): Double? {
            if (v == null || v != Math.floor(v)) return v
            val key = digits(v)
            if (plain(v) in intsSeen) return v
            return dots[key]?.distinct()?.singleOrNull() ?: v
        }
        out = out.copy(lo = fix(out.lo), hi = fix(out.hi))
        if (out.value == Math.floor(out.value)) {
            val c = dots[digits(out.value)]?.distinct().orEmpty()
            val best = c.filter { plausible(out.copy(value = it)) }.minByOrNull { cand ->
                val mid = listOfNotNull(out.lo, out.hi).average().takeIf { !it.isNaN() } ?: cand
                Math.abs(Math.log((cand + 1e-6) / (mid + 1e-6)))
            } ?: c.singleOrNull()?.takeIf { plain(out.value) !in intsSeen }
            if (best != null) out = out.copy(value = best)
        }
        return fixScale(out)
    }

    fun merge(tess: ParsedSheet, mlRows: String): List<Reading> {
        val ml = Parser.parse(mlRows)
        val dots = dotted(mlRows)
        val ints = numRe.findAll(mlRows).map { it.value }.filter { !it.contains('.') && !it.contains(',') }.toSet()
        val byMl = ml.readings.associateBy { it.markerId }
        val out = ArrayList<Reading>()
        for (t in tess.readings) {
            val m = byMl[t.markerId]
            out += when {
                m == null -> pick(t, dots, ints)
                t.text != null || m.text != null -> t
                digits(t.value) == digits(m.value) -> m.copy(lo = m.lo ?: t.lo, hi = m.hi ?: t.hi, unit = t.unit.ifEmpty { m.unit }, raw = t.raw)
                !plausible(t) && plausible(m.copy(lo = m.lo ?: t.lo, hi = m.hi ?: t.hi)) -> m.copy(lo = m.lo ?: t.lo, hi = m.hi ?: t.hi, unit = t.unit.ifEmpty { m.unit }, raw = t.raw)
                else -> pick(t, dots, ints)
            }
        }
        // What only ML Kit found (Latin names: /HGB, /RBC…).
        ml.readings.filter { r -> out.none { it.markerId == r.markerId } && !Markers.isCustom(r.markerId) }.forEach { out += fixScale(it) }
        return out
    }
}

object Num {
    /** Two decimals for ordinary values, more for small ones (тромбокрит 0,0026), never scientific notation. */
    fun show(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "—"
        val a = Math.abs(v)
        val places = when { a == 0.0 -> 0; a >= 1 -> 2; a >= 0.1 -> 3; a >= 0.01 -> 4; else -> 5 }
        return java.math.BigDecimal(v).setScale(places, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')
    }
    /** The exact value, for editing (no rounding). */
    fun exact(v: Double): String = java.math.BigDecimal(v.toString()).stripTrailingZeros().toPlainString().replace('.', ',')
}
