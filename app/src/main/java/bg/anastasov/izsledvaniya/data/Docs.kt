package bg.anastasov.izsledvaniya.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A diagnosis code (МКБ-10) with a plain explanation. */
class Diagnosis(val code: String, val name: String, val about: String, val known: Boolean)

/** МКБ-10: the common codes with an explanation, the chapter for all others. Base in GitHub (icd10.json), copy in the app. */
object Icd {
    private const val URL_RAW = "https://raw.githubusercontent.com/ivo831012/izsledvaniya/main/icd10.json"
    private var codes: Map<String, Pair<String, String>> = emptyMap()
    private var chapters: List<Triple<String, String, String>> = emptyList()
    private lateinit var file: File

    fun parse(o: JSONObject) {
        val a = o.getJSONArray("codes"); val m = HashMap<String, Pair<String, String>>()
        for (i in 0 until a.length()) a.getJSONObject(i).let { m[it.getString("code").uppercase()] = it.getString("name") to it.optString("about") }
        val c = o.getJSONArray("chapters")
        chapters = (0 until c.length()).map { c.getJSONObject(it).let { x -> Triple(x.getString("from"), x.getString("to"), x.getString("name")) } }
        codes = m
    }

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "icd10.json")
        val text = if (file.exists()) file.readText() else runCatching { ctx.assets.open("icd10.json").bufferedReader().use { it.readText() } }.getOrNull()
        text?.let { runCatching { parse(JSONObject(it)) } }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        runCatching {
            val c = (URL(URL_RAW).openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 15000 }
            if (c.responseCode != 200) return@runCatching
            val text = c.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(text); parse(o); file.writeText(text)
        }
    }

    private val re = Regex("\\b([A-TV-Z])\\s?(\\d{2})(?:\\.(\\d{1,2}))?\\b")

    /** All diagnosis codes in a text, explained. */
    fun find(text: String): List<Diagnosis> = text.lines().flatMap { line ->
        // "B12" in "витамин B12" is not a diagnosis: a code needs ".x" or a line about diagnoses.
        val ctx = Regex("мкб|диагноз|dx", RegexOption.IGNORE_CASE).containsMatchIn(line)
        re.findAll(line.uppercase()).filter { ctx || it.groupValues[3].isNotEmpty() }.toList()
    }.map { m ->
        val cat = m.groupValues[1] + m.groupValues[2]
        val full = cat + (m.groupValues[3].takeIf { it.isNotEmpty() }?.let { ".$it" } ?: "")
        val k = codes[full] ?: codes[cat]
        if (k != null) Diagnosis(full, k.first, k.second, true)
        else Diagnosis(full, chapters.firstOrNull { cat >= it.first && cat <= it.second }?.third ?: "Код по МКБ-10", "", false)
    }.distinctBy { it.code }
}

/** Reads a photographed epicrisis, referral or prescription into the fields of a visit. */
object DocReader {
    class Found(val date: String?, val doctor: String?, val specialty: String?, val kind: String?, val diagnosis: String?, val notes: String?)

    private val specWords = listOf(
        "кардиолог" to "Кардиолог", "ендокринолог" to "Ендокринолог", "гастроентеролог" to "Гастроентеролог", "уролог" to "Уролог",
        "гинеколог" to "Гинеколог", "акушер" to "Гинеколог", "дерматолог" to "Дерматолог", "офталмолог" to "Очен лекар", "очни болести" to "Очен лекар",
        "оториноларинголог" to "УНГ", "уши, нос" to "УНГ", "невролог" to "Невролог", "ортопед" to "Ортопед", "ревматолог" to "Ревматолог",
        "пулмолог" to "Пулмолог", "пневмолог" to "Пулмолог", "алерголог" to "Алерголог", "психиатър" to "Психиатър", "педиатър" to "Педиатър",
        "дентал" to "Зъболекар", "зъболекар" to "Зъболекар", "обща медицина" to "Личен лекар", "общопрактикуващ" to "Личен лекар"
    )
    private val kindWords = listOf("мамограф" to "Мамография", "ехограф" to "Ехография", "екг" to "ЕКГ", "електрокардиогра" to "ЕКГ", "рентген" to "Рентген",
        "магнитно-резонанс" to "ЯМР / КТ", "ямр" to "ЯМР / КТ", "компютърна томограф" to "ЯМР / КТ", "холтер" to "Холтер", "ваксин" to "Ваксина")

    fun read(text: String): Found {
        val low = text.lowercase()
        val date = Parser.detectDate(text)
        val doctor = Regex("(?:[Дд]-[Рр]|[Дд]р\\.|[Dd]r\\.?)\\s*([А-ЯЁ][а-яё]+(?:\\s+[А-ЯЁ]\\.)?(?:\\s+[А-ЯЁ][а-яё]+){0,2})").find(text)?.let { "д-р " + it.groupValues[1].trim() }
        val spec = specWords.firstOrNull { low.contains(it.first) }?.second
        val kind = kindWords.firstOrNull { low.contains(it.first) }?.second
        // The text after a heading, up to the next heading or 6 lines.
        fun section(vararg keys: String): String? {
            val lines = text.lines()
            val i = lines.indexOfFirst { l -> keys.any { l.lowercase().contains(it) } }
            if (i < 0) return null
            val head = lines[i].substringAfter(':', "").trim()
            val more = lines.drop(i + 1).takeWhile { l -> !Regex("^\\s*[А-ЯA-Z][А-Яа-яA-Za-z ]{3,30}:").containsMatchIn(l) }.take(6).joinToString(" ").trim()
            return listOf(head, more).filter { it.isNotBlank() }.joinToString(" ").replace(Regex("\\s+"), " ").take(400).ifBlank { null }
        }
        val dx = section("диагноза", "диагнози")
        val codes = Icd.find(text).joinToString(", ") { "${it.code} ${it.name}" }
        val notes = listOfNotNull(
            dx?.let { "Диагноза: $it" } ?: codes.ifBlank { null }?.let { "Диагноза: $it" },
            section("заключение")?.let { "Заключение: $it" },
            section("терапия", "лечение", "назначения", "препоръки")?.let { "Лечение: $it" }
        ).joinToString("\n").ifBlank { null }
        return Found(date, doctor, spec, kind, dx, notes)
    }
}
