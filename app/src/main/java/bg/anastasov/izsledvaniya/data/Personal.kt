package bg.anastasov.izsledvaniya.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Eating style: changes which tips make sense (no "червено месо" for a vegan). */
object Diet {
    val all = listOf("" to "Обичаен", "veg" to "Вегетарианец", "vegan" to "Веган", "pesc" to "Пескетарианец", "lowcarb" to "Нисковъглехидратен")
    fun label(k: String) = all.firstOrNull { it.first == k }?.second ?: "Обичаен"

    private val meat = listOf("месо", "черен дроб", "карантии", "колбаси", "пиле")
    private val fish = listOf("риба", "морски")
    private val animal = listOf("млечни", "сирен", "яйца", "масло", "кисело мляко")

    /** Drops tips that do not fit the diet. */
    fun fits(diet: String, tip: String): Boolean {
        val t = tip.lowercase()
        return when (diet) {
            "vegan" -> (meat + fish + animal).none { t.contains(it) } || t.contains("без ") || t.contains("по-малко") || t.contains("замени")
            "veg" -> (meat + fish).none { t.contains(it) } || t.contains("по-малко") || t.contains("замени")
            "pesc" -> meat.none { t.contains(it) } || t.contains("по-малко") || t.contains("замени")
            "lowcarb" -> !t.contains("овес") && !t.contains("бобови")
            else -> true
        }
    }

    /** Tips written for the diet, added on top. */
    fun extra(diet: String, id: String, s: Status): List<String> {
        val low = s == Status.LOW; val high = s == Status.HIGH
        val plant = diet == "vegan" || diet == "veg"
        return when {
            plant && id == "b12" && low -> listOf(if (diet == "vegan") "При веган режим B12 трябва да е от добавка — храната не стига" else "Яйца и млечни, но при вегетарианци почти винаги трябва и добавка")
            plant && (id == "ferr" || id == "fe" || id == "hgb") && low -> listOf("Леща, нахут, тофу, тиквени семки, киноа, спанак", "Винаги с витамин C (чушка, лимон, киви) — без него растителното желязо почти не се усвоява", "Чай и кафе — поне час след храна")
            diet == "vegan" && id == "vitd" && low -> listOf("Търси D3 от лишеи (веган) — повечето D3 е от ланолин")
            diet == "vegan" && id == "ca" && low -> listOf("Тофу с калций, обогатени растителни напитки, сусам/тахан, бадеми")
            plant && id == "zn" && low -> listOf("Тиквени семки, кашу, бобови — накиснати или покълнали се усвояват по-добре")
            plant && id == "hdl" && low -> listOf("Ядки, авокадо, зехтин; омега-3 от водорасли или ленено семе")
            plant && id == "ldl" && high -> listOf("При растителен режим LDL най-често идва от кокосово/палмово масло, пържено и сладко")
            diet == "lowcarb" && (id == "ldl" || id == "chol") && high -> listOf("При нисковъглехидратен режим LDL често се вдига от масло, бекон и сирена — сменѝ част с зехтин, риба, ядки")
            diet == "lowcarb" && id == "u_ket" -> listOf("При нисковъглехидратен режим кетони в урината са очаквани")
            diet == "lowcarb" && id == "ua" && high -> listOf("Много месо при нисковъглехидратен режим вдига пикочната киселина — пий повече вода")
            diet == "pesc" && id == "hdl" && low -> listOf("Мазна риба 2–3 пъти седмично")
            else -> emptyList()
        }
    }

    /** Markers worth watching for this diet — shown in the profile and as a panel. */
    fun watch(diet: String) = when (diet) {
        "vegan" -> listOf("b12", "ferr", "vitd", "zn", "ca", "fol", "hgb", "tsh")
        "veg" -> listOf("b12", "ferr", "vitd", "zn", "hgb")
        "lowcarb" -> listOf("ldl", "chol", "ua", "crea", "tg")
        else -> emptyList()
    }
}

