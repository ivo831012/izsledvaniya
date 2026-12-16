package bg.anastasov.izsledvaniya.data

/**
 * Норми според възраст и пол – само когато лабораторията не е дала своя норма.
 * Приблизителни граници от общоприети референтни стойности; нормата на лабораторията винаги е с предимство.
 */
object Norms {
    /** [sex]: "m", "f" или null (за всички); възрастта е в години, [from] включително, [to] изключително. */
    private class N(val id: String, val sex: String?, val from: Int, val to: Int, val lo: Double?, val hi: Double?)

    private const val ADULT = 18
    private const val OLD = 200

    private val list = listOf(
        // Кръвна картина
        N("hgb", "m", ADULT, OLD, 135.0, 175.0), N("hgb", "f", ADULT, OLD, 120.0, 155.0),
        N("hgb", null, 1, 6, 110.0, 140.0), N("hgb", null, 6, 12, 115.0, 155.0),
        N("hgb", "m", 12, ADULT, 130.0, 160.0), N("hgb", "f", 12, ADULT, 120.0, 155.0),
        N("hct", "m", ADULT, OLD, 0.40, 0.52), N("hct", "f", ADULT, OLD, 0.36, 0.47),
        N("rbc", "m", ADULT, OLD, 4.5, 5.9), N("rbc", "f", ADULT, OLD, 4.0, 5.2),
        N("wbc", null, ADULT, OLD, 4.0, 10.0), N("wbc", null, 1, 6, 5.5, 15.5), N("wbc", null, 6, ADULT, 4.5, 13.5),
        N("plt", null, 1, OLD, 150.0, 400.0),
        N("esr", "m", ADULT, 50, null, 15.0), N("esr", "m", 50, OLD, null, 20.0),
        N("esr", "f", ADULT, 50, null, 20.0), N("esr", "f", 50, OLD, null, 30.0),
        // Желязо
        N("ferr", "m", ADULT, OLD, 30.0, 400.0), N("ferr", "f", ADULT, 50, 15.0, 150.0), N("ferr", "f", 50, OLD, 15.0, 300.0),
        N("fe", "m", ADULT, OLD, 11.0, 30.0), N("fe", "f", ADULT, OLD, 9.0, 30.0),
        // Бъбреци
        N("crea", "m", ADULT, OLD, 62.0, 106.0), N("crea", "f", ADULT, OLD, 44.0, 80.0),
        N("crea", null, 1, 12, 20.0, 60.0), N("crea", null, 12, ADULT, 40.0, 90.0),
        N("ua", "m", ADULT, OLD, 200.0, 420.0), N("ua", "f", ADULT, OLD, 140.0, 360.0),
        // Черен дроб и мускули
        N("alt", "m", ADULT, OLD, null, 41.0), N("alt", "f", ADULT, OLD, null, 33.0),
        N("ast", "m", ADULT, OLD, null, 40.0), N("ast", "f", ADULT, OLD, null, 32.0),
        N("ggt", "m", ADULT, OLD, null, 71.0), N("ggt", "f", ADULT, OLD, null, 42.0),
        N("alp", null, ADULT, OLD, 40.0, 130.0), N("alp", null, 1, ADULT, 100.0, 500.0),
        N("ck", "m", ADULT, OLD, 39.0, 308.0), N("ck", "f", ADULT, OLD, 26.0, 192.0),
        // Липиди и захар
        N("chol", null, ADULT, OLD, null, 5.2), N("ldl", null, ADULT, OLD, null, 3.0), N("tg", null, ADULT, OLD, null, 1.7),
        N("hdl", "m", ADULT, OLD, 1.0, null), N("hdl", "f", ADULT, OLD, 1.2, null),
        N("glu", null, 1, OLD, 3.9, 6.1), N("hba1c", null, ADULT, OLD, null, 5.7),
        // Електролити
        N("k", null, 1, OLD, 3.5, 5.1), N("na", null, 1, OLD, 136.0, 145.0),
        N("ca", null, ADULT, OLD, 2.15, 2.55), N("mg", null, ADULT, OLD, 0.66, 1.07),
        // Хормони и витамини
        N("tsh", null, ADULT, 70, 0.4, 4.0), N("tsh", null, 70, OLD, 0.4, 5.5), N("tsh", null, 1, ADULT, 0.6, 5.0),
        N("psa", "m", 40, 50, null, 2.5), N("psa", "m", 50, 60, null, 3.5), N("psa", "m", 60, 70, null, 4.5), N("psa", "m", 70, OLD, null, 6.5),
        N("testo", "m", ADULT, 50, 8.6, 29.0), N("testo", "m", 50, OLD, 6.7, 25.7), N("testo", "f", ADULT, OLD, 0.3, 1.7),
        N("prl", "m", ADULT, OLD, 86.0, 324.0), N("prl", "f", ADULT, OLD, 102.0, 496.0),
        N("vitd", null, 1, OLD, 30.0, 100.0), N("b12", null, ADULT, OLD, 150.0, 650.0),
    )

    private fun normUnit(u: String) = u.lowercase().replace("μ", "µ").replace("мкг", "µg").replace("ммол", "mmol").replace("мкмол", "µmol")
        .replace("л", "l").replace(" ", "")

    /** Възрастта на човека в годината на изследването. */
    fun age(p: Profile, date: String): Int? {
        val by = p.birthYear.take(4).toIntOrNull() ?: return null
        val y = date.take(4).toIntOrNull() ?: return null
        return (y - by).takeIf { it in 0..120 }
    }

    /** Нормата за този човек, ако има такава в таблицата. */
    fun of(id: String, sex: String, age: Int?): Pair<Double?, Double?>? {
        val a = age ?: return null
        val s = sex.takeIf { it == "m" || it == "f" }
        val n = list.firstOrNull { it.id == id && a >= it.from && a < it.to && (it.sex == null || it.sex == s) } ?: return null
        return n.lo to n.hi
    }

    /** Попълва нормите там, където лабораторията не е дала (само ако мерната единица съвпада). */
    fun fill(p: Profile, date: String, rs: List<Reading>): List<Reading> {
        val a = age(p, date)
        return rs.map { r ->
            if (r.lo != null || r.hi != null || r.text != null) return@map r
            val unit = Markers.byId[r.markerId]?.unit ?: return@map r
            if (r.unit.isNotBlank() && normUnit(r.unit) != normUnit(unit)) return@map r
            val (lo, hi) = of(r.markerId, p.sex, a) ?: return@map r
            r.copy(lo = lo, hi = hi)
        }
    }
}
