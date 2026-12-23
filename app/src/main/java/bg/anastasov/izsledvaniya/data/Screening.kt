package bg.anastasov.izsledvaniya.data

import java.time.LocalDate

/**
 * Preventive checks by age and sex — what is usually recommended and how often.
 * Done is found on its own from visits (by specialty or kind) and lab results (by marker), or marked by hand.
 */
class ScreenItem(
    val id: String, val title: String, val why: String, val months: Int,
    val sex: String = "", val from: Int = 18, val to: Int = 120,
    val specialties: List<String> = emptyList(), val kinds: List<String> = emptyList(), val markers: List<String> = emptyList(),
    val vitals: List<String> = emptyList(),
    /** Видове, които се броят само ако в прегледа пише за точно това: „Ваксина“ → „тетанус“. */
    val named: Map<String, List<String>> = emptyMap()
) {
    /** Отговаря ли прегледът на тази точка. */
    fun matches(v: Visit): Boolean {
        if (v.specialty.isNotEmpty() && v.specialty in specialties) return true
        if (v.kind in kinds) return true
        val words = named[v.kind] ?: return false
        val text = (listOf(v.reason, v.notes, v.place) + v.files.map { it.name + " " + it.text }).joinToString(" ").lowercase()
        return words.any { text.contains(it) }
    }
}

class ScreenState(val item: ScreenItem, val last: String?, val due: LocalDate, val source: String)

object Screening {
    val all = listOf(
        ScreenItem("gp", "Профилактичен преглед при личния лекар", "Веднъж в годината е безплатен — кръвно, тегло, основни изследвания, направления.", 12, specialties = listOf("Личен лекар")),
        ScreenItem("blood", "Кръвна картина и биохимия", "Основните кръвни изследвания — захар, холестерол, бъбреци, черен дроб.", 12, markers = listOf("hgb", "glu", "chol", "crea")),
        ScreenItem("bp", "Кръвно налягане", "Високото кръвно дълго не се усеща. Поне веднъж в годината, при 40+ — по-често.", 12, vitals = listOf("bp")),
        ScreenItem("lipids", "Липиден профил (холестерол)", "До 40 г. — на 5 години, след 40 — всяка година.", 60, to = 39, markers = listOf("ldl", "chol")),
        ScreenItem("lipids40", "Липиден профил (холестерол)", "След 40 г. — всяка година; рискът за сърцето расте.", 12, from = 40, markers = listOf("ldl", "chol")),
        ScreenItem("sugar", "Кръвна захар", "След 40 г. или при наднормено тегло — всяка година (захар на гладно или HbA1c).", 12, from = 40, markers = listOf("glu", "hba1c")),
        ScreenItem("tsh", "Щитовидна жлеза (ТСХ)", "При жените след 35 — на около 5 години, по-рано при оплаквания.", 60, sex = "f", from = 35, markers = listOf("tsh")),
        ScreenItem("dent", "Зъболекар", "Преглед и почистване на зъбен камък — на 6 месеца.", 6, specialties = listOf("Зъболекар")),
        ScreenItem("eye", "Очен преглед", "До 40 — на 2 години; след 40 — всяка година, с измерване на очното налягане (глаукома).", 24, to = 39, specialties = listOf("Очен лекар")),
        ScreenItem("eye40", "Очен преглед и очно налягане", "След 40 — всяка година: глаукомата дълго не се усеща.", 12, from = 40, specialties = listOf("Очен лекар")),
        ScreenItem("skin", "Преглед на бенките", "Веднъж в годината при дерматолог, по-често при много бенки или изгаряния в детството.", 12, specialties = listOf("Дерматолог")),
        ScreenItem("ecg", "ЕКГ", "След 40 — на 1–2 години, при личния лекар или кардиолог.", 24, from = 40, kinds = listOf("ЕКГ"), specialties = listOf("Кардиолог")),
        ScreenItem("gyn", "Гинеколог и цитонамазка (ПАП тест)", "От 21 до 65 г. — преглед всяка година, цитонамазка на 1–3 години.", 12, sex = "f", from = 21, to = 65, specialties = listOf("Гинеколог")),
        ScreenItem("breast", "Мамография", "От 50 до 69 г. — на 2 години (от 40 — при препоръка или фамилна обремененост). Под 40 — ехография на гърдите.", 24, sex = "f", from = 50, to = 74, kinds = listOf("Мамография"),
            named = mapOf("Рентген" to listOf("мамограф", "гърд", "млечн"))),
        ScreenItem("psa", "Уролог и PSA", "Мъже след 50 (след 45 при фамилна обремененост) — разговор с уролог и PSA на 1–2 години.", 24, sex = "m", from = 50, to = 75, specialties = listOf("Уролог"), markers = listOf("psa")),
        ScreenItem("colon", "Дебело черво", "От 50 до 74 г. — тест за скрита кръв в изпражненията на 2 години или колоноскопия на 10.", 24, from = 50, to = 74, specialties = listOf("Гастроентеролог")),
        ScreenItem("abdo", "Ехография на коремни органи", "След 40 — на около 2 години: черен дроб, жлъчка, бъбреци. В прегледа напиши, че е на корем.", 24, from = 40,
            named = mapOf("Ехография" to listOf("корем", "абдомин", "черен дроб", "черния дроб", "жлъч", "бъбре", "панкреас", "далак"))),
        ScreenItem("bone", "Костна плътност (DEXA)", "Жени след 65, мъже след 70 — остеопорозата дълго не се усеща.", 24, from = 65, sex = "f"),
        ScreenItem("bonem", "Костна плътност (DEXA)", "Мъже след 70.", 24, from = 70, sex = "m"),
        ScreenItem("tetanus", "Ваксина срещу тетанус", "Реимунизация на 10 години. Като записваш ваксината, напиши в повода коя е.", 120,
            named = mapOf("Ваксина" to listOf("тетанус", "тетан", "дифтер", "столбняк", "tetan"))),
        ScreenItem("flu", "Ваксина срещу грип", "Всяка есен — особено след 65 и при хронични болести. Като записваш ваксината, напиши в повода коя е.", 12, from = 65,
            named = mapOf("Ваксина" to listOf("грип", "инфлуенц", "influenza", "vaxigrip")))
    )

