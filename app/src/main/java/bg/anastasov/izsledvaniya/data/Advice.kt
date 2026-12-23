package bg.anastasov.izsledvaniya.data

/** Plain, general tips per marker. Not a diagnosis — the doctor decides. */
object Advice {
    private val high = mapOf(
        "chol" to listOf("По-малко колбаси, пържено и сладкиши", "Повече овес, бобови, ядки и зеленчуци", "30 минути бързо ходене поне 5 дни в седмицата"),
        "ldl" to listOf("Замени маслото и тлъстото месо с риба, зехтин и ядки", "Овесени ядки и бобови — фибрите свалят LDL", "Ако остава висок, обсъди с лекар лечение"),
        "tg" to listOf("Най-силно влияят захарта, белият хляб и алкохолът", "Повече риба 2 пъти седмично", "Изследвай се на гладно — храната ги вдига"),
        "vldl" to listOf("Свързан е с триглицеридите — помагат същите мерки", "По-малко захар и алкохол"),
        "glu" to listOf("Изследвай се на гладно (8–12 часа без храна)", "По-малко бяло брашно и подсладени напитки", "Ходене след хранене сваля захарта"),
        "hba1c" to listOf("Показва захарта за 3 месеца — следи я на всеки 3–6 месеца", "Обсъди с лекар — над 6.5% е диабет"),
        "alt" to listOf("Без алкохол поне 2–3 седмици и провери отново", "Свали килограми, ако имаш излишни", "Някои лекарства и добавки го вдигат — кажи на лекаря"),
        "ast" to listOf("Тежка тренировка преди изследването го вдига", "Алкохолът също — провери отново след почивка"),
        "ggt" to listOf("Много чувствителен е към алкохол", "Провери отново след месец без алкохол"),
        "ua" to listOf("По-малко червено месо, карантии и бира", "Пий повече вода"),
        "crea" to listOf("Тренировка и много месо преди изследването го вдигат", "Пий достатъчно вода", "Ако остава висок — към лекар за бъбреците"),
        "crp" to listOf("Често е от скорошна настинка или възпаление", "Провери отново след 2–3 седмици"),
        "esr" to listOf("Вдига се при възпаление и настинка", "Провери отново, когато си добре"),
        "wbc" to listOf("Най-често е от инфекция — провери отново, когато оздравееш"),
        "tsh" to listOf("Повтори след 6–8 седмици", "Обсъди с ендокринолог"),
        "hgb" to listOf("Пий достатъчно вода — обезводняването го вдига"),
        "bil" to listOf("Леко повишен често е безобиден (синдром на Жилбер)", "Гладуването го вдига — не изследвай след дълъг глад"),
        "bp" to emptyList()
    )
    private val low = mapOf(
        "vitd" to listOf("15–20 минути слънце на ден, когато може", "Риба, яйца и млечни", "Зимата почти винаги трябва добавка — питай за дозата", "Провери отново след 3 месеца"),
        "b12" to listOf("Месо, риба, яйца и млечни", "Вегетарианците почти винаги имат нужда от добавка", "Провери отново след 3 месеца"),
        "fol" to listOf("Зелени листни зеленчуци, бобови, черен дроб"),
        "ferr" to listOf("Червено месо, черен дроб, бобови и спанак", "Витамин C (лимон, чушки) помага желязото да се усвои", "Чай и кафе с храната го спират"),
        "fe" to listOf("Червено месо, бобови, тиквени семки", "Витамин C с храната помага", "Желязото се мени през деня — гледай и феритина"),
        "hgb" to listOf("Провери феритина и B12 — най-честите причини", "Червено месо, бобови и зелени листни"),
        "hdl" to listOf("Движение — най-сигурният начин да се вдигне", "Зехтин, ядки, риба", "Без пушене"),
        "tsh" to listOf("Повтори след 6–8 седмици", "Обсъди с ендокринолог"),
        "ca" to listOf("Млечни, сирена, сусам, бадеми", "Витамин D помага калцият да се усвои"),
        "mg" to listOf("Ядки, тиквени семки, бобови, черен шоколад"),
        "k" to listOf("Банани, картофи, бобови"),
        "plt" to listOf("Провери отново — понякога е от вирус"),
        "wbc" to listOf("Често е след вирус — провери отново след 2–3 седмици")
    )

    fun tips(markerId: String, s: Status): List<String> = when (s) {
        Status.HIGH -> high[markerId].orEmpty()
        Status.LOW -> low[markerId].orEmpty()
        else -> emptyList()
    }

    /** How often to check a marker again, in months, depending on how it looks now. */
    fun recheckMonths(markerId: String, s: Status): Int = when {
        s == Status.OK -> 12
        markerId in listOf("vitd", "b12", "ferr", "fe", "hba1c", "tsh") -> 3
        markerId in listOf("chol", "ldl", "tg", "hdl", "glu", "alt", "ast", "ggt") -> 6
        else -> 3
    }
}

