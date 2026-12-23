package bg.anastasov.izsledvaniya.data

import java.time.LocalDate

/**
 * Опасни стойности – тези, за които лабораториите звънят на лекаря веднага.
 * Границите са в рамките на публикуваните списъци на болници (Singapore General, University of Iowa, RCH Melbourne, South Tees NHS);
 * не са норма, а праг „говори с лекар още днес“.
 */
object Critical {
    class Hit(val markerId: String, val name: String, val high: Boolean, val shown: String, val why: String)
    private class R(val lo: Double?, val hi: Double?, val low: String, val high: String)

    private val rules = mapOf(
        "k" to R(2.8, 6.0, "Много нисък калий може да наруши ритъма на сърцето.",
            "Много висок калий може да наруши ритъма на сърцето. Понякога е от самата проба – затова се повтаря веднага."),
        "na" to R(125.0, 155.0, "Много нисък натрий може да доведе до объркване и гърчове.", "Много висок натрий най-често е от тежко обезводняване."),
        "ca" to R(1.8, 3.0, "Много нисък калций дава изтръпване, крампи и засяга сърцето.", "Много висок калций засяга сърцето, бъбреците и съзнанието."),
        "mg" to R(0.45, 1.95, "Много нисък магнезий може да наруши ритъма на сърцето.", "Много висок магнезий отпуска мускулите и забавя сърцето."),
        "p" to R(0.35, null, "Много нисък фосфор отслабва мускулите и дишането.", ""),
        "glu" to R(2.5, 20.0, "Много ниска кръвна захар – ако човекът е в съзнание, веднага нещо сладко.", "Много висока кръвна захар – нужно е лечение още днес."),
        "crea" to R(null, 354.0, "", "Много висок креатинин – бъбреците може да не работят добре."),
        "urea" to R(null, 30.0, "", "Много висока урея – бъбреците може да не работят добре."),
        "hgb" to R(70.0, 200.0, "Тежка анемия – може да е нужно лечение в болница.", "Много висок хемоглобин сгъстява кръвта."),
        "plt" to R(30.0, 800.0, "Много малко тромбоцити – риск от кървене.", "Много тромбоцити – риск от съсиреци."),
        "wbc" to R(1.0, 50.0, "Много малко левкоцити – слаба защита от инфекции. При температура – веднага в болница.", "Много високи левкоцити – нужен е преглед от лекар."),
        "neu_a" to R(0.5, null, "Много малко неутрофили – слаба защита от инфекции. При температура – веднага в болница.", ""),
        "inr" to R(null, 5.0, "", "Кръвта е твърде разредена – риск от кървене. Не взимай следващата доза, преди да говориш с лекар."),
        "crp" to R(null, 200.0, "", "Много високо възпаление – често значи сериозна инфекция."),
    )

    fun of(r: Reading): Hit? {
        val rule = rules[r.markerId] ?: return null
        val v = Units.base(r) ?: return null
        // Стойност в нормата на самата лаборатория не е опасна – най-вероятно е сгрешена мерна единица.
        if (r.status() == Status.OK) return null
        val high = rule.hi != null && v >= rule.hi
        val low = rule.lo != null && v <= rule.lo
        if (!high && !low) return null
        return Hit(r.markerId, Markers.nameOf(r.markerId), high, Num.show(r.value) + (if (r.unit.isNotEmpty()) " " + r.unit else ""), if (high) rule.high else rule.low)
    }

    fun of(t: LabTest): List<Hit> = t.readings.mapNotNull { of(it) }

    /** Прясно ли е изследването, за да казваме „обади се днес“. */
    fun fresh(date: String): Boolean = runCatching { !LocalDate.parse(date).isBefore(LocalDate.now().minusDays(30)) }.getOrDefault(false)

    /** Опасните сред последните стойности на човека, от последните 30 дни. */
    fun now(pid: String): List<Hit> = Store.latest(pid).values.filter { fresh(it.second.date) }.mapNotNull { of(it.first) }
}
