package bg.anastasov.izsledvaniya.data

import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** Навиците на човека – попълват се веднъж месечно и влизат в съветите и оценките на риска. */
data class Habits(
    val date: String = "",
    /** "no", "past", "yes" */
    val smoke: String = "",
    /** Питиета алкохол седмично. */
    val alcohol: Int = -1,
    /** Часове сън средно. */
    val sleep: Double = -1.0,
    /** Поне 30 мин движение на ден. */
    val active: Boolean? = null,
    /** Плодове/зеленчуци всеки ден. */
    val veg: Boolean? = null,
    /** Стрес 1 (спокойно) … 5 (много). */
    val stress: Int = 0,
    /** Обиколка на талията, см (0 = не е въведена). */
    val waist: Int = 0,
    /** Диабет в семейството: "", "none", "far" (баба/дядо, леля, братовчед), "near" (родител, брат/сестра, дете). */
    val familyDiabetes: String = "",
    /** Сърдечен инфаркт/инсулт при близък роднина преди 55 (м) / 65 (ж). */
    val familyHeart: Boolean? = null,
    /** Взима лекарство за кръвно. */
    val bpMeds: Boolean? = null,
    /** Някога висока кръвна захар (при преглед, бременност, болест). */
    val highSugar: Boolean? = null,
) {
    fun json(): String = JSONObject().apply {
        put("d", date); put("s", smoke); put("a", alcohol); put("sl", sleep); active?.let { put("ac", it) }; veg?.let { put("v", it) }
        put("st", stress); put("w", waist); put("fd", familyDiabetes); familyHeart?.let { put("fh", it) }; bpMeds?.let { put("bm", it) }
        highSugar?.let { put("hs", it) }
    }.toString()

    companion object {
        fun of(s: String?): Habits? = s?.let { t -> runCatching {
            val o = JSONObject(t)
            fun b(k: String) = if (o.has(k)) o.getBoolean(k) else null
            Habits(o.optString("d"), o.optString("s"), o.optInt("a", -1), o.optDouble("sl", -1.0), b("ac"), b("v"), o.optInt("st"),
                o.optInt("w"), o.optString("fd"), b("fh"), b("bm"), b("hs"))
        }.getOrNull() }
    }
}

object HabitsStore {
    fun of(pid: String): Habits? = Habits.of(Store.extra["hab:$pid"])
    fun save(pid: String, h: Habits) = Store.setExtra("hab:$pid", h.copy(date = LocalDate.now().toString()).json())
    /** Време е да се попълнят отново (веднъж месечно). */
    fun due(pid: String): Boolean {
        val d = of(pid)?.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return true
        return d.plusMonths(1).isBefore(LocalDate.now().plusDays(1))
    }

    /** Кратки съвети от навиците. */
    fun tips(h: Habits): List<String> = buildList {
        if (h.smoke == "yes") add("Цигарите удвояват риска за сърцето. Отказването е най-силното нещо, което можеш да направиш – личният лекар може да помогне.")
        if (h.alcohol >= 14) add("${h.alcohol} питиета седмично е много – вдига кръвното, триглицеридите и ГГТ. Целта е под 7, с поне 2 дни без алкохол.")
        if (h.sleep in 0.0..6.4) add("Под 6.5 часа сън вдига кръвното и захарта. Опитай да лягаш по едно и също време.")
        if (h.active == false) add("Поне 30 минути бързо ходене на ден свалят кръвното, захарта и холестерола.")
        if (h.veg == false) add("Зеленчуци и плодове всеки ден – фибрите свалят холестерола и пазят червата.")
        if (h.stress >= 4) add("Много стрес: кратки паузи за дишане, движение и сън помагат. Ако продължава, говори с лекар.")
    }
}

/** Оценки на риска от данните в приложението. */
object Risk {
    class Result(val title: String, val value: String, val level: Int, val text: String, val missing: List<String> = emptyList())

    private fun last(pid: String, id: String): Double? = Store.history(pid, id).lastOrNull { it.first.text == null && Recent.ok(it.second.date) }?.first?.let { Units.base(it) }

    private fun age(p: Profile): Int? = p.ageAt(LocalDate.now())?.toInt()

