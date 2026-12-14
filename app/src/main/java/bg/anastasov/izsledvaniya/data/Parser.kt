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
    val raw: String
)

class ParsedSheet(val readings: List<Reading>, val date: String?, val lab: String?)

/** Reads marker values out of the plain text of a lab sheet (from a page, a PDF or OCR). */
object Parser {
    private const val NUM = "\\d+(?:[.,]\\d+)?"
    private val valueRe = Regex("([<>≤≥]?)\\s*($NUM)")
    private val rangeRe = Regex("($NUM)\\s*[-–—÷]\\s*($NUM)")
    private val upToRe = Regex("(?:<|≤|до)\\s*($NUM)")
    private val fromRe = Regex("(?:>|≥|над)\\s*($NUM)")
    private val unitRe = Regex("^\\s*([a-zA-Zµμ/%*^0-9.ⁿ\\u0400-\\u04FF]{1,14}(?:/[a-zA-Zµμ0-9.\\u0400-\\u04FF]{1,8})?)")
    private val dateRe = Regex("\\b(\\d{1,2})[./-](\\d{1,2})[./-](20\\d{2})\\b")
    private val skip = listOf("директен", "индиректен", "свързан", "несвързан", "direct")

    fun detectLab(text: String): String? {
        val t = text.lowercase()
        return when {
            "цибалаб" in t || "cibalab" in t -> "Цибалаб"
            "рамус" in t || "ramus" in t -> "Рамус"
            "неоклиник" in t || "neoclinic" in t -> "Неоклиник"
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

    /** Finds the longest known alias in a normalized line, honouring word edges. */
    fun findMarker(nline: String): Pair<Marker, Int>? {
        for ((alias, m) in Markers.aliasIndex) {
            var from = 0
            while (true) {
                val i = nline.indexOf(alias, from)
                if (i < 0) break
                val end = i + alias.length
                val okStart = i == 0 || !isWordChar(nline[i - 1])
                val okEnd = end >= nline.length || !isWordChar(alias.last()) || !isWordChar(nline[end])
                if (okStart && okEnd) {
                    if (m.id == "bil" && skip.any { Text.norm(it) in nline }) return null
                    return m to end
                }
                from = i + 1
            }
        }
        return null
    }

    fun parse(text: String): ParsedSheet {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val found = LinkedHashMap<String, Reading>()
        for ((idx, line) in lines.withIndex()) {
            val n = Text.norm(line)
            val (marker, end) = findMarker(n) ?: continue
            if (found.containsKey(marker.id)) continue
            // The rest of the line after the name; values sometimes sit on the next line or two.
            var rest = n.substring(end)
            var k = idx + 1
            while (valueRe.find(rest) == null && k < lines.size && k <= idx + 2) {
                val next = Text.norm(lines[k])
                if (findMarker(next) != null) break
                rest += " " + next; k++
            }
            val r = readRest(marker, rest, line) ?: continue
            found[marker.id] = r
        }
        // Anything else that looks like "name  value  unit  low - high" is kept under the lab's own name.
        for (line in lines) {
            val n = Text.norm(line)
            if (findMarker(n) != null) continue
            readUnknown(line)?.let { r -> if (!found.containsKey(r.markerId)) found[r.markerId] = r }
        }
        return ParsedSheet(found.values.toList(), detectDate(text), detectLab(text))
    }

    private fun readRest(marker: Marker, restIn: String, raw: String): Reading? {
        // Drop a leading flag such as "(h)" or "*" that some labs put before the value.
        val rest = restIn.replace(Regex("\\(?25[- ]?\\(?oh\\)?\\)?"), " ")
            .replace(Regex("^[\\s:*()hl↑↓!]+(?=[<>≤≥\\d])"), "")
        val vm = valueRe.find(rest) ?: return null
        val value = Text.num(vm.groupValues[2]) ?: return null
        // Skip a high/low flag written after the value ("11,2 H G/L").
        val after = rest.substring(vm.range.last + 1).replace(Regex("^\\s*(?:\\(?[hlb]\\)?|[*↑↓!]+)(?=\\s)"), "")
        var unit = unitRe.find(after)?.groupValues?.get(1)?.trim().orEmpty()
        if (unit.isNotEmpty() && unit.first().isDigit()) unit = ""
        val afterUnit = if (unit.isEmpty()) after else after.substringAfter(unit)
        var lo: Double? = null; var hi: Double? = null
        val rr = rangeRe.find(afterUnit)
        if (rr != null) {
            lo = Text.num(rr.groupValues[1]); hi = Text.num(rr.groupValues[2])
            if (lo != null && hi != null && lo > hi) { val t = lo; lo = hi; hi = t }
        } else {
            upToRe.find(afterUnit)?.let { hi = Text.num(it.groupValues[1]) }
            fromRe.find(afterUnit)?.let { lo = Text.num(it.groupValues[1]) }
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

    // The login itself: a run of 4+ letters/digits. Short words such as "ID" (often read as "10") are skipped.
    private val token = Regex("[A-Za-z0-9]{4,}")

    fun read(text: String): SlipLogin {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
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
}
