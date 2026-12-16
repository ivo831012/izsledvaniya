package bg.anastasov.izsledvaniya

import bg.anastasov.izsledvaniya.data.Growth
import bg.anastasov.izsledvaniya.data.Interactions
import bg.anastasov.izsledvaniya.data.MedEffects
import bg.anastasov.izsledvaniya.data.Norms
import bg.anastasov.izsledvaniya.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesTest {
    @Test
    fun growthMedianIsFiftiethPercentile() {
        val z = Growth.zHeight(8.0, false, Growth.height(8.0, false, 0.0))
        assertEquals(50, Growth.pct(z))
        assertTrue(Growth.pct(Growth.zWeight(5.0, true, 30.0)) > 97)
        assertTrue(Growth.pct(Growth.zHeight(10.0, false, 120.0)) < 3)
    }

    @Test
    fun normsDependOnSexAndAge() {
        assertEquals(135.0, Norms.of("hgb", "m", 40)!!.first!!, 1e-9)
        assertEquals(120.0, Norms.of("hgb", "f", 40)!!.first!!, 1e-9)
        assertEquals(6.5, Norms.of("psa", "m", 75)!!.second!!, 1e-9)
        assertNull(Norms.of("psa", "f", 75))
        assertNull(Norms.of("hgb", "m", null))
        val p = Profile("p", "Тест", sex = "m", birthYear = "1980")
        assertEquals(46, Norms.age(p, "2026-05-01"))
    }

    @Test
    fun dailyVitaminDFromDose() {
        assertEquals(4000.0, MedEffects.dailyIu("2000 IU · 1 капс. × 2 на ден")!!, 1e-9)
        assertEquals(1000.0, MedEffects.dailyIu("1000 IU")!!, 1e-9)
        assertNull(MedEffects.dailyIu("500 мг · 1 табл. × 1 на ден"))
    }

    @Test
    fun interactionsFound() {
        val hits = Interactions.check(listOf("Синтром 4 мг", "Нурофен 400"))
        assertEquals(1, hits.size)
        assertEquals(Interactions.Level.HIGH, hits[0].level)
        assertTrue(Interactions.check(listOf("Витамин D3", "Омега-3")).isEmpty())
    }

    @Test
    fun runOutAndPlanPeriod() {
        val plan = bg.anastasov.izsledvaniya.apt.Plan(listOf(8 * 60, 20 * 60), 127, 1, "2026-01-10", "2026-01-20")
        val m = bg.anastasov.izsledvaniya.apt.Med(1, "Тест", qty = 10, plan = plan)
        assertEquals(5, bg.anastasov.izsledvaniya.data.RunOut.days(m))
        assertTrue(plan.on(java.time.LocalDate.parse("2026-01-15")))
        assertTrue(!plan.on(java.time.LocalDate.parse("2026-01-21")))
        assertTrue(!plan.on(java.time.LocalDate.parse("2026-01-09")))
    }

    @Test
    fun photoStrengthAndKind() {
        assertEquals("2000 IU", bg.anastasov.izsledvaniya.apt.Scan.strength("ВИТАМИН D3 2000 IU 60 капсули"))
        assertEquals(bg.anastasov.izsledvaniya.apt.MedKind.HOMEO, bg.anastasov.izsledvaniya.apt.Scan.kindOf("Arnica montana 9 CH гранули"))
    }

    @Test
    fun barcodesNormalized() {
        assertEquals("0012345678905", bg.anastasov.izsledvaniya.apt.Scan.gs1("012345678905").gtin)
        assertEquals("3800123456789", bg.anastasov.izsledvaniya.apt.Scan.gs1("03800123456789").gtin)
        val dm = bg.anastasov.izsledvaniya.apt.Scan.gs1("0103800123456789172806301012345")
        assertEquals("3800123456789", dm.gtin)
        assertEquals(2028, dm.expY)
    }
}
