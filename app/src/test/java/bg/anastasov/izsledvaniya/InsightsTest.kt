package bg.anastasov.izsledvaniya

import bg.anastasov.izsledvaniya.data.Advice
import bg.anastasov.izsledvaniya.data.Insights
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private fun r(v: Double, lo: Double?, hi: Double?) = Reading("x", v, "", lo, hi, "")

    @Test
    fun distanceIsZeroInsideAndGrowsOutside() {
        assertEquals(0.0, Insights.distance(r(5.0, 4.0, 6.0)), 1e-9)
        assertEquals(0.5, Insights.distance(r(7.0, 4.0, 6.0)), 1e-9)
        assertEquals(1.0, Insights.distance(r(2.0, 4.0, 6.0)), 1e-9)
        assertTrue(Insights.distance(r(6.0, null, 5.0)) > 0)
    }

    @Test
    fun tipsOnlyWhenOutOfRange() {
        assertTrue(Advice.tips("vitd", Status.LOW).isNotEmpty())
        assertTrue(Advice.tips("vitd", Status.OK).isEmpty())
        assertEquals(3, Advice.recheckMonths("vitd", Status.LOW))
        assertEquals(12, Advice.recheckMonths("ldl", Status.OK))
    }
}

class InfoTest {
    @Test
    fun everyMarkerIsExplained() {
        val missing = bg.anastasov.izsledvaniya.data.Markers.all.map { it.id }.filter { bg.anastasov.izsledvaniya.data.Info.of(it) == null }
        assertTrue("Без описание: $missing", missing.isEmpty())
    }
}

class MarkerDbTest {
    @Test
    fun onlineBaseIsValidAndComplete() {
        val f = listOf(java.io.File("../markers.json"), java.io.File("markers.json")).first { it.exists() }
        val (ms, info) = bg.anastasov.izsledvaniya.data.MarkerDb.parse(org.json.JSONObject(f.readText()))
        val ids = ms.map { it.id }.toSet()
        val missing = bg.anastasov.izsledvaniya.data.Markers.builtIn.map { it.id }.filter { it !in ids }
        assertTrue("Липсват в markers.json: $missing", missing.isEmpty())
        assertTrue(info.values.all { it.about.isNotBlank() })
        assertEquals(ids.size, ms.size)
    }

    @Test
    fun learnedNameIsRecognised() {
        bg.anastasov.izsledvaniya.data.Markers.setLearned(mapOf(bg.anastasov.izsledvaniya.data.Text.norm("лош холестерол фракция") to "ldl"))
        val p = bg.anastasov.izsledvaniya.data.Parser.parse("Лош холестерол фракция 3,1 mmol/L 0 - 3,0")
        assertTrue(p.readings.any { it.markerId == "ldl" })
        bg.anastasov.izsledvaniya.data.Markers.setLearned(emptyMap())
    }
}

class DietTest {
    @Test
    fun veganGetsNoMeatTips() {
        val d = bg.anastasov.izsledvaniya.data.Diet
        val tips = bg.anastasov.izsledvaniya.data.Advice.tips("ferr", bg.anastasov.izsledvaniya.data.Status.LOW).filter { d.fits("vegan", it) }
        assertTrue(tips.none { it.contains("месо", ignoreCase = true) })
        assertTrue(d.extra("vegan", "b12", bg.anastasov.izsledvaniya.data.Status.LOW).isNotEmpty())
        assertEquals(56L, bg.anastasov.izsledvaniya.data.Donor.gapDays("whole"))
    }
}

class SlipTableTest {
    @Test
    fun cibalabTableAndDottedZero() {
        val s = bg.anastasov.izsledvaniya.data.SlipReader
        val text = "Медицинска лаборатория Цибалаб\nИван Иванов\nПотребител ID Парола\n1-22334455 | 70118803\n"
        val l = s.read(text)
        assertEquals("1-22334455", l.user)
        assertEquals("70118803", l.pass)
        // Tesseract saw 8 instead of a dotted 0; ML Kit read it right.
        val fixed = s.fix(l.copy(pass = "78118883"), "Potrebitel ID Parola\n1-22334455 70118803")
        assertEquals("70118803", fixed.pass)
    }
}