    fun forPerson(p: Profile): List<ScreenItem> {
        val age = p.age
        return all.filter { i -> (i.sex.isEmpty() || p.sex.isEmpty() || i.sex == p.sex) && (age == null || age in i.from..i.to) }
            // Without an age, keep one of each pair (the general one).
            .filter { age != null || it.id !in setOf("lipids40", "eye40", "bonem") }
    }

    fun state(pid: String, i: ScreenItem): ScreenState {
        val c = ArrayList<Pair<String, String>>()
        Store.screenDone["$pid:${i.id}"]?.let { c += it to "отбелязано" }
        Store.visitsOf(pid).filter { i.matches(it) }
            .maxByOrNull { it.date }?.let { c += it.date to "преглед" }
        if (i.markers.isNotEmpty()) Store.testsOf(pid).firstOrNull { t -> t.readings.any { it.markerId in i.markers } }?.let { c += it.date to "изследване" }
        i.vitals.forEach { k -> Store.vitalsOf(pid, k).lastOrNull()?.let { c += it.time.take(10) to "измерване" } }
        val last = c.maxByOrNull { it.first }
        val due = last?.let { LocalDate.parse(it.first).plusMonths(i.months.toLong()) } ?: LocalDate.now()
        return ScreenState(i, last?.first, due, last?.second ?: "")
    }

    /** Items that are due now (never done or past their interval). */
    fun dueCount(pid: String): Int {
        val p = Store.profile(pid)
        return forPerson(p).count { !state(pid, it).due.isAfter(LocalDate.now()) }
    }
}
