package bg.anastasov.izsledvaniya

import bg.anastasov.izsledvaniya.data.Parser
import bg.anastasov.izsledvaniya.data.SlipReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    private val sheet = """
        МДЛ ЦИБАЛАБ ЕООД
        Дата на вземане: 12.12.2026
        Изследване        Резултат   Мерни единици   Референтни стойности
        Хемоглобин (HGB)  148        g/L             130 - 170
        Левкоцити (WBC)   11,2  H    G/L             3,5 - 10,5
        Среден хемоглобин в еритроцита (MCH) 29.5 pg 27 - 33
        Глюкоза           5,1        mmol/L          3,9 - 6,1
        Холестерол общ    5.8        mmol/L          < 5.2
        LDL-холестерол    3.9        mmol/L          < 3.0
        HDL-холестерол    1.4        mmol/L          > 1.0
        Билирубин директен 3.1 µmol/L 0 - 5
        Билирубин общ     12         µmol/L          3 - 21
        25-OH Витамин D   21         ng/mL           30 - 100
        Витамин B12       410        pmol/L          145 - 570
        ТСХ               2,1        mIU/L           0,4 - 4,0
        АЛАТ              24         U/L             0 - 41
    """.trimIndent()

    @Test fun readsValuesRangesAndUnits() {
        val p = Parser.parse(sheet)
        val by = p.readings.associateBy { it.markerId }
        assertEquals("2026-12-12", p.date)
        assertEquals("Цибалаб", p.lab)
        assertEquals(148.0, by["hgb"]!!.value, 1e-9)
        assertEquals(130.0, by["hgb"]!!.lo!!, 1e-9)
        assertEquals(170.0, by["hgb"]!!.hi!!, 1e-9)
        assertEquals(11.2, by["wbc"]!!.value, 1e-9)
        assertEquals(10.5, by["wbc"]!!.hi!!, 1e-9)
        assertEquals(29.5, by["mch"]!!.value, 1e-9)
        assertEquals(5.1, by["glu"]!!.value, 1e-9)
        assertEquals("mmol/L", by["glu"]!!.unit)
        assertEquals(5.8, by["chol"]!!.value, 1e-9)
        assertNull(by["chol"]!!.lo)
        assertEquals(5.2, by["chol"]!!.hi!!, 1e-9)
        assertEquals(3.9, by["ldl"]!!.value, 1e-9)
        assertEquals(1.0, by["hdl"]!!.lo!!, 1e-9)
        assertEquals(12.0, by["bil"]!!.value, 1e-9)
        assertEquals(21.0, by["vitd"]!!.value, 1e-9)
        assertEquals(410.0, by["b12"]!!.value, 1e-9)
        assertEquals(2.1, by["tsh"]!!.value, 1e-9)
        assertEquals(24.0, by["alt"]!!.value, 1e-9)
    }

    @Test fun valueOnNextLine() {
        val p = Parser.parse("Феритин\n24 µg/L\n30 - 400\nКреатинин 88 µmol/L 62-106")
        val by = p.readings.associateBy { it.markerId }
        assertEquals(24.0, by["ferr"]!!.value, 1e-9)
        assertEquals(88.0, by["crea"]!!.value, 1e-9)
    }

    @Test fun latinLookalikes() {
        // OCR often returns Latin letters inside Cyrillic words.
        val p = Parser.parse("Xoлecтepoл 6,1 mmol/l 0-5,2")
        assertEquals(6.1, p.readings.first { it.markerId == "chol" }.value, 1e-9)
    }

    @Test fun slip() {
        val s = SlipReader.read("МДЛ Цибалаб\nПотребител: 4471203\nПарола: kx7Q2m\n")
        assertEquals("Цибалаб", s.lab)
        assertEquals("4471203", s.user)
        assertEquals("kx7Q2m", s.pass)
        assertTrue(Parser.parse("няма нищо тук").readings.isEmpty())
    }
}
