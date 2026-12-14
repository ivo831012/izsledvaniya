package bg.anastasov.izsledvaniya.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Formulas built from the values the person already has. All inputs in the units labs in Bulgaria use. */
object Calc {
    /** HOMA-IR: insulin resistance from fasting glucose (mmol/L) and insulin (mU/L). */
    fun homa(glu: Double, ins: Double) = glu * ins / 22.5
    fun homaWord(v: Double) = when { v < 1.0 -> "отлична чувствителност към инсулина"; v < 2.0 -> "в норма"; v < 2.9 -> "ранна инсулинова резистентност"; else -> "инсулинова резистентност" }

    /** Triglycerides / HDL, both in mmol/L. Above ~1.3 points to insulin resistance and small dense LDL. */
    fun tgHdl(tg: Double, hdl: Double) = tg / hdl
    fun tgHdlWord(v: Double) = when { v < 0.9 -> "добре"; v < 1.3 -> "гранично"; else -> "високо — подсказва инсулинова резистентност" }

    /** Total cholesterol / HDL (Castelli index). */
    fun castelli(chol: Double, hdl: Double) = chol / hdl
    fun castelliWord(v: Double, female: Boolean) = when { v < (if (female) 3.5 else 4.0) -> "добре"; v < (if (female) 4.5 else 5.0) -> "умерено"; else -> "повишен риск за съдовете" }

    fun nonHdl(chol: Double, hdl: Double) = chol - hdl
    fun nonHdlWord(v: Double) = when { v < 3.4 -> "добре за повечето хора"; v < 4.2 -> "леко повишен"; else -> "висок" }

    /** Friedewald LDL in mmol/L; not valid when triglycerides are 4.5 or more. */
    fun ldlFriedewald(chol: Double, hdl: Double, tg: Double): Double? = if (tg >= 4.5) null else chol - hdl - tg / 2.2

    /** eGFR, CKD-EPI 2021 (without race), creatinine in µmol/L. */
    fun egfr(creaUmol: Double, age: Int, female: Boolean): Double {
        val scr = creaUmol / 88.4
        val k = if (female) 0.7 else 0.9
        val a = if (female) -0.241 else -0.302
        var v = 142 * min(scr / k, 1.0).pow(a) * max(scr / k, 1.0).pow(-1.200) * 0.9938.pow(age.toDouble())
        if (female) v *= 1.012
        return v
    }
    fun egfrWord(v: Double) = when { v >= 90 -> "нормална функция"; v >= 60 -> "леко намалена (често с възрастта)"; v >= 45 -> "умерено намалена"; v >= 30 -> "значително намалена"; else -> "силно намалена" }

    fun bmi(kg: Double, cm: Double) = kg / ((cm / 100) * (cm / 100))

    /** Unit conversions between what Bulgarian labs print and what foreign sites/articles use. */
    class Conv(val name: String, val from: String, val to: String, val k: Double)
    val conversions = listOf(
        Conv("Холестерол (общ, LDL, HDL)", "mmol/L", "mg/dL", 38.67),
        Conv("Триглицериди", "mmol/L", "mg/dL", 88.57),
        Conv("Глюкоза", "mmol/L", "mg/dL", 18.016),
        Conv("Креатинин", "µmol/L", "mg/dL", 1 / 88.4),
        Conv("Пикочна киселина", "µmol/L", "mg/dL", 1 / 59.48),
        Conv("Урея", "mmol/L", "mg/dL (BUN)", 2.801),
        Conv("Витамин D", "ng/mL", "nmol/L", 2.496),
        Conv("Витамин B12", "pmol/L", "pg/mL", 1.355),
        Conv("Хемоглобин", "g/L", "g/dL", 0.1),
        Conv("Билирубин", "µmol/L", "mg/dL", 1 / 17.1),
        Conv("Калций", "mmol/L", "mg/dL", 4.008),
        Conv("Желязо", "µmol/L", "µg/dL", 5.585),
        Conv("Тестостерон", "nmol/L", "ng/dL", 28.84),
        Conv("HbA1c", "%", "mmol/mol", 0.0) // special: (x − 2.15) × 10.929
    )
    fun convert(c: Conv, v: Double, forward: Boolean): Double =
        if (c.k == 0.0) { if (forward) (v - 2.15) * 10.929 else v / 10.929 + 2.15 } else if (forward) v * c.k else v / c.k
}