/** What a medicine or supplement does to the results — matched by name, while it was being taken. */
object MedEffects {
    private class Rule(val words: List<String>, val effects: Map<String, String>)
    private val rules = listOf(
        Rule(listOf("витамин d", "d3", "вит. d", "вигантол", "детрикс"), mapOf("vitd" to "Взимаш витамин D — стойността отразява и добавката.", "ca" to "Много витамин D може да вдигне калция.")),
        Rule(listOf("биотин", "b7", "коса и нокти", "hair"), mapOf(
            "tsh" to "Биотинът пречи на теста на щитовидната — спри го 2–3 дни преди изследване.", "ft4" to "Биотинът може да покаже фалшиво висок Т4.",
            "ft3" to "Биотинът може да покаже фалшиво висок Т3.", "ferr" to "Биотинът пречи на някои тестове.", "testo" to "Биотинът пречи на хормоналните тестове.")),
        Rule(listOf("желязо", "ferr", "фероглобин", "тардиферон", "сорбифер"), mapOf("ferr" to "Взимаш желязо — феритинът се вдига бавно, за 2–3 месеца.", "fe" to "Желязото в кръвта зависи от последната таблетка — спри го 24 ч преди изследване.")),
        Rule(listOf("b12", "в12", "кобаламин", "метилкобаламин", "b-комплекс", "b комплекс"), mapOf("b12" to "Взимаш B12 — високата стойност е от добавката, не е проблем.")),
        Rule(listOf("фолиева", "фолат", "b9"), mapOf("fol" to "Взимаш фолиева киселина — високата стойност е от добавката.")),
        Rule(listOf("креатин"), mapOf("crea" to "Креатинът като добавка вдига креатинина без бъбреците да са зле.")),
        Rule(listOf("статин", "аторвастатин", "розувастатин", "симвастатин", "торвакард", "роксера"), mapOf(
            "ldl" to "Взимаш статин — стойността е при лечение.", "chol" to "Взимаш статин.", "ck" to "Статините понякога вдигат CK — кажи на лекаря при мускулни болки.",
            "alt" to "Статините понякога вдигат АЛАТ.")),
        Rule(listOf("метформин", "глюкофаж", "сиофор"), mapOf("b12" to "Метформинът с годините сваля B12.", "glu" to "Взимаш метформин — стойността е при лечение.", "hba1c" to "Взимаш метформин.")),
        Rule(listOf("тироксин", "левотироксин", "l-тироксин", "еутирокс", "euthyrox", "letrox"), mapOf(
            "tsh" to "Взимаш тироксин — нисък ТСХ може да значи, че дозата е висока, висок — че е малка. Изследвай преди сутрешната таблетка.", "ft4" to "Взимаш тироксин — изследвай преди сутрешната таблетка.")),
        Rule(listOf("омепразол", "пантопразол", "езомепразол", "контролок", "нексиум", "лосек"), mapOf("b12" to "Лекарствата за стомашна киселина с времето свалят B12.", "mg" to "Лекарствата за стомашна киселина могат да свалят магнезия.", "fe" to "Лекарствата за стомашна киселина намаляват усвояването на желязо.")),
        Rule(listOf("противозачат", "контрацеп", "хапче"), mapOf("trf" to "Противозачатъчните вдигат трансферина.", "e2" to "Противозачатъчните променят половите хормони.", "prog" to "Противозачатъчните променят половите хормони.", "cort" to "Противозачатъчните вдигат общия кортизол.")),
        Rule(listOf("диуретик", "фуроземид", "хидрохлоротиазид", "индапамид", "тертенсиф"), mapOf("k" to "Диуретиците свалят калия.", "na" to "Диуретиците свалят натрия.", "ua" to "Диуретиците вдигат пикочната киселина.")),
        Rule(listOf("магнезий", "magnesium"), mapOf("mg" to "Взимаш магнезий.")),
        Rule(listOf("цинк", "zinc"), mapOf("zn" to "Взимаш цинк.")),
        Rule(listOf("калций", "calcium"), mapOf("ca" to "Взимаш калций.")),
        Rule(listOf("омега", "рибено масло", "fish oil"), mapOf("tg" to "Омега-3 сваля триглицеридите.")),
        Rule(listOf("кортизон", "преднизолон", "метилпреднизолон", "медрол", "дексаметазон"), mapOf(
            "glu" to "Кортикостероидите вдигат захарта.", "wbc" to "Кортикостероидите вдигат левкоцитите.", "cort" to "Кортикостероидите променят кортизола.", "lym" to "Кортикостероидите свалят лимфоцитите.")),
        Rule(listOf("парацетамол", "алкохол"), mapOf("alt" to "Парацетамолът в големи дози натоварва черния дроб.")),
        Rule(listOf("тестостерон", "анаболи"), mapOf("hgb" to "Тестостеронът вдига хемоглобина.", "hct" to "Тестостеронът вдига хематокрита.", "hdl" to "Анаболите свалят HDL.", "testo" to "Взимаш тестостерон."))
    )

    /** Medicines taken on that date (started before, not stopped yet). */
    fun activeOn(pid: String, date: String) = Store.medsOf(pid).filter { it.start <= date && (it.end == null || it.end >= date) }

