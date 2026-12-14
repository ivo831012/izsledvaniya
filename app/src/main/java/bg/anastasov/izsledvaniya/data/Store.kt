package bg.anastasov.izsledvaniya.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** A person and what a doctor would ask first. */
data class Profile(
    val id: String,
    val name: String,
    val blood: String = "",
    val height: String = "",
    val weight: String = "",
    val allergies: String = "",
    val conditions: String = "",
    val meds: String = "",
    /** Remind to test again after this many months (0 = never). */
    val remindMonths: Int = 12,
    val favorites: List<String> = emptyList(),
    /** Personal goals per marker: value and whether it should stay below (true) or above (false). */
    val targets: Map<String, Pair<Double, Boolean>> = emptyMap()
)

/** "Провери витамин D след 3 месеца". */
data class Reminder(val id: String, val profileId: String, val date: String, val text: String, val done: Boolean = false)

/** One visit to a lab: the date, where, and every value read from the sheet. */
data class LabTest(
    val id: String,
    val profileId: String,
    val date: String,
    val lab: String,
    val source: String,
    val readings: List<Reading>,
    val added: Long,
    /** "Пих D3 от октомври", "бях болен", "не бях на гладно". */
    val note: String = ""
)

/** A lab slip with its login, kept so the results can be fetched again later. */
data class Slip(val id: String, val profileId: String, val lab: String, val user: String, val pass: String, val added: Long, val testId: String?)

enum class Status { LOW, OK, HIGH, UNKNOWN }

fun Reading.status(): Status = when {
    text != null && lo == null && hi == null -> when {
        text.startsWith("+") || text == "положителен" -> Status.HIGH
        text in listOf("отрицателен", "в норма", "не се откриват", "единични") -> Status.OK
        else -> Status.UNKNOWN
    }
    lo == null && hi == null -> Status.UNKNOWN
    lo != null && value < lo -> Status.LOW
    hi != null && value > hi -> Status.HIGH
    else -> Status.OK
}

/** The app's data: kept as one JSON file on the phone, nothing leaves it. */
object Store {
    private lateinit var file: File

    val profiles = mutableStateListOf<Profile>()
    val tests = mutableStateListOf<LabTest>()
    val slips = mutableStateListOf<Slip>()
    val reminders = mutableStateListOf<Reminder>()
    /** The last time the "time for a new test" notice went out, per person. */
    val nudged = HashMap<String, String>()
    val current = mutableStateOf("me")