/** How a marker moved between the last two tests. */
enum class Trend { BETTER, WORSE, SAME, NEW }

class Change(val markerId: String, val now: Reading, val nowTest: LabTest, val before: Reading?, val trend: Trend, val streak: Int)

/** Кое е скорошно: предупрежденията гледат само него, старите изследвания остават за историята и графиките. */
object Recent {
    const val YEARS = 2L
    private const val NEWS_DAYS = 60L
    private fun after(date: String, from: java.time.LocalDate) = runCatching { !java.time.LocalDate.parse(date).isBefore(from) }.getOrDefault(false)

    /** До 2 години – влиза в „за внимание“, посоките, оценките на риска и въпросите към лекаря. */
    fun ok(date: String) = after(date, java.time.LocalDate.now().minusYears(YEARS))

    /** Новина ли е – само тогава излиза известие. Добавянето на стар лист не е. */
    fun news(date: String) = after(date, java.time.LocalDate.now().minusDays(NEWS_DAYS))

    /** Най-новите стойности на човека, без старите. */
    fun latest(pid: String) = Store.latest(pid).filterValues { ok(it.second.date) }
}

/** What a new test changed, worst first: new values out of range, worse than before, out of range several times in a row. */
object Alerts {
    fun forTest(t: LabTest): List<Pair<String, String>> {
        val out = ArrayList<Triple<Int, String, String>>()
        for (r in t.readings) {
            val bad = r.status() == Status.LOW || r.status() == Status.HIGH
            val hist = Store.history(t.profileId, r.markerId).filter { it.second.date <= t.date && it.second.id != t.id }
            val prev = hist.lastOrNull()?.first?.let { Units.to(it, r.unit) }
            val name = Markers.nameOf(r.markerId)
            val v = (r.text ?: fmt(r.value)) + if (r.unit.isNotEmpty()) " " + r.unit else ""
            val streak = 1 + hist.reversed().takeWhile { it.first.status() == Status.LOW || it.first.status() == Status.HIGH }.size
            val crit = if (Critical.fresh(t.date)) Critical.of(r) else null
            when {
                crit != null -> out += Triple(-1, r.markerId, "$name – опасно ${if (crit.high) "висока" else "ниска"} стойност: $v")
                bad && prev != null && prev.status() == Status.OK -> out += Triple(0, r.markerId, "$name излезе от нормата: $v")
                bad && streak >= 3 -> out += Triple(1, r.markerId, "$name е извън нормата $streak пъти подред: $v")
                bad && prev != null && r.text == null && prev.text == null && Insights.distance(r) > Insights.distance(prev) * 1.1 + 0.02 ->
                    out += Triple(1, r.markerId, "$name се влоши: ${fmt(prev.value)} → $v")
                bad && prev == null -> out += Triple(2, r.markerId, "$name е извън нормата: $v")
            }
        }
        return out.sortedBy { it.first }.map { it.second to it.third }
    }

    private fun fmt(v: Double): String = Num.show(v)
}

object Insights {
    /** Distance outside the norm, scaled to the norm's width (0 when inside). */
    fun distance(r: Reading): Double {
        val lo = r.lo; val hi = r.hi
        val w = when { lo != null && hi != null -> (hi - lo).coerceAtLeast(1e-6); hi != null -> hi.coerceAtLeast(1e-6); lo != null -> lo.coerceAtLeast(1e-6); else -> 1.0 }
        return when {
            lo != null && r.value < lo -> (lo - r.value) / w
            hi != null && r.value > hi -> (r.value - hi) / w
            else -> 0.0
        }
    }

    fun changes(profileId: String): List<Change> {
        // Ако има скорошни, обобщението е за тях; само стари – показва тях, вместо да е празно.
        val latest = Recent.latest(profileId).ifEmpty { Store.latest(profileId) }
        return latest.map { (id, pair) ->
            val (now, t) = pair
            val hist = Store.history(profileId, id)
            val before = hist.dropLast(1).lastOrNull()?.first
            val bad = { r: Reading -> r.status() == Status.LOW || r.status() == Status.HIGH }
            val streak = hist.reversed().takeWhile { bad(it.first) }.size
            val trend = when {
                before == null -> Trend.NEW
                now.text != null || before.text != null -> if (bad(now) == bad(before)) Trend.SAME else if (bad(now)) Trend.WORSE else Trend.BETTER
                else -> {
                    val d0 = distance(before); val d1 = distance(now)
                    when {
                        d1 < d0 - 1e-9 -> Trend.BETTER
                        d1 > d0 + 1e-9 -> Trend.WORSE
                        else -> Trend.SAME
                    }
                }
            }
            Change(id, now, t, before, trend, streak)
        }
    }
}