    fun explain(pid: String, date: String, markerId: String): List<String> = activeOn(pid, date).flatMap { m ->
        val n = m.name.lowercase()
        val hits = rules.filter { r -> r.words.any { n.contains(it) } }.mapNotNull { it.effects[markerId] }
        // Дозата също има значение – казваме я.
        val dose = if (hits.isNotEmpty() && m.dose.isNotBlank()) listOf("${m.name}: ${m.dose}.") else emptyList()
        val vitD = if ((markerId == "vitd" || markerId == "ca") && hits.isNotEmpty()) dailyIu(m.dose)?.let { iu ->
            when {
                iu >= 4000 -> listOf("Това е около ${iu.toInt()} IU витамин D на ден — над 4000 IU само под лекарски контрол.")
                iu < 1000 && markerId == "vitd" -> listOf("Около ${iu.toInt()} IU на ден — при ниско ниво често не стига; обсъди дозата с лекаря.")
                else -> emptyList()
            }
        } ?: emptyList() else emptyList()
        hits + dose + vitD
    }.distinct()

    /** „2000 IU · 1 капс. × 2 на ден“ → 4000. */
    fun dailyIu(dose: String): Double? {
        val iu = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:IU|МЕ|ME)", RegexOption.IGNORE_CASE).find(dose)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() ?: return null
        val x = Regex("(\\d+)\\s*\\S*\\s*×\\s*(\\d+)\\s*на ден").find(dose)
        val n = x?.let { it.groupValues[1].toInt() * it.groupValues[2].toInt() } ?: 1
        val weekly = Regex("\\((\\d) дни седмично\\)").find(dose)?.groupValues?.get(1)?.toInt()
        return iu * n * (weekly?.let { it / 7.0 } ?: 1.0)
    }

    fun takes(pid: String, date: String, vararg words: String) = activeOn(pid, date).any { m -> words.any { m.name.lowercase().contains(it) } }
}

/** Blood donation: when the next one is allowed, and what it does to the results. */
object Donor {
    /** Minimum gap: 8 weeks for whole blood, 2 weeks for plasma/platelets. */
    fun gapDays(type: String) = if (type == "whole") 56L else 14L
    fun perYear(female: Boolean) = if (female) 4 else 5
    fun minHgb(female: Boolean) = if (female) 125.0 else 135.0

    fun next(pid: String): LocalDate? {
        val last = Store.donationsOf(pid).firstOrNull() ?: return null
        val byGap = LocalDate.parse(last.date).plusDays(gapDays(last.type))
        val female = Store.profile(pid).sex == "f"
        val yearAgo = LocalDate.now().minusYears(1).toString()
        val wholeLastYear = Store.donationsOf(pid).filter { it.type == "whole" && it.date > yearAgo }
        // At the yearly limit: the oldest of them must drop out of the last 12 months first.
        val byYear = if (wholeLastYear.size >= perYear(female)) LocalDate.parse(wholeLastYear.last().date).plusYears(1) else null
        return listOfNotNull(byGap, byYear).max()
    }

    /** How the donation on a test's date may have moved a marker. */
    fun explain(pid: String, date: String, markerId: String): List<String> {
        if (markerId !in listOf("hgb", "hct", "rbc", "ferr", "fe", "tsat", "mcv", "rdw")) return emptyList()
        val d = LocalDate.parse(date)
        val recent = Store.donationsOf(pid).firstOrNull { val dd = LocalDate.parse(it.date); !dd.isAfter(d) && ChronoUnit.DAYS.between(dd, d) <= 120 } ?: return emptyList()
        val days = ChronoUnit.DAYS.between(LocalDate.parse(recent.date), d)
        return listOf(
            if (markerId == "ferr" || markerId == "fe" || markerId == "tsat") "Дарил си кръв $days дни преди изследването — запасите от желязо се възстановяват 2–4 месеца."
            else "Дарил си кръв $days дни преди изследването — хемоглобинът се възстановява за около 4–8 седмици."
        )
    }
}

/** Steps, calories and sleep from the last 30 days. */
object Activity {
    fun avg(pid: String, kind: String, days: Long = 30): Double? {
        val from = LocalDate.now().minusDays(days).toString()
        val v = Store.vitalsOf(pid, kind).filter { it.time >= from && it.a > 0 }
        return if (v.size < 5) null else v.map { it.a }.average()
    }
}

/** Everything that may explain a value, and personal tips — diet, medicines, donations, activity. */
object Personal {
    fun why(pid: String, t: LabTest, markerId: String): List<String> =
        Conditions.explain(t, markerId) + MedEffects.explain(pid, t.date, markerId) + Donor.explain(pid, t.date, markerId) + habitWhy(pid, t, markerId)