    val labs = listOf("Цибалаб", "Рамус", "Неоклиник", "Синево", "Бодимед", "Друга")

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "data.json")
        load()
        if (profiles.isEmpty()) { profiles += Profile("me", "Аз"); save() }
        if (profiles.none { it.id == current.value }) current.value = profiles.first().id
    }

    fun id(): String = UUID.randomUUID().toString().take(8)

    fun testsOf(profileId: String) = tests.filter { it.profileId == profileId }.sortedByDescending { it.date + it.added }

    /** The newest reading of each marker for a person. */
    fun latest(profileId: String): Map<String, Pair<Reading, LabTest>> {
        val out = LinkedHashMap<String, Pair<Reading, LabTest>>()
        for (t in testsOf(profileId)) for (r in t.readings) if (!out.containsKey(r.markerId)) out[r.markerId] = r to t
        return out
    }

    /** All readings of one marker, oldest first. */
    fun history(profileId: String, markerId: String): List<Pair<Reading, LabTest>> =
        testsOf(profileId).reversed().mapNotNull { t -> t.readings.firstOrNull { it.markerId == markerId }?.let { it to t } }

    fun addTest(t: LabTest) { tests += t; save() }
    fun deleteTest(id: String) { tests.removeAll { it.id == id }; slips.replaceAll { if (it.testId == id) it.copy(testId = null) else it }; save() }
    fun addSlip(s: Slip) { slips.removeAll { it.id == s.id }; slips += s; save() }
    fun deleteSlip(id: String) { slips.removeAll { it.id == id }; save() }
    fun addProfile(name: String): Profile { val p = Profile(id(), name.trim()); profiles += p; save(); return p }
    fun profile(id: String = current.value): Profile = profiles.firstOrNull { it.id == id } ?: profiles.first()
    fun updateProfile(p: Profile) { profiles.replaceAll { if (it.id == p.id) p else it }; save() }
    fun toggleFavorite(markerId: String) {
        val p = profile(); updateProfile(p.copy(favorites = if (markerId in p.favorites) p.favorites - markerId else p.favorites + markerId))
    }
    fun setTarget(markerId: String, t: Pair<Double, Boolean>?) {
        val p = profile(); updateProfile(p.copy(targets = if (t == null) p.targets - markerId else p.targets + (markerId to t)))
    }
    fun setNote(testId: String, note: String) { tests.replaceAll { if (it.id == testId) it.copy(note = note.trim()) else it }; save() }
    fun addReminder(r: Reminder) { reminders += r; save() }
    fun doneReminder(id: String) { reminders.removeAll { it.id == id }; save() }
    fun renameProfile(id: String, name: String) { profiles.replaceAll { if (it.id == id) it.copy(name = name.trim()) else it }; save() }
    fun deleteProfile(id: String) {
        if (id == "me") return
        profiles.removeAll { it.id == id }; tests.removeAll { it.profileId == id }; slips.removeAll { it.profileId == id }
        reminders.removeAll { it.profileId == id }
        if (current.value == id) current.value = "me"
        save()
    }

    private fun load() {
        if (!file.exists()) return
        runCatching { fromJson(JSONObject(file.readText())) }
    }

    private fun JSONObject.str(k: String) = optString(k, "")

    private fun fromJson(o: JSONObject) {
        profiles.clear(); tests.clear(); slips.clear(); reminders.clear(); nudged.clear()
        o.optJSONArray("profiles")?.let { a ->
            for (i in 0 until a.length()) a.getJSONObject(i).let { p ->
                val fav = p.optJSONArray("fav")?.let { f -> (0 until f.length()).map { f.getString(it) } } ?: emptyList()
                val tg = p.optJSONObject("tg")?.let { t ->
                    t.keys().asSequence().associateWith { k -> t.getJSONObject(k).let { it.getDouble("v") to it.optBoolean("below", true) } }
                } ?: emptyMap()
                profiles += Profile(p.getString("id"), p.getString("name"), p.str("blood"), p.str("h"), p.str("w"), p.str("all"), p.str("cond"), p.str("meds"),
                    p.optInt("rem", 12), fav, tg)
            }
        }
        o.optJSONArray("tests")?.let { a ->
            for (i in 0 until a.length()) {
                val t = a.getJSONObject(i)
                val rs = t.getJSONArray("r")
                val readings = (0 until rs.length()).map { j ->
                    val r = rs.getJSONObject(j)
                    Reading(r.getString("m"), r.getDouble("v"), r.optString("u"),
                        if (r.has("lo")) r.getDouble("lo") else null, if (r.has("hi")) r.getDouble("hi") else null, r.optString("raw"),
                        if (r.has("t")) r.getString("t") else null)
                }
                tests += LabTest(t.getString("id"), t.getString("p"), t.getString("date"), t.getString("lab"), t.optString("src"), readings, t.optLong("added"), t.str("note"))
            }
        }
        o.optJSONArray("slips")?.let { a ->
            for (i in 0 until a.length()) a.getJSONObject(i).let {
                slips += Slip(it.getString("id"), it.getString("p"), it.getString("lab"), it.getString("user"), it.getString("pass"), it.optLong("added"), it.optString("test").ifEmpty { null })
            }
        }
        o.optJSONArray("rem")?.let { a ->
            for (i in 0 until a.length()) a.getJSONObject(i).let { reminders += Reminder(it.getString("id"), it.getString("p"), it.getString("date"), it.getString("text")) }
        }
        o.optJSONObject("nudged")?.let { n -> n.keys().forEach { nudged[it] = n.getString(it) } }
        current.value = o.optString("current", "me")
        if (profiles.isEmpty()) profiles += Profile("me", "Аз")
    }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("v", 2)
        o.put("app", "Изследвания")
        o.put("current", current.value)
        o.put("profiles", JSONArray().apply {
            profiles.forEach { p ->
                put(JSONObject().put("id", p.id).put("name", p.name).put("blood", p.blood).put("h", p.height).put("w", p.weight)
                    .put("all", p.allergies).put("cond", p.conditions).put("meds", p.meds).put("rem", p.remindMonths)
                    .put("fav", JSONArray(p.favorites))
                    .put("tg", JSONObject().apply { p.targets.forEach { (k, v) -> put(k, JSONObject().put("v", v.first).put("below", v.second)) } }))
            }
        })
        o.put("tests", JSONArray().apply {
            tests.forEach { t ->
                put(JSONObject().put("id", t.id).put("p", t.profileId).put("date", t.date).put("lab", t.lab).put("src", t.source).put("added", t.added).put("note", t.note)
                    .put("r", JSONArray().apply {
                        t.readings.forEach { r ->
                            put(JSONObject().put("m", r.markerId).put("v", r.value).put("u", r.unit).put("raw", r.raw).apply {
                                r.lo?.let { put("lo", it) }; r.hi?.let { put("hi", it) }; r.text?.let { put("t", it) }
                            })
                        }
                    }))
            }
        })
        o.put("slips", JSONArray().apply {
            slips.forEach { put(JSONObject().put("id", it.id).put("p", it.profileId).put("lab", it.lab).put("user", it.user).put("pass", it.pass).put("added", it.added).put("test", it.testId ?: "")) }
        })
        o.put("rem", JSONArray().apply { reminders.forEach { put(JSONObject().put("id", it.id).put("p", it.profileId).put("date", it.date).put("text", it.text)) } })
        o.put("nudged", JSONObject().apply { nudged.forEach { (k, v) -> put(k, v) } })
        return o
    }

    fun save() {
        val tmp = File(file.parentFile, "data.json.tmp")
        tmp.writeText(toJson().toString())
        tmp.renameTo(file)
    }

    /** Backup without the lab passwords (they only work for a day anyway). */
    fun exportText(): String = toJson().apply {
        put("slips", JSONArray())
    }.toString(2)

    /** Restores a backup; returns false if the file is not one of ours. */
    fun importText(text: String): Boolean = runCatching {
        val o = JSONObject(text)
        if (!o.has("tests") || !o.has("profiles")) return false
        fromJson(o); save(); true
    }.getOrDefault(false)
}
