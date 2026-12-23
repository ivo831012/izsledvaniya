package bg.anastasov.izsledvaniya.data

/**
 * Мерните единици на показателите: една лаборатория дава витамин D в ng/mL, друга в nmol/L.
 * Тук стойността и нормата се превръщат, за да може графиката, посоката и оценките да сравняват едно и също.
 */
object Units {
    /** Един и същ запис на единицата, както и да е изписана (кирилица, µ/u, ng/mL = µg/L…). */
    fun canon(u: String): String {
        var s = Text.norm(u).replace(" ", "").replace('μ', 'µ')
            .replace('л', 'l').replace('г', 'g').replace('п', 'p').replace('д', 'd')
        s = s.replace("mkmol", "µmol").replace("umol", "µmol").replace("mcmol", "µmol").replace("hmol", "nmol")
            .replace("mkg", "µg").replace("mcg", "µg").replace(Regex("^ug/"), "µg/").replace(Regex("^hg/"), "ng/")
        s = Regex("^[x×*]?10[\\^*]?9/l$").replace(s, "g/l")
        s = Regex("^[x×*]?10[\\^*]?12/l$").replace(s, "t/l")
        return when (s) {
            "ng/ml" -> "µg/l"
            "pg/ml" -> "ng/l"
            "µiu/ml", "uiu/ml", "µu/ml", "uu/ml", "mu/l", "mui/l", "miu/l" -> "miu/l"
            "iu/l" -> "u/l"
            "meq/l" -> "mmol/l"
            else -> s
        }
    }

    private val chol = mapOf("mg/dl" to 1 / 38.67)

    /** По колко се умножава, за да стане в единицата на показателя в приложението. */
    private val factors: Map<String, Map<String, Double>> = mapOf(
        "vitd" to mapOf("nmol/l" to 1 / 2.496),
        "b12" to mapOf("ng/l" to 1 / 1.355),
        "fol" to mapOf("µg/l" to 2.266),
        "glu" to mapOf("mg/dl" to 1 / 18.016),
        "chol" to chol, "ldl" to chol, "hdl" to chol, "nonhdl" to chol,
        "tg" to mapOf("mg/dl" to 1 / 88.57),
        "crea" to mapOf("mg/dl" to 88.4, "mmol/l" to 1000.0),
        "ua" to mapOf("mg/dl" to 59.48, "mmol/l" to 1000.0),
        "fe" to mapOf("µg/dl" to 1 / 5.585),
        "hgb" to mapOf("g/dl" to 10.0), "mchc" to mapOf("g/dl" to 10.0),
        "alb" to mapOf("g/dl" to 10.0), "tp" to mapOf("g/dl" to 10.0),
        "hct" to mapOf("%" to 0.01), "pct" to mapOf("%" to 0.01),
        "crp" to mapOf("mg/dl" to 10.0),
        "ca" to mapOf("mg/dl" to 1 / 4.008), "mg" to mapOf("mg/dl" to 1 / 2.431), "p" to mapOf("mg/dl" to 1 / 3.097),
        "bil" to mapOf("mg/dl" to 17.1), "bild" to mapOf("mg/dl" to 17.1),
        "ft4" to mapOf("ng/dl" to 12.87, "ng/l" to 1.287), "ft3" to mapOf("ng/l" to 1.536),
        "testo" to mapOf("µg/l" to 3.467, "ng/dl" to 1 / 28.84),
        "e2" to mapOf("ng/l" to 3.671), "prog" to mapOf("µg/l" to 3.18),
        "cort" to mapOf("µg/dl" to 27.59, "µg/l" to 2.759),
        "fib" to mapOf("mg/dl" to 0.01), "trf" to mapOf("mg/dl" to 0.01),
    )

    private fun factor(id: String, u: String): Double? {
        val base = Markers.byId[id]?.unit ?: return null
        return if (u == canon(base)) 1.0 else factors[id]?.get(u)
    }

    /** [v] от [from] в [to]; null, ако не знаем как да го превърнем. */
    fun convert(id: String, v: Double, from: String, to: String): Double? {
        if (from.isBlank() || to.isBlank()) return v
        val f = canon(from); val t = canon(to)
        if (f == t) return v
        if (id == "hba1c") return when {
            f == "mmol/mol" && t == "%" -> v / 10.929 + 2.15
            f == "%" && t == "mmol/mol" -> (v - 2.15) * 10.929
            else -> null
        }
        return v * (factor(id, f) ?: return null) / (factor(id, t) ?: return null)
    }

    /** Стойността заедно с нормата в друга единица (без промяна, ако не може). */
    fun to(r: Reading, unit: String): Reading {
        if (r.text != null || unit.isBlank() || r.unit == unit) return r
        val v = convert(r.markerId, r.value, r.unit, unit) ?: return r
        if (r.unit.isBlank() || v == r.value) return r
        return r.copy(value = v, unit = unit, lo = r.lo?.let { convert(r.markerId, it, r.unit, unit) }, hi = r.hi?.let { convert(r.markerId, it, r.unit, unit) })
    }

    /** В единицата, която приложението ползва за показателя; null, ако не може да се превърне. */
    fun base(r: Reading): Double? {
        if (r.text != null) return null
        val unit = Markers.byId[r.markerId]?.unit ?: return r.value
        return convert(r.markerId, r.value, r.unit, unit)
    }

    /** Всички в единицата на най-новото измерване – за графиките и сравненията. */
    fun same(list: List<Pair<Reading, LabTest>>): List<Pair<Reading, LabTest>> {
        val u = list.lastOrNull { it.first.text == null && it.first.unit.isNotBlank() }?.first?.unit ?: return list
        return list.map { (r, t) -> to(r, u) to t }
    }
}