    /** Навиците (от „Навици“) – когато показателят е извън нормата в посоката, в която те влияят. */
    fun habitWhy(pid: String, t: LabTest, markerId: String): List<String> {
        val h = HabitsStore.of(pid) ?: return emptyList()
        val r = t.readings.firstOrNull { it.markerId == markerId } ?: return emptyList()
        val s = r.status()
        val hi = s == Status.HIGH; val lo = s == Status.LOW
        return buildList {
            if (h.alcohol >= 14) {
                if (hi && markerId in listOf("ggt", "alt", "ast", "tg", "mcv", "ua")) add("Пиеш около ${h.alcohol} питиета седмично – алкохолът вдига ${Markers.nameOf(markerId)}.")
            } else if (h.alcohol >= 7 && hi && markerId in listOf("ggt", "tg")) add("И умереният алкохол (${h.alcohol} питиета седмично) вдига ${Markers.nameOf(markerId)}.")
            if (h.smoke == "yes") {
                if (lo && markerId == "hdl") add("Пушенето сваля HDL (добрия холестерол).")
                if (hi && markerId in listOf("hgb", "hct", "rbc", "wbc", "crp", "fib")) add("Пушенето вдига ${Markers.nameOf(markerId)}.")
            }
            if (h.sleep in 0.0..6.4 && hi && markerId in listOf("glu", "hba1c", "ins", "cort", "crp")) add("Спиш около ${fmtNum(h.sleep)} часа – недоспиването вдига ${Markers.nameOf(markerId)}.")
            if (h.active == false) {
                if (lo && markerId == "hdl") add("Малко движение сваля HDL – 30 минути бързо ходене на ден го вдигат.")
                if (hi && markerId in listOf("tg", "glu", "hba1c", "ins", "ldl")) add("Малкото движение вдига ${Markers.nameOf(markerId)}.")
            }
            if (h.veg == false && hi && markerId in listOf("ldl", "chol")) add("Без зеленчуци и фибри всеки ден холестеролът се сваля по-трудно.")
            if (h.stress >= 4 && hi && markerId in listOf("cort", "glu", "prl")) add("Силният стрес вдига ${Markers.nameOf(markerId)}.")
        }
    }

    private fun fmtNum(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)

    fun tips(pid: String, markerId: String, r: Reading, t: LabTest): List<String> {
        val p = Store.profile(pid)
        val s = r.status()
        val out = ArrayList<String>()
        out += Diet.extra(p.diet, markerId, s)
        out += Advice.tips(markerId, s).filter { Diet.fits(p.diet, it) }
        // Supplements already taken
        if (markerId == "vitd" && s == Status.LOW && MedEffects.takes(pid, t.date, "d3", "витамин d")) out.add(0, "Взимаш D3, а е още ниско — питай за дозата и го пий с храна, която има мазнини")
        if (markerId == "vitd" && s == Status.HIGH && MedEffects.takes(pid, t.date, "d3", "витамин d")) out.add(0, "Най-вероятно е от добавката — намали или спри D3 и провери отново след 2–3 месеца")
        if ((markerId == "ferr" || markerId == "hgb") && s == Status.LOW && MedEffects.takes(pid, t.date, "желязо", "ferr")) out.add(0, "Взимаш желязо, а е още ниско — пий го през ден, на гладно, с витамин C; ако не помага, лекарят търси причината")
        if (markerId == "b12" && s == Status.LOW && MedEffects.takes(pid, t.date, "b12", "в12")) out.add(0, "Взимаш B12, а е още нисък — възможно е да не се усвоява и да трябва под езика или инжекции")
        // Blood donation
        if ((markerId == "ferr" || markerId == "hgb") && s == Status.LOW && Store.donationsOf(pid).any { it.date > LocalDate.now().minusMonths(6).toString() })
            out.add(0, "Даряваш кръв — направи пауза, докато феритинът се възстанови, и кажи в кръвния център")
        if (markerId == "ferr" && s == Status.HIGH) out += "Ако е потвърдено натрупване на желязо, кръводаряването (или кръвопускане при лекар) е начинът да се свали"
        // Activity
        val steps = Activity.avg(pid, "steps")
        if (steps != null && steps < 6000 && s != Status.OK && markerId in listOf("hdl", "ldl", "chol", "tg", "glu", "hba1c", "ins", "alt", "ggt", "ua"))
            out.add(0, "Средно правиш ${Math.round(steps / 100) * 100} крачки на ден — с 2–3 хиляди повече ще видиш разлика при този показател")
        val sleep = Activity.avg(pid, "sleep")
        if (sleep != null && sleep < 6.5 && s != Status.OK && markerId in listOf("glu", "hba1c", "ins", "cort", "tg", "prl", "wbc", "crp"))
            out.add(0, "Спиш средно ${Math.round(sleep * 10) / 10.0} часа — недоспиването влияе и на този показател")
        return out.distinct()
    }
}