    private fun sbp(pid: String): Double? = Store.vitalsOf(pid, "bp").takeLast(5).map { it.a }.takeIf { it.isNotEmpty() }?.average()

    private fun diabetic(p: Profile, pid: String): Boolean =
        Regex("диабет|захарен", RegexOption.IGNORE_CASE).containsMatchIn(p.conditions) || (last(pid, "hba1c") ?: 0.0) >= 6.5

    /** SCORE2 (ESC 2021) – 10-годишен риск от инфаркт/инсулт; България е регион с много висок риск. Възраст 40–69. */
    fun score2(pid: String): Result {
        val p = Store.profile(pid); val h = HabitsStore.of(pid)
        val miss = ArrayList<String>()
        val a = age(p); if (a == null) miss += "възраст"
        val male = p.sex == "m"; if (p.sex !in listOf("m", "f")) miss += "пол"
        val sb = sbp(pid); if (sb == null) miss += "кръвно"
        val tc = last(pid, "chol"); if (tc == null) miss += "общ холестерол"
        val hdl = last(pid, "hdl"); if (hdl == null) miss += "HDL"
        if (h?.smoke.isNullOrEmpty()) miss += "пушене (Навици)"
        if (miss.isNotEmpty()) return Result("Риск за сърцето (SCORE2)", "—", -1, "Липсва или е отпреди повече от 2 години: ${miss.joinToString(", ")}.", miss)
        if (a!! < 40 || a > 69) return Result("Риск за сърцето (SCORE2)", "—", -1, "Скалата е за 40–69 години.")
        val smoker = if (h!!.smoke == "yes") 1.0 else 0.0
        val dm = if (diabetic(p, pid)) 1.0 else 0.0
        val cage = (a - 60) / 5.0; val csbp = (sb!! - 120) / 20.0; val ctc = tc!! - 6; val chdl = (hdl!! - 1.3) / 0.5
        val x = if (male)
            0.3742 * cage + 0.6012 * smoker + 0.2777 * csbp + 0.6457 * dm + 0.1458 * ctc - 0.2698 * chdl -
                0.0755 * smoker * cage - 0.0255 * csbp * cage - 0.0281 * ctc * cage + 0.0426 * chdl * cage - 0.0983 * dm * cage
        else
            0.4648 * cage + 0.7744 * smoker + 0.3131 * csbp + 0.8096 * dm + 0.1002 * ctc - 0.2606 * chdl -
                0.1088 * smoker * cage - 0.0277 * csbp * cage - 0.0226 * ctc * cage + 0.0613 * chdl * cage - 0.1272 * dm * cage
        val s0 = if (male) 0.9605 else 0.9776
        val raw = 1 - Math.pow(s0, exp(x))
        val (k1, k2) = if (male) 0.5836 to 0.8294 else 0.9412 to 0.8329
        val risk = (1 - exp(-exp(k1 + k2 * ln(-ln(1 - raw))))) * 100
        val (mid, high) = if (a < 50) 2.5 to 7.5 else 5.0 to 10.0
        val lvl = when { risk < mid -> 0; risk < high -> 1; else -> 2 }
        val word = listOf("нисък до умерен", "висок", "много висок")[lvl]
        return Result("Риск за сърцето (SCORE2)", "%.1f%%".format(risk), lvl,
            "Вероятност за инфаркт или инсулт в следващите 10 години – $word за възрастта ти. " +
                (if (lvl > 0) "Покажи го на личния лекар: кръвното, LDL и цигарите са най-важни." else "Пази кръвното и LDL в норма."))
    }