class SlipLayoutTest {
    @Test
    fun twoCodesOnOneRow() {
        val W = bg.anastasov.izsledvaniya.data.Word::class.java
        fun w(t: String, l: Int, top: Int) = bg.anastasov.izsledvaniya.data.Word(t, l, top, l + 200, top + 40)
        val words = listOf(w("Napona", 520, 430), w("ID", 300, 430), w("1-22334455", 80, 500), w("|", 330, 500), w("70118803", 480, 502))
        val r = bg.anastasov.izsledvaniya.data.SlipReader.fromLayout(words)
        assertEquals("1-22334455" to "70118803", r)
        // Password on the left of an iLab number still gives the iLab number as the user.
        val r2 = bg.anastasov.izsledvaniya.data.SlipReader.fromLayout(listOf(w("70118803", 80, 500), w("1-22334455", 480, 500)))
        assertEquals("1-22334455" to "70118803", r2)
        assertTrue(W != null)
    }
}

class SlipStackedTest {
    @Test
    fun ramusCodesOneUnderTheOther() {
        fun w(t: String, l: Int, top: Int) = bg.anastasov.izsledvaniya.data.Word(t, l, top, l + 300, top + 60)
        // Cut labels ("ебител ID:", "ла:") are not read; only the places of the codes are.
        val words = listOf(w("ID:", 300, 1350), w("33445566", 560, 1350), w("na:", 0, 1530), w("8811223344", 200, 1530), w("ramuslab.com", 0, 1690))
        assertEquals("33445566" to "8811223344", bg.anastasov.izsledvaniya.data.SlipReader.fromLayout(words))
    }
}

class DocsTest {
    @Test
    fun diagnosesAndEpicrisis() {
        val f = listOf(java.io.File("../icd10.json"), java.io.File("icd10.json")).first { it.exists() }
        bg.anastasov.izsledvaniya.data.Icd.parse(org.json.JSONObject(f.readText()))
        val dx = bg.anastasov.izsledvaniya.data.Icd.find("Диагноза: E78.0 Чиста хиперхолестеролемия; I10\nВзимам витамин B12")
        assertEquals(listOf("E78.0", "I10"), dx.map { it.code })
        assertTrue(dx[0].known)
        val d = bg.anastasov.izsledvaniya.data.DocReader.read("АМБУЛАТОРЕН ЛИСТ\nДата: 12.03.2026\nД-р Петър Петров, кардиолог\nДиагноза: I10 Есенциална хипертония\nТерапия: Амлодипин 5 мг сутрин")
        assertEquals("Кардиолог", d.specialty)
        assertEquals("д-р Петър Петров", d.doctor)
        assertTrue(d.notes!!.contains("Диагноза"))
        assertTrue(d.notes!!.contains("Амлодипин"))
    }
}

class VitDTest {
    @Test
    fun nameOnTwoLinesWith25OH() {
        val text = "Метаболити, Витамини\nИме на теста(изследване) Резултат Единици Референтна стойност\n25(OH)-Витамин D/25(OH)-Vitamin\nD 18.8 ng/ml >30 CMIA\nВитамин B12/Vitamin\nB12=Cobalamin 214 pg/ml 187 - 883 CMIA"
        val r = bg.anastasov.izsledvaniya.data.Parser.parse(text).readings
        val d = r.first { it.markerId == "vitd" }
        assertEquals(18.8, d.value, 1e-9)
        assertEquals(30.0, d.lo!!, 1e-9)
        assertEquals(214.0, r.first { it.markerId == "b12" }.value, 1e-9)
    }
}
