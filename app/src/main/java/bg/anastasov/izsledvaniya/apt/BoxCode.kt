package bg.anastasov.izsledvaniya.apt

/**
 * Баркодовете на кутиите без Android: GS1 DataMatrix, EAN/UPC, контролната цифра
 * и „три еднакви прочитания“, за да не вземем грешен код от бързия скенер.
 */
object BoxCode {
    private const val GS = '\u001d'

    /** Контролната цифра на EAN-8, UPC-A, EAN-13 и GTIN-14 (GS1 mod 10). */
    fun checkOk(code: String): Boolean {
        if (code.length !in setOf(8, 12, 13, 14) || !code.all { it.isDigit() }) return false
        var sum = 0
        code.dropLast(1).reversed().forEachIndexed { i, c -> sum += (c - '0') * (if (i % 2 == 0) 3 else 1) }
        return (10 - sum % 10) % 10 == code.last() - '0'
    }

    /** GTIN от кутията (може да е без нулите отпред) – с вярна контролна цифра. */
    fun gtinOk(g: String): Boolean = g.length in 8..14 && g.all { it.isDigit() } && checkOk(g.padStart(14, '0'))

    /** Разчита GS1 кода от опаковката: (01) GTIN, (17) срок ГГММДД. */
    fun gs1(raw: String): Found {
        val s = raw.trim().removePrefix("]d2").removePrefix("]C1").removePrefix("]Q3").trimStart(GS)
        if (s.all { it.isDigit() } && (s.length == 13 || s.length == 8)) return Found(gtin = s, source = "баркод")
        // UPC-A (12 цифри) = EAN-13 с 0 отпред; GTIN-14 с 0 отпред = EAN-13.
        if (s.all { it.isDigit() } && s.length == 12) return Found(gtin = "0$s", source = "баркод")
        if (s.all { it.isDigit() } && s.length == 14) return Found(gtin = if (s.startsWith("0")) s.drop(1) else s, source = "баркод")
        var i = 0
        var gtin = ""; var y = 0; var m = 0
        fun field(len: Int?): String {
            val start = i
            if (len != null) { i = minOf(s.length, i + len); return s.substring(start, i) }
            val end = s.indexOf(GS, i).let { if (it < 0) s.length else it }
            i = end; return s.substring(start, end)
        }
        var guard = 0
        while (i < s.length && guard++ < 20) {
            if (s[i] == GS) { i++; continue }
            if (i + 2 > s.length) break
            when (s.substring(i, i + 2)) {
                "01" -> { i += 2; gtin = field(14).let { g -> if (g.length == 14 && g.startsWith("0")) g.drop(1) else g } }
                "17", "15", "16" -> {
                    i += 2; val d = field(6)
                    val yy = d.take(2).toIntOrNull(); val mm = d.drop(2).take(2).toIntOrNull()
                    if (d.length == 6 && yy != null && mm != null) { y = 2000 + yy; m = mm }
                }
                // 10 партида, 21 сериен номер, 240, 710 и други: до разделителя
                else -> { i += 2; field(null) }
            }
        }
        if (!gtin.all { it.isDigit() }) gtin = ""
        return Found(gtin = gtin.trimStart('0').ifEmpty { gtin }, expY = y, expM = if (m in 1..12) m else 0, source = "баркод")
    }

    /** Едно прочитане от камерата: суровият текст и дали е квадратен код (DataMatrix). */
    data class Read(val raw: String, val matrix: Boolean)

    /** Става ли за лекарство: 0 = не, 1 = EAN-8/UPC, 2 = EAN-13, 3 = GS1 DataMatrix с (01). */
    fun score(r: Read): Int {
        val s = r.raw.trim().removePrefix("]d2").removePrefix("]C1").removePrefix("]E0").trimStart(GS)
        if (r.matrix) {
            val f = gs1(s)
            return if (f.gtin.isNotEmpty() && gtinOk(f.gtin)) 3 else 0
        }
        if (!s.all { it.isDigit() } || !checkOk(s)) return 0
        return if (s.length == 13 || s.length == 14) 2 else 1
    }

    /**
     * Приема кода чак след [need] еднакви прочитания. Квадратният код с (01) е за предпочитане:
     * ако сме го зърнали, обикновеният баркод чака още малко, за да вземем и срока.
     */
    class Stable(private val need: Int = 3, private val patience: Int = 6) {
        private val counts = HashMap<String, Int>()
        private var sawMatrix = false
        /** Колко пъти е прочетен водещият код (за „2 от 3“ на екрана). */
        var progress = 0
            private set

        fun feed(reads: List<Read>): String? {
            val best = reads.map { it to score(it) }.filter { it.second > 0 }.maxByOrNull { it.second } ?: return null
            val (r, sc) = best
            if (sc == 3) sawMatrix = true
            val key = r.raw.trim()
            val n = (counts[key] ?: 0) + 1
            counts[key] = n
            progress = minOf(n, need)
            return when {
                n < need -> null
                sc == 3 || !sawMatrix || n >= need + patience -> key
                else -> null
            }
        }

        fun reset() { counts.clear(); sawMatrix = false; progress = 0 }
    }
}