    /** FINDRISC – риск от диабет тип 2 за 10 години. */
    fun findrisc(pid: String): Result {
        val p = Store.profile(pid); val h = HabitsStore.of(pid)
        val a = age(p)
        val hgt = p.height.replace(',', '.').toDoubleOrNull(); val wgt = p.weight.replace(',', '.').toDoubleOrNull()
        val miss = ArrayList<String>()
        if (a == null) miss += "възраст"; if (hgt == null || wgt == null) miss += "ръст и тегло (Профил)"
        if (h == null || h.waist == 0) miss += "талия (Навици)"; if (h?.active == null) miss += "движение (Навици)"
        if (miss.isNotEmpty()) return Result("Риск от диабет (FINDRISC)", "—", -1, "Липсва или е отпреди повече от 2 години: ${miss.joinToString(", ")}.", miss)
        var pts = 0
        pts += when { a!! < 45 -> 0; a < 55 -> 2; a < 65 -> 3; else -> 4 }
        val bmi = wgt!! / ((hgt!! / 100) * (hgt / 100))
        pts += when { bmi < 25 -> 0; bmi <= 30 -> 1; else -> 3 }
        val w = h!!.waist; val male = p.sex != "f"
        pts += if (male) when { w < 94 -> 0; w <= 102 -> 3; else -> 4 } else when { w < 80 -> 0; w <= 88 -> 3; else -> 4 }
        if (h.active == false) pts += 2
        if (h.veg == false) pts += 1
        if (h.bpMeds == true) pts += 2
        val sugarEver = h.highSugar == true || Store.history(pid, "glu").any { (Units.base(it.first) ?: 0.0) > 6.1 } || Store.history(pid, "hba1c").any { (Units.base(it.first) ?: 0.0) >= 5.7 }
        if (sugarEver) pts += 5
        pts += when (h.familyDiabetes) { "near" -> 5; "far" -> 3; else -> 0 }
        val (lvl, txt) = when {
            pts < 7 -> 0 to "нисък (около 1 на 100)"
            pts <= 11 -> 0 to "леко повишен (около 1 на 25)"
            pts <= 14 -> 1 to "умерен (около 1 на 6)"
            pts <= 20 -> 2 to "висок (около 1 на 3)"
            else -> 2 to "много висок (около 1 на 2)"
        }
        return Result("Риск от диабет (FINDRISC)", "$pts т.", lvl, "Рискът за 10 години е $txt." +
            (if (lvl > 0) " Изследвай HbA1c и захар на гладно; движение и по-малко тегло го свалят най-много." else ""))
    }

    /** FIB-4 – фиброза на черния дроб от АСАТ, АЛАТ, тромбоцити и възраст. */
    fun fib4(pid: String): Result {
        val p = Store.profile(pid)
        val a = age(p); val ast = last(pid, "ast"); val alt = last(pid, "alt"); val plt = last(pid, "plt")
        val miss = listOfNotNull("възраст".takeIf { a == null }, "АСАТ".takeIf { ast == null }, "АЛАТ".takeIf { alt == null }, "тромбоцити".takeIf { plt == null })
        if (miss.isNotEmpty()) return Result("Черен дроб (FIB-4)", "—", -1, "Липсва или е отпреди повече от 2 години: ${miss.joinToString(", ")}.", miss)
        if (a!! < 35) return Result("Черен дроб (FIB-4)", "—", -1, "Скалата е за хора над 35 години.")
        val v = a * ast!! / (plt!! * sqrt(alt!!))
        val low = if (a >= 65) 2.0 else 1.3
        val lvl = when { v < low -> 0; v <= 2.67 -> 1; else -> 2 }
        return Result("Черен дроб (FIB-4)", "%.2f".format(v), lvl, when (lvl) {
            0 -> "Ниска вероятност за фиброза на черния дроб."
            1 -> "Неопределено – обсъди с лекаря (понякога се прави еластография)."
            else -> "Повишена вероятност за фиброза – покажи на гастроентеролог."
        })
    }

    fun all(pid: String) = listOf(score2(pid), findrisc(pid), fib4(pid))
}

/** Какво да поискаш на следващото изследване и защо. */
object NextTests {
    class Item(val markerId: String, val why: String)

