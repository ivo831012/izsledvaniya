package bg.anastasov.izsledvaniya.data

import kotlin.math.exp
import kotlin.math.ln

/**
 * Растеж при деца: ръст и тегло спрямо връстниците (перцентили).
 * Приблизителни криви – СЗО до 5 г. и сходни данни до 19 г.; медиана и разсейване по години.
 * Ръстът се приема за нормално разпределен, теглото – за логнормално.
 */
object Growth {
    private val ages = doubleArrayOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0, 13.0, 14.0, 15.0, 16.0, 17.0, 18.0, 19.0)

    // Ръст: медиана и стандартно отклонение, см.
    private val hM = doubleArrayOf(49.9, 67.6, 75.7, 82.3, 87.1, 96.1, 103.3, 110.0, 116.0, 121.7, 127.3, 132.6, 137.8, 143.1, 149.1, 156.0, 163.2, 169.0, 172.9, 175.2, 176.1, 176.5)
    private val hMs = doubleArrayOf(1.9, 2.2, 2.6, 3.0, 3.2, 3.7, 4.2, 4.6, 4.9, 5.2, 5.5, 5.8, 6.1, 6.6, 7.3, 7.9, 7.9, 7.5, 7.2, 7.0, 7.0, 7.0)
    private val hF = doubleArrayOf(49.1, 65.7, 74.0, 80.7, 85.7, 95.1, 102.7, 109.4, 115.1, 120.8, 126.6, 132.5, 138.6, 144.9, 151.2, 156.4, 159.8, 161.7, 162.5, 162.9, 163.1, 163.2)
    private val hFs = doubleArrayOf(1.9, 2.3, 2.6, 3.0, 3.2, 3.8, 4.3, 4.7, 5.0, 5.3, 5.6, 6.0, 6.4, 6.8, 7.0, 6.8, 6.6, 6.4, 6.4, 6.4, 6.4, 6.4)

    // Тегло: медиана, кг; разсейването е в логаритъм (CV).
    private val wM = doubleArrayOf(3.3, 7.9, 9.6, 10.9, 12.2, 14.3, 16.3, 18.3, 20.5, 22.9, 25.4, 28.1, 31.2, 35.0, 39.8, 45.3, 51.0, 56.3, 60.8, 64.4, 67.0, 68.5)
    private val wF = doubleArrayOf(3.2, 7.3, 8.9, 10.2, 11.5, 13.9, 16.1, 18.2, 20.2, 22.4, 25.0, 28.2, 31.9, 36.0, 40.5, 44.7, 48.2, 51.0, 53.0, 54.5, 56.0, 56.7)
    private val wCv = doubleArrayOf(0.13, 0.12, 0.12, 0.12, 0.12, 0.12, 0.13, 0.13, 0.14, 0.15, 0.16, 0.17, 0.18, 0.19, 0.19, 0.18, 0.17, 0.16, 0.16, 0.16, 0.16, 0.16)

    const val MAX_AGE = 19.0

    private fun lerp(t: DoubleArray, age: Double): Double {
        val a = age.coerceIn(0.0, MAX_AGE)
        val i = ages.indexOfLast { it <= a }.coerceIn(0, ages.size - 2)
        val f = (a - ages[i]) / (ages[i + 1] - ages[i])
        return t[i] + (t[i + 1] - t[i]) * f
    }

    /** Стойността на дадения перцентил (z) за възрастта. */
    fun height(age: Double, female: Boolean, z: Double) =
        if (female) lerp(hF, age) + z * lerp(hFs, age) else lerp(hM, age) + z * lerp(hMs, age)

    fun weight(age: Double, female: Boolean, z: Double) =
        (if (female) lerp(wF, age) else lerp(wM, age)) * exp(z * lerp(wCv, age))

    fun zHeight(age: Double, female: Boolean, v: Double) =
        if (female) (v - lerp(hF, age)) / lerp(hFs, age) else (v - lerp(hM, age)) / lerp(hMs, age)

    fun zWeight(age: Double, female: Boolean, v: Double) =
        ln(v / (if (female) lerp(wF, age) else lerp(wM, age))) / lerp(wCv, age)

    /** z → перцентил (0–100). */
    fun pct(z: Double): Int = Math.round(phi(z) * 100).toInt().coerceIn(0, 100).let { if (z > 0 && it == 100) 99 else if (z < 0 && it == 0) 1 else it }

    private fun phi(z: Double): Double {
        // Нормалното разпределение (приближение на Абрамовиц–Стегун).
        val t = 1 / (1 + 0.2316419 * kotlin.math.abs(z))
        val d = 0.3989423 * exp(-z * z / 2)
        val p = d * t * (0.3193815 + t * (-0.3565638 + t * (1.781478 + t * (-1.821256 + t * 1.330274))))
        return if (z > 0) 1 - p else p
    }

    /** Петте линии на графиката: 3, 15, 50, 85, 97 перцентил. */
    val lines = listOf(-1.881 to "3", -1.036 to "15", 0.0 to "50", 1.036 to "85", 1.881 to "97")

    /** С думи. */
    fun word(p: Int): String = when {
        p < 3 -> "много под връстниците – покажи на педиатъра"
        p < 15 -> "под средното"
        p <= 85 -> "в нормата за възрастта"
        p <= 97 -> "над средното"
        else -> "много над връстниците – покажи на педиатъра"
    }

    /** ИТМ за деца е сложен (иска отделни криви) – тук само тегло за ръста като ориентир. */
    fun bmi(h: Double, w: Double) = w / ((h / 100) * (h / 100))

}
