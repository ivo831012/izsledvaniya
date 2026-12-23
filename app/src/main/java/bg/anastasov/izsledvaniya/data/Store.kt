package bg.anastasov.izsledvaniya.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
    val targets: Map<String, Pair<Double, Boolean>> = emptyMap(),
    /** "m" or "f" — for eGFR and the norms that differ. */
    val sex: String = "",
    val birthYear: String = "",
    /** "", "veg" (вегетарианец), "vegan", "pesc" (пескетарианец), "lowcarb" — see [Diet]. */
    val diet: String = "",
    /** Точна дата на раждане (ISO) – за растежа при деца. */
    val born: String = ""
) {
    val age: Int? get() = birthYear.toIntOrNull()?.let { java.time.LocalDate.now().year - it }?.takeIf { it in 1..120 }

    /** Възраст в години с дробна част (по точната дата, ако я има). */
    fun ageAt(date: java.time.LocalDate): Double? {
        val b = runCatching { java.time.LocalDate.parse(born) }.getOrNull()
            ?: birthYear.toIntOrNull()?.let { java.time.LocalDate.of(it, 7, 1) } ?: return null
        return java.time.temporal.ChronoUnit.DAYS.between(b, date) / 365.25
    }
}

/** A file or photo kept with a visit, copied into the app's own storage. */
/** A file attached to a visit; [text] is what was read from it (for search in Документи). */
data class Attachment(val name: String, val path: String, val mime: String, val text: String = "")

/** A visit to a doctor or another examination (ехография, ЕКГ…). */
data class Visit(
    val id: String, val profileId: String, val date: String,
    val specialty: String = "", val kind: String = "Преглед", val doctor: String = "", val place: String = "",
    val reason: String = "", val notes: String = "",
    val next: String? = null, val booked: Boolean = true, val reminderId: String? = null,
    val files: List<Attachment> = emptyList(),
    /** Часът на следващото посещение „14:30“ (празно = само дата). */
    val nextTime: String = ""
) {
    /** Датата и часът на записания час, ако и двете са ясни. */
    val at: java.time.LocalDateTime? get() = if (next == null || nextTime.isEmpty()) null else runCatching {
        java.time.LocalDate.parse(next).atTime(java.time.LocalTime.parse(nextTime))
    }.getOrNull()
}

/** Старо „Самочувствие“ – пази се само за резервните копия. */
data class FeelEntry(val id: String, val profileId: String, val date: String, val v: Map<String, Int>, val note: String = "")

/** One blood donation: "whole" (цяла кръв), "plasma", "platelets". */
data class Donation(val id: String, val profileId: String, val date: String, val type: String = "whole", val place: String = "")

/** A medicine or supplement and when it was taken — drawn under the charts. */
data class Med(val id: String, val profileId: String, val name: String, val dose: String, val start: String, val end: String? = null)

/** Blood pressure ("bp": a = systolic, b = diastolic), "weight" (kg) or "pulse" (bpm). [time] is ISO date-time. */
data class Vital(val id: String, val profileId: String, val time: String, val kind: String, val a: Double, val b: Double? = null, val src: String = "")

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
    val note: String = "",
    /** How the test was taken: "notfast", "sport", "alcohol", "ill", "water", "biotin", "period"… see [Conditions]. */
    val cond: List<String> = emptyList(),
    val cycleDay: Int? = null
)

