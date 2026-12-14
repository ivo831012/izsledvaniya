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

    @Test fun ramusSheet() {
        val t = """
            СМДЛ Рамус ООД
            Име ИВАН ПЕТРОВ  Дата на раждане 01.02.1980
            Дата на взимане на пробата: 17.06.2025
            Скорост на утаяване на Blood 2 mm/h <15
            еритроцитите=СУЕ/ESR
            Левкоцити/WBC abs count Blood 4.7 G/l 3.9 - 10.2
            Неутрофилни гранулоцити/NEU % Blood 55 % 42 - 77 MARKER
            Неутрофилни гранулоцити/NEU abs Blood 2.6 G/l 1.5 - 7.7
            Еозинофилни гранулоцити/EO % Blood 3.1 % 0.5 - 5.5
            Лимфоцити/LYM % Blood 33 % 20 - 44
            Моноцити/MO % Blood 8.4 % 2 - 9.5
            Базофилни гранулоцити/BASO % Blood 0.57 % 0 - 1.75
            Еритроцити/RBC abs count Blood 4.91 T/l 4.30 - 5.75
            Хемоглобин/HGB Blood 147 g/l 135 - 172
            Хематокрит/HCT Blood 0.455 l/l 0.395 - 0.505
            Среден обем на един еритроцит/MCV Blood 93 fl 80 - 99
            Средна концентрация на хемоглобин в един еритроцит/MCH Blood 29.9 pg 27 - 33.5
            Средна концентрация на хемоглобин в еритроцитите/MCHC Blood 323 g/l 315 - 360
            Девиация на еритроцитното Blood 12.9 % 11.5 - 15
        """.trimIndent()
        val p = Parser.parse(t)
        val by = p.readings.associateBy { it.markerId }
        assertEquals("2025-06-17", p.date)
        assertEquals("Рамус", p.lab)
        assertEquals(2.0, by["esr"]!!.value, 1e-9)
        assertEquals(15.0, by["esr"]!!.hi!!, 1e-9)
        assertEquals(4.7, by["wbc"]!!.value, 1e-9)
        assertEquals("G/L", by["wbc"]!!.unit)
        assertEquals(55.0, by["neu"]!!.value, 1e-9)
        assertEquals(3.1, by["eos"]!!.value, 1e-9)
        assertEquals(33.0, by["lym"]!!.value, 1e-9)
        assertEquals(8.4, by["mon"]!!.value, 1e-9)
        assertEquals(0.57, by["bas"]!!.value, 1e-9)
        assertEquals(4.91, by["rbc"]!!.value, 1e-9)
        assertEquals(147.0, by["hgb"]!!.value, 1e-9)
        assertEquals("g/L", by["hgb"]!!.unit)
        assertEquals(0.455, by["hct"]!!.value, 1e-9)
        assertEquals(93.0, by["mcv"]!!.value, 1e-9)
        assertEquals(29.9, by["mch"]!!.value, 1e-9)
        assertEquals(323.0, by["mchc"]!!.value, 1e-9)
        assertEquals(12.9, by["rdw"]!!.value, 1e-9)
    }

    @Test fun slipWithIdReadAsTen() {
        // OCR reads the printed "ID" as "10"; the made-up login must still be found.
        val s = SlipReader.read("ИВАН ПЕТРОВ\nПотребител 10: 12345678\nПарола: 9876543210\nwww.ramuslab.com")
        assertEquals("Рамус", s.lab)
        assertEquals("12345678", s.user)
        assertEquals("9876543210", s.pass)
    }

    @Test fun moreMarkersAndUnknownOnes() {
        val t = """
            Калций общ Serum 2.41 mmol/l 2.15 - 2.55
            Билирубин директен Serum 3.1 µmol/l 0 - 5.1
            Билирубин общ Serum 12 µmol/l 3 - 21
            Пролактин Serum 310 mIU/l 86 - 324
            Анти-ТПО Serum 12 IU/ml 0 - 34
            Витамин B6 Serum 55 nmol/l 35 - 110
            Дата на раждане 01.02.1980
        """.trimIndent()
        val by = Parser.parse(t).readings.associateBy { it.markerId }
        assertEquals(2.41, by["ca"]!!.value, 1e-9)
        assertEquals(3.1, by["bild"]!!.value, 1e-9)
        assertEquals(12.0, by["bil"]!!.value, 1e-9)
        assertEquals(310.0, by["prl"]!!.value, 1e-9)
        assertEquals(12.0, by["tpo"]!!.value, 1e-9)
        val b6 = by["x:витамин b6"]!!
        assertEquals(55.0, b6.value, 1e-9)
        assertEquals(35.0, b6.lo!!, 1e-9)
        assertEquals(110.0, b6.hi!!, 1e-9)
        assertEquals(6, by.size)
    }
}
