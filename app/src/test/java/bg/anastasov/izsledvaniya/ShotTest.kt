package bg.anastasov.izsledvaniya

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import bg.anastasov.izsledvaniya.data.*
import bg.anastasov.izsledvaniya.ui.*
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h1500dp-420dpi")
class ShotTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String, prep: () -> Unit) {
        rule.runOnUiThread(prep)
        repeat(4) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); rule.mainClock.advanceTimeBy(1500) }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        captureScreenRoboImage("shots/$name.png")
    }

    private fun tap(s: String) { rule.onAllNodesWithText(s)[0].performClick(); rule.mainClock.advanceTimeBy(1500) }

    @Test
    fun all() {
        rule.mainClock.autoAdvance = false
        val today = LocalDate.now()
        fun r(id: String, v: Double, u: String, lo: Double?, hi: Double?) = Reading(id, v, u, lo, hi, id)
        rule.runOnUiThread {
            Intro.show = false
            Store.updateProfile(Store.profile("me").copy(name = "Мария", sex = "f", birthYear = "1960", allergies = "пеницилин"))
            Store.profiles += Profile("m", "Петър", sex = "m", birthYear = "1955")
            Store.addTest(LabTest("t0", "me", "2021-03-10", "Синево", "Сайт", listOf(r("ldl", 5.9, "mmol/L", null, 3.0), r("hgb", 60.0, "g/L", 120.0, 155.0)), 0))
            Store.addTest(LabTest("t1", "me", today.minusMonths(6).toString(), "Рамус", "Сайт", listOf(r("vitd", 50.0, "nmol/L", 75.0, 250.0), r("k", 4.6, "mmol/L", 3.5, 5.1)), 1))
            Store.addTest(LabTest("t2", "me", today.minusDays(1).toString(), "Цибалаб", "Сайт", listOf(r("vitd", 34.0, "ng/mL", 30.0, 100.0), r("k", 6.4, "mmol/L", 3.5, 5.1), r("glu", 5.2, "mmol/L", 3.9, 6.1)), 2))
            Store.addTest(LabTest("t3", "m", today.minusDays(9).toString(), "Рамус", "Сайт", listOf(r("glu", 5.2, "mmol/L", 3.9, 6.1)), 3))
            Store.saveVisit(Visit("v1", "me", today.toString(), "Кардиолог", doctor = "д-р Иванова", place = "Пирогов", next = today.plusDays(5).toString(), booked = true, nextTime = "14:30"))
            val a = bg.anastasov.izsledvaniya.apt.Apt.state(rule.activity)
            a.reload()
            a.change { d -> d.copy(meds = listOf(
                bg.anastasov.izsledvaniya.apt.Med(1, "Аугментин 1000 мг", owner = "me", plan = bg.anastasov.izsledvaniya.apt.Plan(listOf(480, 1200)), qty = 14),
                bg.anastasov.izsledvaniya.apt.Med(2, "Витамин D3", owner = "me", plan = bg.anastasov.izsledvaniya.apt.Plan(listOf(540)), qty = 60)),
                members = d.members.map { it.copy(doctorPhone = "0888 123 456") }) }
            val s = bg.anastasov.izsledvaniya.apt.Slots.day(a.db, today)
            a.take(1, s[0].slot); a.take(2, s[1].slot, skipped = true)
        }
        shot("20-fam") { Ui.tab(Screen.Family) }
        rule.onAllNodes(androidx.compose.ui.test.hasClickAction())[5].performClick(); rule.mainClock.advanceTimeBy(1500)
        tap("Изтрий човека"); shot("21-del") { }
        tap("Изтрий"); shot("22-gone") { }
        check(Store.profiles.size == 1)
        tap("Върни"); shot("23-back") { }
        check(Store.profiles.size == 2 && Store.testsOf("m").size == 1)
        for ((sfx, mode) in listOf("" to "light", "-t" to "dark")) {
            rule.runOnUiThread { Theme.set(rule.activity, mode) }
            shot("01-home$sfx") { Ui.tab(Screen.Home) }
            shot("02-tools$sfx") { Ui.tab(Screen.Tools) }
            shot("03-test$sfx") { Ui.go(Screen.Test("t2")) }
            shot("04-marker-k$sfx") { Ui.go(Screen.Marker("k")) }
            shot("05-marker-vitd$sfx") { Ui.go(Screen.Marker("vitd")) }
            shot("06-visit$sfx") { Ui.tab(Screen.Home); Ui.go(Screen.Visit("v1")) }
            shot("07-visits$sfx") { Ui.go(Screen.Visits) }
            shot("08-settings$sfx") { Ui.go(Screen.Settings) }
            shot("09-triage$sfx") { Ui.go(Screen.Triage) }
            tap("Отравяне"); shot("09b-triage$sfx") { }
            shot("08b-pass$sfx") { Ui.tab(Screen.Home); Ui.go(Screen.Settings) }
            tap("Сложи парола"); shot("08c-pass$sfx") { }
            shot("10-family$sfx") { Ui.tab(Screen.Family) }
            shot("11-apt$sfx") { val a = bg.anastasov.izsledvaniya.apt.Apt.state(rule.activity); a.stack = emptyList(); Ui.tab(Screen.Apteka); a.tab = bg.anastasov.izsledvaniya.apt.Tab.MORE }
            shot("12-allergy$sfx") { bg.anastasov.izsledvaniya.apt.Apt.state(rule.activity).open(bg.anastasov.izsledvaniya.apt.Screen.Detail(1)) }
            shot("13-notice$sfx") { bg.anastasov.izsledvaniya.apt.Apt.state(rule.activity).stack = emptyList(); Ui.tab(Screen.Home); Store.notice = "Файлът с данните беше повреден. Върнах последното добро копие от 22.12.2026. Провери дали последните ти записи са тук." }
            rule.runOnUiThread { Store.notice = "" }
        }
    }
}