/** A lab slip with its login, kept so the results can be fetched again later. */
data class Slip(val id: String, val profileId: String, val lab: String, val user: String, val pass: String, val added: Long, val testId: String?,
                /** The lab said the login is wrong: never tried again on its own (labs block the phone after a few wrong tries). */
                val badLogin: Boolean = false, val lastTry: Long = 0)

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
    val meds = mutableStateListOf<Med>()
    /** Lab names the person connected by hand, normalized → marker id. */
    val learned = HashMap<String, String>()
    /** Results already taken from a GLab lab: "lab:IdEpruvetka". */
    val glabDone = HashSet<String>()
    /** The lab's own wording for each learned name, to show it back. */
    val learnedNames = HashMap<String, String>()
    val vitals = mutableStateListOf<Vital>()
    val donations = mutableStateListOf<Donation>()
    val visits = mutableStateListOf<Visit>()
    val feel = mutableStateListOf<FeelEntry>()
    /** Screening items marked done by hand: "profileId:itemId" → date. */
    val screenDone = HashMap<String, String>()
    /** Folder for the weekly automatic backup (a document tree), and when it last ran. */
    var backupDir by androidx.compose.runtime.mutableStateOf("")
    var backupLast by androidx.compose.runtime.mutableStateOf("")
    /** The last time the "time for a new test" notice went out, per person. */
    val nudged = HashMap<String, String>()
    /** Навици и въпросите към лекаря: JSON по ключ ("hab:<pid>", "q:<visitId>"). */
    val extra = androidx.compose.runtime.mutableStateMapOf<String, String>()
    fun setExtra(k: String, v: String?) { if (v == null) extra.remove(k) else extra[k] = v; save() }
    val current = mutableStateOf("me")

    val labs = listOf("Цибалаб", "Рамус", "Неоклиник", "Синево", "Бодимед", "Друга")

    /** Loaded already in this process (the app or an earlier receiver). */
    val ready get() = ::file.isInitialized

    private var app: Context? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
        MarkerDb.init(ctx)
        Icd.init(ctx)
        open(File(ctx.filesDir, "data.json"))
        Markers.setLearned(HashMap(learned))
        // Нормите по възраст и пол и за по-старите изследвания (само където лабораторията не е дала).
        runCatching { val before = tests.toList(); tests.replaceAll { withNorms(it) }; if (tests.toList() != before) save() }
        if (profiles.isEmpty()) { profiles += Profile("me", "Аз"); save() }
        if (profiles.none { it.id == current.value }) current.value = profiles.first().id
        moveMedsToApteka(ctx)
    }

    /** Старият списък „Лекарства“ се пренася веднъж в Аптечката – вече има само едно място за лекарствата. */
    private fun moveMedsToApteka(ctx: Context) {
        if (meds.isEmpty()) return
        val today = java.time.LocalDate.now().toString()
        runCatching {
            bg.anastasov.izsledvaniya.apt.AptStore.update(ctx) { db ->
                var id = (db.meds + db.used).maxOfOrNull { it.id }?.plus(1) ?: System.currentTimeMillis()
                val keep = db.meds.toMutableList(); val used = db.used.toMutableList()
                meds.forEach { m ->
                    val ended = m.end != null && m.end <= today
                    val same = keep.indexOfFirst { it.name.equals(m.name, true) && (it.owner == m.profileId || it.owner.isEmpty()) }
                    val plan = bg.anastasov.izsledvaniya.apt.Plan(emptyList(), from = m.start, to = m.end ?: "")
                    if (same >= 0 && !ended) {
                        // Вече е в аптечката – само отбелязваме, че го приема.
                        val a = keep[same]
                        if (a.plan == null) keep[same] = a.copy(plan = plan)
                    } else {
                        val n = bg.anastasov.izsledvaniya.apt.Med(id = id++, name = m.name, owner = m.profileId, note = m.dose, plan = plan)
                        if (ended) used += n.copy(gone = java.time.LocalDate.parse(m.end).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), goneWhy = "Спрях го")
                        else keep += n
                    }
                }
                db.copy(meds = keep, used = used)
            }
            meds.clear(); aptCache = null; save()
        }
    }

    fun id(): String = UUID.randomUUID().toString().take(8)

    fun testsOf(profileId: String) = tests.filter { it.profileId == profileId }.sortedByDescending { it.date + it.added }

    /** The newest reading of each marker for a person. */
    fun latest(profileId: String): Map<String, Pair<Reading, LabTest>> {
        val out = LinkedHashMap<String, Pair<Reading, LabTest>>()
        for (t in testsOf(profileId)) for (r in t.readings) if (!out.containsKey(r.markerId)) out[r.markerId] = r to t
        return out
    }

    /** All readings of one marker, oldest first, in the unit of the newest one (the labs do not agree on units). */
    fun history(profileId: String, markerId: String): List<Pair<Reading, LabTest>> =
        Units.same(testsOf(profileId).reversed().mapNotNull { t -> t.readings.firstOrNull { it.markerId == markerId }?.let { it to t } })

    /** Където лабораторията не е дала норма – тази за възрастта и пола на човека. */
    private fun withNorms(t: LabTest) = runCatching { t.copy(readings = Norms.fill(profile(t.profileId), t.date, t.readings)) }.getOrDefault(t)
    fun addTest(t: LabTest) { tests += withNorms(t); save() }
    fun updateTest(t: LabTest) { val n = withNorms(t); tests.replaceAll { if (it.id == t.id) n else it }; save() }
    /** Същото изследване, вкарано втори път (от сайта и от снимка): същият човек, ±2 дни, същите стойности. */
    fun findDup(pid: String, date: String, rs: List<Reading>, except: String? = null): LabTest? {
        val d = runCatching { java.time.LocalDate.parse(date) }.getOrNull() ?: return null
        val mine = rs.filter { it.text == null }.associateBy { it.markerId }
        return tests.filter { it.profileId == pid && it.id != except }.firstOrNull { t ->
            val td = runCatching { java.time.LocalDate.parse(t.date) }.getOrNull() ?: return@firstOrNull false
            if (kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(d, td)) > 2) return@firstOrNull false
            val both = t.readings.filter { it.text == null && mine.containsKey(it.markerId) }
            if (both.size < 3 || both.size < minOf(mine.size, t.readings.size) / 2) return@firstOrNull false
            val same = both.count { r -> val v = mine[r.markerId]!!.value; kotlin.math.abs(v - r.value) <= maxOf(1e-6, kotlin.math.abs(r.value) * 0.01) }
            same >= both.size * 0.8
        }
    }

    /** Слива: в [keep] се добавят показателите, които липсват, от [rs]. Връща колко са добавени. */
    fun mergeInto(keep: LabTest, rs: List<Reading>): Int {
        val add = rs.filter { r -> keep.readings.none { it.markerId == r.markerId } }
        if (add.isNotEmpty()) updateTest(keep.copy(readings = keep.readings + add))
        return add.size
    }

    /** Двойки двойни изследвания (по-новото добавено, по-старото). */
    fun dupPairs(pid: String): List<Pair<LabTest, LabTest>> = tests.filter { it.profileId == pid }.sortedBy { it.added }.let { list ->
        list.mapIndexedNotNull { i, t -> findDup(pid, t.date, t.readings, t.id)?.takeIf { o -> list.indexOf(o) < i }?.let { t to it } }
    }

    fun deleteTest(id: String) { tests.removeAll { it.id == id }; slips.replaceAll { if (it.testId == id) it.copy(testId = null) else it }; save() }
    fun addSlip(s: Slip) {
        val old = slips.firstOrNull { it.id != s.id && it.lab == s.lab && it.user == s.user && it.profileId == s.profileId }
        slips.removeAll { it.id == s.id || (it.lab == s.lab && it.user == s.user && it.profileId == s.profileId) }
        slips += s.copy(testId = s.testId ?: old?.testId); save()
    }
    fun markSlip(id: String, bad: Boolean) { slips.replaceAll { if (it.id == id) it.copy(badLogin = bad, lastTry = System.currentTimeMillis()) else it }; save() }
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
    fun setConditions(testId: String, cond: List<String>, cycleDay: Int?) {
        tests.replaceAll { if (it.id == testId) it.copy(cond = cond, cycleDay = cycleDay) else it }; save()
    }
    /** "This line is LDL": remembers the lab's wording and fixes every earlier test that has it. */
    fun learn(customId: String, markerId: String) {
        val name = customId.removePrefix("x:")
        val key = Text.norm(name)
        learned[key] = markerId
        learnedNames[key] = name
        Markers.setLearned(HashMap(learned))
        tests.replaceAll { t ->
            // A test that already has the real marker keeps the line as it was, so nothing is lost.
            if (t.readings.none { it.markerId == customId } || t.readings.any { it.markerId == markerId }) t
            else t.copy(readings = t.readings.map { if (it.markerId == customId) it.copy(markerId = markerId) else it })
        }
        save()
    }

    /** Undo a connection: the name is unknown again and the lines that came from it go back to it. */
    fun unlearn(key: String) {
        val id = learned.remove(key) ?: return
        val name = learnedNames.remove(key) ?: key
        Markers.setLearned(HashMap(learned))
        val k = key.replace(" ", "")
        tests.replaceAll { t ->
            t.copy(readings = t.readings.map {
                if (it.markerId == id && Text.norm(it.raw).replace(" ", "").contains(k)) it.copy(markerId = "x:" + name.lowercase()) else it
            })
        }
        save()
    }

    /** Markers the app does not know yet: name, unit and lab — never the values. */
    fun unknown(): List<Triple<String, String, String>> = tests.flatMap { t ->
        t.readings.filter { Markers.isCustom(it.markerId) }.map { Triple(Markers.nameOf(it.markerId), it.unit, t.lab) }
    }.distinctBy { it.first.lowercase() }

    /** Лекарствата на човека: записаните тук + тези с напомняне за прием в аптечката (с дозата). */
    fun medsOf(pid: String) = aptMeds().filter { it.profileId == pid }.sortedByDescending { it.start }

    private var aptCache: Pair<Long, List<Med>>? = null

    /** Аптечката: лекарства с разписание. Общите се броят към първия профил (основния човек). */
    fun aptMeds(): List<Med> {
        if (!ready) return emptyList()
        val f = File(file.parentFile, "aptechka.json")
        if (!f.exists()) return emptyList()
        val lm = f.lastModified()
        aptCache?.let { if (it.first == lm) return it.second }
        val db = runCatching { bg.anastasov.izsledvaniya.apt.dbOf(f.readText()) }.getOrNull() ?: return emptyList()
        val main = profiles.firstOrNull()?.id ?: "me"
        val today = java.time.LocalDate.now().toString()
        val list = (db.meds + db.used).filter { it.plan != null }.map { m ->
            val p = m.plan!!
            val perDay = p.times.size
            val days = Integer.bitCount(p.days and 127)
            val dose = listOfNotNull(
                m.strength.takeIf { it.isNotBlank() },
                "${p.amount} ${m.form.unit} × $perDay на ден" + if (days in 1..6) " ($days дни седмично)" else ""
            ).joinToString(" · ")
            fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
            val start = p.from.ifEmpty { day(m.added) }
            val end = p.to.takeIf { it.isNotEmpty() && it <= today } ?: if (m.gone > 0) day(m.gone) else null
            Med("apt:${m.id}", m.owner.ifEmpty { main }, m.name, dose, start, end)
        }
        aptCache = lm to list
        return list
    }
    fun saveMed(m: Med) { meds.removeAll { it.id == m.id }; meds += m; save() }
    fun deleteMed(id: String) { meds.removeAll { it.id == id }; save() }
    fun visitsOf(pid: String) = visits.filter { it.profileId == pid }.sortedByDescending { it.date }
    fun saveVisit(v: Visit) {
        val old = visits.firstOrNull { it.id == v.id }
        // The reminder follows the next date: replaced when it changes.
        old?.reminderId?.let { r -> reminders.removeAll { it.id == r } }
        var nv = v.copy(reminderId = null)
        if (v.next != null) {
            val nd = java.time.LocalDate.parse(v.next)
            val at = if (v.booked) nd.minusDays(1) else nd.minusDays(14)
            if (at.isAfter(java.time.LocalDate.now().minusDays(1))) {
                val who = listOf(v.kind.takeIf { it != "Преглед" }, v.specialty.ifBlank { null }, v.doctor.ifBlank { null }).filterNotNull().joinToString(" · ").ifEmpty { "лекар" }
                val text = if (v.booked) who + (if (v.nextTime.isNotEmpty()) " в ${v.nextTime}" else "") + (if (v.place.isNotBlank()) " (${v.place})" else "") else "Запиши си час: $who — до ${v.next.split("-").reversed().joinToString(".")}"
                val r = Reminder(id(), v.profileId, at.toString(), text)
                reminders += r; nv = nv.copy(reminderId = r.id)
            }
        }
        visits.removeAll { it.id == v.id }; visits += nv; save()
        app?.let { runCatching { Reminders.scheduleVisit(it) } }
    }
    /** Keeps the text read from a visit's file (for search in Документи). */
    fun setFileText(visitId: String, path: String, text: String) {
        val i = visits.indexOfFirst { it.id == visitId }; if (i < 0) return
        val v = visits[i]
        visits[i] = v.copy(files = v.files.map { if (it.path == path) it.copy(text = text.take(20000)) else it }); save()
    }
    fun deleteVisit(ctx: android.content.Context, id: String) {
        visits.firstOrNull { it.id == id }?.let { v ->
            v.reminderId?.let { r -> reminders.removeAll { it.id == r } }
            java.io.File(ctx.filesDir, "visits/$id").deleteRecursively()
        }
        visits.removeAll { it.id == id }; save()
    }

    // ---- изтриване с „Върни“ ----
    /** Маха изследването, но го пази, за да може да се върне. */
    fun removeTest(id: String): (() -> Unit)? {
        val t = tests.firstOrNull { it.id == id } ?: return null
        val linked = slips.filter { it.testId == id }.map { it.id }
        deleteTest(id)
        return { tests += t; slips.replaceAll { if (it.id in linked) it.copy(testId = id) else it }; save() }
    }

    /** Маха прегледа от списъка; файловете се трият чак в [deleteVisit], ако не се върне. */
    fun removeVisit(id: String): (() -> Unit)? {
        val v = visits.firstOrNull { it.id == id } ?: return null
        val r = v.reminderId?.let { rid -> reminders.firstOrNull { it.id == rid } }
        visits.removeAll { it.id == id }; r?.let { reminders.remove(it) }; save()
        return { visits += v; r?.let { reminders += it }; save() }
    }

    fun removeMed(id: String): (() -> Unit)? {
        val m = meds.firstOrNull { it.id == id } ?: return null
        deleteMed(id)
        return { meds += m; save() }
    }
    fun feelOf(pid: String) = feel.filter { it.profileId == pid }.sortedBy { it.date }
    fun saveFeel(e: FeelEntry) { feel.removeAll { it.profileId == e.profileId && it.date == e.date }; feel += e; save() }
    fun markScreen(pid: String, item: String, date: String?) { if (date == null) screenDone.remove("$pid:$item") else screenDone["$pid:$item"] = date; save() }
    fun donationsOf(pid: String) = donations.filter { it.profileId == pid }.sortedByDescending { it.date }
    fun addDonation(d: Donation) { donations += d; save() }
    fun deleteDonation(id: String) { donations.removeAll { it.id == id }; save() }
    fun vitalsOf(pid: String, kind: String) = vitals.filter { it.profileId == pid && it.kind == kind }.sortedBy { it.time }
    fun addVitals(vs: List<Vital>): Int {
        // The same reading from Health Connect twice is kept once.
        // Daily totals (steps, calories, sleep) are replaced: today's number grows during the day.
        val daily = setOf("steps", "kcal", "sleep")
        vs.filter { it.kind in daily }.forEach { v -> vitals.removeAll { it.profileId == v.profileId && it.kind == v.kind && it.time.take(10) == v.time.take(10) } }
        val fresh = vs.filter { v -> v.kind in daily || vitals.none { it.profileId == v.profileId && it.kind == v.kind && it.time.take(16) == v.time.take(16) } }
        vitals += fresh; if (fresh.isNotEmpty()) save(); return fresh.size
    }
    fun deleteVital(id: String) { vitals.removeAll { it.id == id }; save() }
    fun addReminder(r: Reminder) { reminders += r; save() }
    fun doneReminder(id: String) { reminders.removeAll { it.id == id }; save() }
    fun renameProfile(id: String, name: String) { profiles.replaceAll { if (it.id == id) it.copy(name = name.trim()) else it }; save() }
    fun deleteProfile(id: String) {
        if (id == "me") return
        profiles.removeAll { it.id == id }; tests.removeAll { it.profileId == id }; slips.removeAll { it.profileId == id }
        reminders.removeAll { it.profileId == id }; feel.removeAll { it.profileId == id }; visits.removeAll { it.profileId == id }; donations.removeAll { it.profileId == id }; meds.removeAll { it.profileId == id }; vitals.removeAll { it.profileId == id }
        if (current.value == id) current.value = "me"
        save()
    }

    /** Какво се е случило с данните при зареждане – показва се веднъж в приложението. */
    var notice by mutableStateOf("")
    /** Записи, които не се прочетоха при последното зареждане. */
    private var skipped = 0

    /**
     * Зарежда данните. Един повреден запис не спира останалите; ако целият файл е повреден, се ползва копието от последния добър ден.
     * Повреденият файл винаги се пази отделно, никога не се презаписва.
     */
    @Synchronized
    internal fun open(f: File) {
        file = f
        val bak = File(f.parentFile, "data.bak.json")
        if (!f.exists() && !bak.exists()) return
        if (read(f)) {
            if (skipped > 0) {
                keepBroken(f)
                notice = "$skipped ${if (skipped == 1) "запис не се прочете" else "записа не се прочетоха"}. Всичко останало е тук, а оригиналният файл е запазен на телефона."
                save()
            } else if (!bak.exists() || System.currentTimeMillis() - bak.lastModified() > 20 * 3600_000L) runCatching { f.copyTo(bak, overwrite = true) }
            return
        }
        val had = f.exists()
        if (had) keepBroken(f)
        if (read(bak)) {
            notice = "Файлът с данните беше повреден. Върнах последното добро копие" +
                (if (bak.exists()) " от ${dayBg(bak.lastModified())}" else "") + ". Провери дали последните ти записи са тук."
            save()
        } else {
            clear()
            notice = "Файлът с данните е повреден и не се отваря. Запазих го на телефона. Ако имаш резервно копие, върни го от Настройки."
        }
    }

    private fun dayBg(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString().split("-").reversed().joinToString(".")

    private fun keepBroken(f: File) = runCatching {
        f.copyTo(File(f.parentFile, "povreden-${System.currentTimeMillis()}-${f.name}"), overwrite = true)
        f.parentFile?.listFiles()?.filter { it.name.startsWith("povreden-") && it.name.endsWith("-" + f.name) }?.sortedByDescending { it.name }?.drop(3)?.forEach { it.delete() }
    }

    private fun read(f: File): Boolean = f.exists() && runCatching { fromJson(JSONObject(f.readText())) }.isSuccess

    /** Всеки запис поотделно: ако един е повреден, се прескача и се брои. */
    private inline fun JSONArray.each(use: (JSONObject) -> Unit) {
        for (i in 0 until length()) try { use(getJSONObject(i)) } catch (e: Exception) { skipped++ }
    }

    private fun clear() {
        profiles.clear(); tests.clear(); slips.clear(); reminders.clear(); nudged.clear(); extra.clear(); meds.clear(); vitals.clear(); learned.clear(); learnedNames.clear()
        glabDone.clear(); donations.clear(); visits.clear(); feel.clear(); screenDone.clear()
    }

    /** Маха човека с всичко негово; връща как да се върне. Файловете към прегледите се трият отделно, след като изтече „Върни“. */
    fun removeProfile(id: String): (() -> Unit)? {
        val i = profiles.indexOfFirst { it.id == id }
        if (i < 0 || id == "me") return null
        val p = profiles[i]
        val t = tests.filter { it.profileId == id }; val s = slips.filter { it.profileId == id }; val r = reminders.filter { it.profileId == id }
        val fe = feel.filter { it.profileId == id }; val vi = visits.filter { it.profileId == id }; val dn = donations.filter { it.profileId == id }
        val md = meds.filter { it.profileId == id }; val vt = vitals.filter { it.profileId == id }
        val keys = vi.map { "q:${it.id}" } + "hab:$id"
        val ex = extra.filterKeys { it in keys }.toMap()
        val sc = screenDone.filterKeys { it.startsWith("$id:") }
        val nd = nudged.filterKeys { it == id || it.contains(":$id:") }
        ex.keys.forEach { extra.remove(it) }; sc.keys.forEach { screenDone.remove(it) }; nd.keys.forEach { nudged.remove(it) }
        deleteProfile(id)
        return {
            profiles.add(i.coerceAtMost(profiles.size), p)
            tests += t; slips += s; reminders += r; feel += fe; visits += vi; donations += dn; meds += md; vitals += vt
            extra.putAll(ex); screenDone.putAll(sc); nudged.putAll(nd); save()
        }
    }

    private fun JSONObject.str(k: String) = optString(k, "")

    private fun fromJson(o: JSONObject) {
        clear(); skipped = 0
        backupDir = o.optString("bkdir"); backupLast = o.optString("bklast")
        o.optJSONObject("screen")?.let { n -> n.keys().forEach { screenDone[it] = n.getString(it) } }
        o.optJSONArray("feel")?.let { a ->
            a.each { f ->
                val vv = f.optJSONObject("v")?.let { m -> m.keys().asSequence().associateWith { m.getInt(it) } } ?: emptyMap()
                feel += FeelEntry(f.getString("id"), f.getString("p"), f.getString("d"), vv, f.str("n"))
            }
        }
        o.optJSONObject("learned")?.let { n -> n.keys().forEach { learned[it] = n.getString(it) } }
        glabDone.clear(); o.optJSONArray("glab")?.let { a -> for (i in 0 until a.length()) glabDone += a.getString(i) }
        learnedNames.clear()
        o.optJSONObject("learnedN")?.let { n -> n.keys().forEach { learnedNames[it] = n.getString(it) } }
        o.optJSONArray("profiles")?.let { a ->
            a.each { p ->
                val fav = p.optJSONArray("fav")?.let { f -> (0 until f.length()).map { f.getString(it) } } ?: emptyList()
                val tg = p.optJSONObject("tg")?.let { t ->
                    t.keys().asSequence().associateWith { k -> t.getJSONObject(k).let { it.getDouble("v") to it.optBoolean("below", true) } }
                } ?: emptyMap()
                profiles += Profile(p.getString("id"), p.getString("name"), p.str("blood"), p.str("h"), p.str("w"), p.str("all"), p.str("cond"), p.str("meds"),
                    p.optInt("rem", 12), fav, tg, p.str("sex"), p.str("by"), p.str("diet"), p.str("born"))
            }
        }
        o.optJSONArray("tests")?.let { a ->
            a.each { t ->
                val rs = t.getJSONArray("r")
                val readings = (0 until rs.length()).map { j ->
                    val r = rs.getJSONObject(j)
                    Reading(r.getString("m"), r.getDouble("v"), r.optString("u"),
                        if (r.has("lo")) r.getDouble("lo") else null, if (r.has("hi")) r.getDouble("hi") else null, r.optString("raw"),
                        if (r.has("t")) r.getString("t") else null)
                }
                val cond = t.optJSONArray("cond")?.let { c -> (0 until c.length()).map { c.getString(it) } } ?: emptyList()
                tests += LabTest(t.getString("id"), t.getString("p"), t.getString("date"), t.getString("lab"), t.optString("src"), readings, t.optLong("added"), t.str("note"),
                    cond, if (t.has("cd")) t.getInt("cd") else null)
            }
        }
        o.optJSONArray("slips")?.let { a ->
            a.each {
                slips += Slip(it.getString("id"), it.getString("p"), it.getString("lab"), it.getString("user"), it.getString("pass"), it.optLong("added"), it.optString("test").ifEmpty { null }, it.optBoolean("bad"), it.optLong("try"))
            }
        }
        o.optJSONArray("rem")?.let { a ->
            a.each { reminders += Reminder(it.getString("id"), it.getString("p"), it.getString("date"), it.getString("text")) }
        }
        o.optJSONArray("meds")?.let { a ->
            a.each { meds += Med(it.getString("id"), it.getString("p"), it.getString("name"), it.str("dose"), it.getString("start"), it.str("end").ifEmpty { null }) }
        }
        o.optJSONArray("don")?.let { a ->
            a.each { donations += Donation(it.getString("id"), it.getString("p"), it.getString("date"), it.optString("type", "whole"), it.str("place")) }
        }
        o.optJSONArray("visits")?.let { a ->
            a.each { v ->
                val fs = v.optJSONArray("files")?.let { f -> (0 until f.length()).map { f.getJSONObject(it).let { x -> Attachment(x.getString("n"), x.getString("p"), x.optString("m"), x.optString("t")) } } } ?: emptyList()
                visits += Visit(v.getString("id"), v.getString("p"), v.getString("date"), v.str("spec"), v.optString("kind", "Преглед"), v.str("doc"), v.str("place"),
                    v.str("reason"), v.str("notes"), v.str("next").ifEmpty { null }, v.optBoolean("booked", true), v.str("rem").ifEmpty { null }, fs, v.str("nt"))
            }
        }
        o.optJSONArray("vit")?.let { a ->
            a.each {
                vitals += Vital(it.getString("id"), it.getString("p"), it.getString("t"), it.getString("k"), it.getDouble("a"), if (it.has("b")) it.getDouble("b") else null, it.str("src"))
            }
        }
        o.optJSONObject("nudged")?.let { n -> n.keys().forEach { nudged[it] = n.getString(it) } }
        o.optJSONObject("extra")?.let { n -> n.keys().forEach { extra[it] = n.getString(it) } }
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
                    .put("all", p.allergies).put("sex", p.sex).put("by", p.birthYear).put("born", p.born).put("diet", p.diet).put("cond", p.conditions).put("meds", p.meds).put("rem", p.remindMonths)
                    .put("fav", JSONArray(p.favorites))
                    .put("tg", JSONObject().apply { p.targets.forEach { (k, v) -> put(k, JSONObject().put("v", v.first).put("below", v.second)) } }))
            }
        })
        o.put("tests", JSONArray().apply {
            tests.forEach { t ->
                put(JSONObject().put("id", t.id).put("p", t.profileId).put("date", t.date).put("lab", t.lab).put("src", t.source).put("added", t.added).put("note", t.note).put("cond", JSONArray(t.cond)).apply { t.cycleDay?.let { put("cd", it) } }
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
            slips.forEach { put(JSONObject().put("id", it.id).put("p", it.profileId).put("lab", it.lab).put("user", it.user).put("pass", it.pass).put("added", it.added).put("test", it.testId ?: "").put("bad", it.badLogin).put("try", it.lastTry)) }
        })
        o.put("rem", JSONArray().apply { reminders.forEach { put(JSONObject().put("id", it.id).put("p", it.profileId).put("date", it.date).put("text", it.text)) } })
        o.put("meds", JSONArray().apply { meds.forEach { put(JSONObject().put("id", it.id).put("p", it.profileId).put("name", it.name).put("dose", it.dose).put("start", it.start).put("end", it.end ?: "")) } })
        o.put("vit", JSONArray().apply { vitals.forEach { v -> put(JSONObject().put("id", v.id).put("p", v.profileId).put("t", v.time).put("k", v.kind).put("a", v.a).put("src", v.src).apply { v.b?.let { put("b", it) } }) } })
        o.put("bkdir", backupDir).put("bklast", backupLast)
        o.put("screen", JSONObject().apply { screenDone.forEach { (k, v) -> put(k, v) } })
        o.put("feel", JSONArray().apply { feel.forEach { f -> put(JSONObject().put("id", f.id).put("p", f.profileId).put("d", f.date).put("n", f.note).put("v", JSONObject().apply { f.v.forEach { (k, x) -> put(k, x) } })) } })
        o.put("visits", JSONArray().apply {
            visits.forEach { v ->
                put(JSONObject().put("id", v.id).put("p", v.profileId).put("date", v.date).put("spec", v.specialty).put("kind", v.kind).put("doc", v.doctor)
                    .put("place", v.place).put("reason", v.reason).put("notes", v.notes).put("next", v.next ?: "").put("booked", v.booked).put("rem", v.reminderId ?: "").put("nt", v.nextTime)
                    .put("files", JSONArray().apply { v.files.forEach { put(JSONObject().put("n", it.name).put("p", it.path).put("m", it.mime).apply { if (it.text.isNotEmpty()) put("t", it.text) }) } }))
            }
        })
        o.put("don", JSONArray().apply { donations.forEach { put(JSONObject().put("id", it.id).put("p", it.profileId).put("date", it.date).put("type", it.type).put("place", it.place)) } })
        o.put("learned", JSONObject().apply { learned.forEach { (k, v) -> put(k, v) } })
        o.put("glab", JSONArray(glabDone.toList()))
        o.put("learnedN", JSONObject().apply { learnedNames.forEach { (k, v) -> put(k, v) } })
        o.put("nudged", JSONObject().apply { nudged.forEach { (k, v) -> put(k, v) } })
        o.put("extra", JSONObject().apply { extra.forEach { (k, v) -> put(k, v) } })
        return o
    }

    @Synchronized
    fun save() {
        val tmp = File(file.parentFile, "data.json.tmp")
        val bytes = toJson().toString().toByteArray()
        // Докрай на диска, преди да смени стария файл – при внезапно изключване остава единият от двата цял.
        java.io.FileOutputStream(tmp).use { it.write(bytes); it.flush(); it.fd.sync() }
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
        o.put("bkdir", backupDir).put("bklast", backupLast)
        // Ако копието се окаже повредено, сегашните данни остават.
        val before = toJson()
        try { fromJson(o) } catch (e: Exception) { fromJson(before); return false }
        if (skipped > 0) notice = "$skipped ${if (skipped == 1) "запис от копието не се прочете" else "записа от копието не се прочетоха"}. Останалото е върнато."
        Markers.setLearned(HashMap(learned)); save(); app?.let { moveMedsToApteka(it) }; true
    }.getOrDefault(false)
}