    fun of(pid: String): List<Item> {
        val out = LinkedHashMap<String, String>()
        fun add(id: String, why: String) { if (!out.containsKey(id)) out[id] = why }
        val today = LocalDate.now()
        // 1) Влошава се 3 поредни пъти.
        runCatching { Drift.of(pid) }.getOrDefault(emptyList()).forEach { add(it.markerId, if (it.old) "влошаваше се до ${it.lastTest.date.take(4)} г. – провери дали продължава" else "влошава се 3 поредни пъти") }
        // 2) Заради лекарствата.
        Store.medsOf(pid).filter { it.end == null }.forEach { m -> MedWatch.due(pid, m.name).forEach { d -> add(d.marker, "заради ${m.name}") } }
        // 3) Последно извън нормата и е време за повторно.
        Recent.latest(pid).forEach { (id, pair) ->
            val (r, t) = pair
            val s = r.status()
            if (s == Status.LOW || s == Status.HIGH) {
                val due = runCatching { LocalDate.parse(t.date).plusMonths(Advice.recheckMonths(id, s).toLong()) }.getOrNull()
                if (due != null && !due.isAfter(today.plusDays(14))) add(id, if (s == Status.HIGH) "беше високо" else "беше ниско")
            }
        }
        // 4) Профилактика (изследвания от кръвта).
        runCatching {
            Screening.forPerson(Store.profile(pid)).filter { it.markers.isNotEmpty() }.forEach { i ->
                val st = Screening.state(pid, i)
                if (!st.due.isAfter(today)) i.markers.take(2).forEach { add(it, "профилактика: ${i.title.lowercase()}") }
            }
        }
        return out.map { Item(it.key, it.value) }
    }

    fun shareText(pid: String): String {
        val list = of(pid)
        return "Изследвания за ${Store.profile(pid).name}:\n" + list.joinToString("\n") { "• ${Markers.nameOf(it.markerId)}" } +
            "\n\n(от приложението „Изследвания“)"
    }
}

/** Кога свършва лекарство с напомняне: брой в кутията ÷ колко се пие на ден. */
object RunOut {
    fun days(m: bg.anastasov.izsledvaniya.apt.Med): Int? {
        val p = m.plan ?: return null
        if (m.qty < 0) return null
        val perWeek = p.times.size * p.amount * Integer.bitCount(p.days and 127)
        if (perWeek == 0) return null
        return (m.qty * 7.0 / perWeek).toInt()
    }
}

/** Въпроси към лекаря за един преглед – и отговорите след него. */
object Questions {
    data class Q(val text: String, val answer: String = "")

    fun of(visitId: String): List<Q> = runCatching {
        val a = org.json.JSONArray(Store.extra["q:$visitId"] ?: return emptyList())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Q(it.optString("t"), it.optString("a")) } }
    }.getOrDefault(emptyList())

    fun save(visitId: String, list: List<Q>) = Store.setExtra("q:$visitId",
        if (list.isEmpty()) null else org.json.JSONArray().apply { list.forEach { put(JSONObject().put("t", it.text).put("a", it.answer)) } }.toString())

    /** Предложения от данните: отклонения, влошаване, лекарства, взаимодействия. */
    fun suggest(pid: String, specialty: String): List<String> = buildList {
        val latest = Recent.latest(pid)
        val bad = latest.filter { (_, p) -> p.first.status() == Status.LOW || p.first.status() == Status.HIGH }
        bad.entries.take(4).forEach { (id, p) ->
            val r = p.first
            add("${Markers.nameOf(id)} е ${if (r.status() == Status.HIGH) "висок" else "нисък"} (${r.text ?: Num.show(r.value)}) – какво означава и трябва ли да се лекува?")
        }
        runCatching { Drift.of(pid) }.getOrDefault(emptyList()).take(2).forEach { d ->
            add("${Markers.nameOf(d.markerId)} ${if (d.old) "се влошаваше до ${d.lastTest.date.take(4)} г. и не е изследван оттогава – да го пусна ли пак?" else "се влошава 3 поредни изследвания – да се притеснявам ли?"}")
        }
        val taking = Store.medsOf(pid).filter { it.end == null }
        if (taking.isNotEmpty()) add("Взимам ${taking.take(5).joinToString(", ") { it.name }} – да продължа ли така, с тази доза?")
        Interactions.check(taking.map { it.name }).take(2).forEach { add("Може ли ${it.a} заедно с ${it.b}?") }
        NextTests.of(pid).takeIf { it.isNotEmpty() }?.let { n -> add("Може ли направление за: ${n.take(5).joinToString(", ") { Markers.nameOf(it.markerId) }}?") }
        if (specialty.contains("Личен", true)) add("Кои профилактични прегледи и изследвания ми се полагат безплатно тази година?")
        add("Кога да дойда на контролен преглед?")
    }
}
