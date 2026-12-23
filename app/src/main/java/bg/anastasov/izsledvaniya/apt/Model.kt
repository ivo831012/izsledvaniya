package bg.anastasov.izsledvaniya.apt

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Видове опаковки. */
enum class Form(val title: String, val unit: String, val tag: String) {
    TAB("Таблетки", "табл.", "ТБЛ"),
    CAP("Капсули", "капс.", "КАП"),
    SYR("Сироп", "бр.", "СИР"),
    DROP("Капки", "бр.", "КПК"),
    SPRAY("Спрей", "бр.", "СПР"),
    CREAM("Мехлем", "бр.", "МЕХ"),
    SACH("Сашета", "саш.", "САШ"),
    GRAN("Гранули", "гран.", "ГРН"),
    POWDER("Прах", "доз.", "ПРХ"),
    AMP("Ампули", "амп.", "АМП"),
    OTHER("Друго", "бр.", "ДР");

    companion object { fun of(s: String) = entries.firstOrNull { it.name == s } ?: OTHER }
}

/** Лекарство, хранителна добавка или хомеопатия. */
enum class MedKind(val title: String) {
    MED("Лекарство"), SUPP("Добавка"), HOMEO("Хомеопатия");
    companion object { fun of(s: String) = entries.firstOrNull { it.name == s } ?: MED }
}

val Categories = listOf("Болка и температура", "Простуда", "Алергия", "Стомах", "Сърце и кръвно", "Кожа и рани", "Витамини", "Деца", "Друго")

/** Напомняне за прием: часове (минути от полунощ), дни (бит 0 = понеделник) и колко наведнъж. */
/** Разписание: часове (минути от полунощ), дни от седмицата, по колко; [from]–[to] = периодът на прием (ISO, празно = без граница). */
data class Plan(val times: List<Int>, val days: Int = 127, val amount: Int = 1, val from: String = "", val to: String = "") {
    fun on(d: LocalDate): Boolean {
        if (days and (1 shl (d.dayOfWeek.value - 1)) == 0) return false
        val s = d.toString()
        if (from.isNotEmpty() && s < from) return false
        if (to.isNotEmpty() && s > to) return false
        return true
    }
}

data class Med(
    val id: Long,
    val name: String,
    val form: Form = Form.TAB,
    val qty: Int = -1,
    val expY: Int = 0,
    val expM: Int = 0,
    /** Профилът от „Изследвания“ ("" = общо). */
    val owner: String = "",
    val cat: String = "",
    val note: String = "",
    val opened: Long = 0,
    val gtin: String = "",
    val photo: String = "",
    val added: Long = System.currentTimeMillis(),
    val plan: Plan? = null,
    val kind: MedKind = MedKind.MED,
    /** Сила на една таблетка/капсула: „2000 IU“, „500 мг“, „C30“. */
    val strength: String = "",
    /** Кога е свършило/изхвърлено (мс) и защо – тогава стои в „Използвани“. */
    val gone: Long = 0,
    val goneWhy: String = "",
) {
    val hasExp get() = expY > 0 && expM in 1..12
    fun expEnd(): LocalDate? = if (hasExp) YearMonth.of(expY, expM).atEndOfMonth() else null
    fun daysLeft(today: LocalDate = LocalDate.now()): Long? = expEnd()?.let { ChronoUnit.DAYS.between(today, it) }
    fun state(today: LocalDate = LocalDate.now()): Exp {
        val d = daysLeft(today) ?: return Exp.UNKNOWN
        return when {
            d < 0 -> Exp.EXPIRED
            d <= 60 -> Exp.SOON
            else -> Exp.OK
        }
    }
    val expText get() = if (hasExp) "%02d.%d".format(expM, expY) else "без срок"
}

enum class Exp(val title: String) { EXPIRED("Изтекло"), SOON("Изтича скоро"), OK("Наред"), UNKNOWN("Без срок") }

/** Човек от семейството: името, кръвта, алергиите и заболяванията идват от профила в „Изследвания“. */
data class Member(
    val id: String,
    val name: String,
    val relation: String = "",
    val age: String = "",
    val blood: String = "",
    val allergies: String = "",
    val conditions: String = "",
    val doctor: String = "",
    val doctorPhone: String = "",
    val contact: String = "",
    val contactPhone: String = "",
    val color: Int = 0,
)

/** Изпита (или пропусната) доза. slot = минутата по разписание (епоха в минути). */
data class Take(val med: Long, val slot: Long, val at: Long, val skipped: Boolean = false)

data class Settings(
    val theme: Int = 0,
    val expiryAlerts: Boolean = true,
    val alertHour: Int = 10,
    val notified: Map<Long, Int> = emptyMap(),
    val known: Map<String, String> = emptyMap(),
    val askedNotif: Boolean = false,
    /** Ако дозата не се отбележи – пак след толкова минути, до 3 пъти (0 = не повтаряй). */
    val repeat: Int = 15,
)

data class Db(
    /** Лекарствата в аптечката сега. */
    val meds: List<Med> = emptyList(),
    /** Използвани: свършили или изхвърлени – с историята им. */
    val used: List<Med> = emptyList(),
    val members: List<Member> = emptyList(),
    val takes: List<Take> = emptyList(),
    val settings: Settings = Settings(),
)