/** Ready lists of tests for a reason, to show at the lab counter. */
class PanelItem(val label: String, val ids: List<String>)
class Panel(val id: String, val title: String, val why: String, val items: List<PanelItem>)

object Panels {
    private fun m(id: String) = PanelItem(Markers.nameOf(id), listOf(id))
    private val urine = PanelItem("Урина — общо изследване и седимент", listOf("u_pro", "u_glu", "u_leu", "u_nit", "u_sg"))
    private val cbc = PanelItem("Пълна кръвна картина (ПКК)", listOf("hgb", "wbc", "plt"))

    val all = listOf(
        Panel("year", "Годишен преглед", "Основното, веднъж в годината", listOf(
            cbc, m("glu"), m("chol"), m("ldl"), m("hdl"), m("tg"), m("crea"), m("alt"), m("ast"), m("tsh"), urine
        )),
        Panel("tired", "Умора", "Най-честите причини за умора", listOf(
            cbc, m("ferr"), m("b12"), m("fol"), m("vitd"), m("tsh"), m("ft4"), m("glu"), m("crp"), m("mg")
        )),
        Panel("thyroid", "Щитовидна жлеза", "При наддаване, умора, сърцебиене, косопад", listOf(
            m("tsh"), m("ft4"), m("ft3"), m("tpo"), m("atg")
        )),
        Panel("iron", "Желязо", "При умора, косопад, обилна менструация", listOf(
            cbc, m("fe"), m("ferr"), m("tibc"), m("tsat"), m("trf")
        )),
        Panel("heart", "Сърце и съдове", "Холестерол, захар и възпаление", listOf(
            m("chol"), m("ldl"), m("hdl"), m("tg"), m("glu"), m("hba1c"), m("ua"), m("hcy"), m("crp")
        )),
        Panel("sugar", "Захар и инсулин", "При наднормено тегло, глад за сладко, фамилен диабет", listOf(
            m("glu"), m("ins"), m("hba1c"), m("tg"), m("hdl")
        )),
        Panel("liver", "Черен дроб", "При алкохол, лекарства, наднормено тегло", listOf(
            m("alt"), m("ast"), m("ggt"), m("alp"), m("bil"), m("alb")
        )),
        Panel("kidney", "Бъбреци", "При високо кръвно, диабет, болкоуспокояващи", listOf(
            m("crea"), m("egfr"), m("urea"), m("ua"), m("k"), m("na"), urine
        )),
        Panel("pregnancy", "Преди бременност", "Добре е да се направят преди опит за бременност", listOf(
            cbc, m("ferr"), m("glu"), m("tsh"), m("tpo"), m("vitd"), m("fol"), m("b12"),
            PanelItem("Кръвна група и Rh", emptyList()),
            PanelItem("Рубеола IgG, токсоплазма, хепатит B и C, HIV, сифилис", emptyList())
        )),
        Panel("plant", "Растителен режим", "За вегетарианци и вегани — веднъж в годината", listOf(
            cbc, m("b12"), m("ferr"), m("vitd"), m("zn"), m("fol"), m("ca"), m("tsh")
        )),
        Panel("donor", "Кръводарител", "При редовно кръводаряване", listOf(
            cbc, m("ferr"), m("fe"), m("tsat")
        )),
        Panel("sport", "Спорт", "При тежки тренировки", listOf(
            cbc, m("ferr"), m("vitd"), m("mg"), m("ck"), m("crea"), m("testo"), m("cort")
        ))
    )
}