// ---------- JSON ----------

private fun JSONObject.s(k: String) = optString(k, "")

fun Med.json() = JSONObject().apply {
    put("id", id); put("name", name); put("form", form.name); put("qty", qty); put("expY", expY); put("expM", expM)
    put("owner", owner); put("cat", cat); put("note", note); put("opened", opened); put("gtin", gtin); put("photo", photo); put("added", added)
    plan?.let { p -> put("plan", JSONObject().put("times", JSONArray(p.times)).put("days", p.days).put("amount", p.amount).put("from", p.from).put("to", p.to)) }
    put("kind", kind.name); put("str", strength); put("gone", gone); put("why", goneWhy)
}

fun medOf(o: JSONObject) = Med(
    o.getLong("id"), o.s("name"), Form.of(o.s("form")), o.optInt("qty", -1), o.optInt("expY"), o.optInt("expM"),
    ownerOf(o), o.s("cat"), o.s("note"), o.optLong("opened"), o.s("gtin"), o.s("photo"), o.optLong("added"),
    o.optJSONObject("plan")?.let { p ->
        val t = p.optJSONArray("times") ?: JSONArray()
        Plan((0 until t.length()).map { t.getInt(it) }, p.optInt("days", 127), p.optInt("amount", 1), p.optString("from"), p.optString("to"))
    },
    MedKind.of(o.s("kind")).let { k -> if (k == MedKind.MED && o.s("kind").isEmpty() && o.s("cat") == "Витамини") MedKind.SUPP else k },
    o.s("str"),
    o.optLong("gone"), o.s("why"),
)

fun Member.json() = JSONObject().apply {
    put("id", id); put("name", name); put("relation", relation); put("age", age); put("blood", blood); put("allergies", allergies)
    put("conditions", conditions); put("doctor", doctor); put("doctorPhone", doctorPhone); put("contact", contact); put("contactPhone", contactPhone); put("color", color)
}

fun memberOf(o: JSONObject) = Member(
    o.get("id").toString(), o.s("name"), o.s("relation"), o.s("age"), o.s("blood"), o.s("allergies"), o.s("conditions"),
    o.s("doctor"), o.s("doctorPhone"), o.s("contact"), o.s("contactPhone"), o.optInt("color")
)

fun Db.json(): String = JSONObject().apply {
    put("meds", JSONArray().apply { meds.forEach { put(it.json()) } })
    put("used", JSONArray().apply { used.forEach { put(it.json()) } })
    put("members", JSONArray().apply { members.forEach { put(it.json()) } })
    put("takes", JSONArray().apply { takes.forEach { put(JSONObject().put("m", it.med).put("s", it.slot).put("a", it.at).put("k", it.skipped)) } })
    put("settings", JSONObject().apply {
        put("theme", settings.theme); put("expiryAlerts", settings.expiryAlerts); put("alertHour", settings.alertHour)
        put("askedNotif", settings.askedNotif); put("repeat", settings.repeat)
        put("notified", JSONObject().apply { settings.notified.forEach { (k, v) -> put(k.toString(), v) } })
        put("known", JSONObject().apply { settings.known.forEach { (k, v) -> put(k, v) } })
    })
}.toString()

fun dbOf(text: String): Db {
    val o = JSONObject(text)
    fun arr(k: String) = o.optJSONArray(k) ?: JSONArray()
    val meds = arr("meds").let { a -> (0 until a.length()).mapNotNull { runCatching { medOf(a.getJSONObject(it)) }.getOrNull() } }
    val used = arr("used").let { a -> (0 until a.length()).mapNotNull { runCatching { medOf(a.getJSONObject(it)) }.getOrNull() } }
    val members = arr("members").let { a -> (0 until a.length()).mapNotNull { runCatching { memberOf(a.getJSONObject(it)) }.getOrNull() } }
    val takes = arr("takes").let { a ->
        (0 until a.length()).mapNotNull { i ->
            runCatching { a.getJSONObject(i).let { Take(it.getLong("m"), it.getLong("s"), it.getLong("a"), it.optBoolean("k")) } }.getOrNull()
        }
    }
    val so = o.optJSONObject("settings") ?: JSONObject()
    val notified = HashMap<Long, Int>()
    so.optJSONObject("notified")?.let { n -> n.keys().forEach { k -> k.toLongOrNull()?.let { notified[it] = n.optInt(k) } } }
    val known = HashMap<String, String>()
    so.optJSONObject("known")?.let { n -> n.keys().forEach { k -> known[k] = n.optString(k) } }
    return Db(
        meds, used, members, takes,
        Settings(so.optInt("theme"), so.optBoolean("expiryAlerts", true), so.optInt("alertHour", 10), notified, known, so.optBoolean("askedNotif"), so.optInt("repeat", 15))
    )
}

/** Старите данни пазеха собственика като число; празно или 0 = общо. */
private fun ownerOf(o: JSONObject): String = o.opt("owner")?.toString()?.takeIf { it.isNotEmpty() && it != "0" && it != "null" } ?: ""
