package bg.anastasov.izsledvaniya

import bg.anastasov.izsledvaniya.data.Allergy
import bg.anastasov.izsledvaniya.data.Backup
import bg.anastasov.izsledvaniya.data.Critical
import bg.anastasov.izsledvaniya.data.Crypt
import bg.anastasov.izsledvaniya.data.LabTest
import bg.anastasov.izsledvaniya.data.Reading
import bg.anastasov.izsledvaniya.data.Reminder
import bg.anastasov.izsledvaniya.data.Reminders
import bg.anastasov.izsledvaniya.data.Screening
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.Units
import bg.anastasov.izsledvaniya.data.Visit
import bg.anastasov.izsledvaniya.ui.parseTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate

class SafetyTest {
    private fun r(id: String, v: Double, unit: String, lo: Double? = null, hi: Double? = null) = Reading(id, v, unit, lo, hi, "")
    private fun dir() = File.createTempFile("izs", "").let { it.delete(); it.mkdirs(); it }

    // ---------- единици ----------
    @Test
    fun unitsFromTwoLabsBecomeOne() {
        val a = LabTest("a", "me", "2026-01-01", "А", "", listOf(r("vitd", 50.0, "nmol/L", 75.0, 250.0)), 1)
        val b = LabTest("b", "me", "2026-06-01", "Б", "", listOf(r("vitd", 30.0, "ng/mL", 30.0, 100.0)), 2)
        val h = Units.same(listOf(a.readings[0] to a, b.readings[0] to b))
        assertEquals(20.03, h[0].first.value, 0.01)
        assertEquals("ng/mL", h[0].first.unit)
        assertEquals(30.05, h[0].first.lo!!, 0.01)
        assertEquals(30.0, h[1].first.value, 1e-9)
    }

    @Test
    fun unitSpellingsAreTheSame() {
        assertEquals(Units.canon("µmol/L"), Units.canon("мкмол/л"))
        assertEquals(Units.canon("mmol/L"), Units.canon("ммол/л"))
        assertEquals(Units.canon("nmol/L"), Units.canon("нмол/л"))
        assertEquals(Units.canon("ng/mL"), Units.canon("нг/мл"))
        assertEquals(Units.canon("G/L"), Units.canon("x10^9/L"))
        assertEquals(41.0, Units.convert("hba1c", 5.9, "%", "mmol/mol")!!, 0.2)
        assertNull(Units.convert("k", 4.0, "mg/dl", "mmol/L"))
        // Непозната единица: стойността остава, каквато е.
        assertEquals(4.0, Units.to(r("k", 4.0, "mg/dL"), "mmol/L").value, 1e-9)
    }

    // ---------- опасни стойности ----------
    @Test
    fun criticalValues() {
        assertTrue(Critical.of(r("k", 6.4, "mmol/L", 3.5, 5.1))!!.high)
        assertFalse(Critical.of(r("hgb", 6.2, "g/dL", 13.5, 17.5))!!.high)
        assertNull(Critical.of(r("k", 5.4, "mmol/L", 3.5, 5.1)))
        // 15,4 с погрешна единица, но в нормата на лабораторията – не плаши.
        assertNull(Critical.of(r("hgb", 15.4, "g/L", 13.5, 17.5)))
        assertNull(Critical.of(r("chol", 9.0, "mmol/L", null, 5.2)))
        assertTrue(Critical.fresh(LocalDate.now().toString()))
        assertFalse(Critical.fresh(LocalDate.now().minusDays(60).toString()))
    }

    // ---------- алергии ----------
    @Test
    fun allergyCoversTheGroup() {
        assertNotNull(Allergy.group("пеницилин", "Аугментин 1000 мг"))
        assertNotNull(Allergy.group("Амоксицилин; полени", "Ospamox"))
        assertNotNull(Allergy.group("НСПВС", "Нурофен"))
        assertNotNull(Allergy.group("аналгин", "Бенталгин"))
        assertNull(Allergy.group("пеницилин", "Парацетамол"))
        assertNull(Allergy.group("ягоди", "Аугментин"))
        assertNull(Allergy.group("", "Аугментин"))
        assertTrue(Allergy.cross("пеницилин", "Зинат"))
        assertFalse(Allergy.cross("пеницилин", "Аугментин"))
    }

    // ---------- профилактика ----------
    @Test
    fun fluShotIsNotTetanus() {
        fun item(id: String) = Screening.all.first { it.id == id }
        val flu = Visit("1", "me", "2026-10-10", kind = "Ваксина", reason = "Грип")
        assertTrue(item("flu").matches(flu)); assertFalse(item("tetanus").matches(flu))
        val tet = flu.copy(reason = "Тетанус")
        assertTrue(item("tetanus").matches(tet)); assertFalse(item("flu").matches(tet))
        val belly = Visit("2", "me", "2026-10-10", kind = "Ехография", reason = "корем")
        assertTrue(item("abdo").matches(belly)); assertFalse(item("breast").matches(belly))
        assertTrue(item("breast").matches(belly.copy(kind = "Мамография", reason = "")))
        assertTrue(item("dent").matches(Visit("3", "me", "2026-10-10", specialty = "Зъболекар")))
    }

    // ---------- напомняния ----------
    @Test
    fun reminderTitles() {
        val today = LocalDate.parse("2026-12-23")
        val rem = Reminder("r", "me", "2026-12-23", "Кардиолог")
        val v = Visit("1", "me", "2026-12-01", next = "2026-12-24", booked = true, nextTime = "14:30")
        assertEquals("Утре имаш час", Reminders.title(rem, v, today))
        assertEquals("Днес имаш час", Reminders.title(rem, v.copy(next = "2026-12-23"), today))
        assertEquals("Запиши си час при лекар", Reminders.title(rem, v.copy(booked = false), today))
        assertEquals("Време е за изследване", Reminders.title(rem.copy(text = "Изследвай Феритин"), null, today))
        assertEquals("2026-12-24T14:30", v.at.toString())
    }

    @Test
    fun hourIsReadHoweverItIsTyped() {
        assertEquals("14:30", parseTime("1430")); assertEquals("14:30", parseTime("14.30"))
        assertEquals("09:05", parseTime("9:05")); assertEquals("09:00", parseTime("9"))
        assertNull(parseTime("25:00")); assertNull(parseTime("")); assertNull(parseTime("99999"))
    }

    // ---------- копие с парола ----------
    @Test
    fun lockedBackupOpensOnlyWithThePassword() {
        val data = ByteArray(2_500_000) { (it * 31 % 251).toByte() }
        val out = ByteArrayOutputStream()
        Crypt.encrypt(out, "тайна123").use { it.write(data) }
        val enc = out.toByteArray()
        assertTrue(Backup.isLocked { ByteArrayInputStream(enc) })
        assertFalse(Backup.isLocked { ByteArrayInputStream(data) })
        assertArrayEquals(data, Crypt.decrypt(ByteArrayInputStream(enc), "тайна123").use { it.readBytes() })
        assertTrue(runCatching { Crypt.decrypt(ByteArrayInputStream(enc), "друга").use { it.readBytes() } }.exceptionOrNull() is Crypt.WrongPassword)
        // Отрязан файл не минава за цял.
        val cut = enc.copyOf(enc.size - 700_000)
        assertTrue(runCatching { Crypt.decrypt(ByteArrayInputStream(cut), "тайна123").use { it.readBytes() } }.exceptionOrNull() is IOException)
    }

    // ---------- данните не се губят ----------
    private val good = """{"id":"t1","p":"me","date":"2026-05-01","lab":"Рамус","r":[{"m":"glu","v":5.1,"u":"mmol/L"}]}"""
    private fun data(tests: String) = """{"profiles":[{"id":"me","name":"Аз"},{"id":"m","name":"Мама"}],"tests":[$tests],"visits":[{"id":"v1","p":"m","date":"2026-05-01","nt":"10:00","next":"2027-01-10"}],"extra":{"hab:m":"{}"}}"""

    @Test
    fun oneBrokenRecordDoesNotLoseTheRest() {
        val f = File(dir(), "data.json"); f.writeText(data("""{"id":"лош"},$good"""))
        Store.notice = ""; Store.open(f)
        assertEquals(listOf("t1"), Store.tests.map { it.id })
        assertEquals(2, Store.profiles.size); assertEquals("10:00", Store.visits.single().nextTime)
        assertTrue(Store.notice.isNotEmpty())
        assertTrue(f.parentFile!!.listFiles()!!.any { it.name.startsWith("povreden-") && it.readText().contains("лош") })
    }

    @Test
    fun brokenFileFallsBackToTheLastGoodCopy() {
        val f = File(dir(), "data.json"); f.writeText(data(good))
        Store.notice = ""; Store.open(f)
        assertEquals("", Store.notice)
        f.writeText(data(good).take(90))
        Store.open(f)
        assertEquals(1, Store.tests.size); assertTrue(Store.notice.contains("повреден"))
        assertTrue(f.readText().contains("t1"))
        Store.notice = ""
    }

    @Test
    fun badBackupLeavesTheCurrentData() {
        val f = File(dir(), "data.json"); f.writeText(data(good)); Store.open(f)
        assertFalse(Store.importText("""{"tests":[],"profiles":[],"nudged":{"a":{}}, "learned":{"x":[1]}, "extra":"""))
        assertFalse(Store.importText("няма"))
        assertEquals(1, Store.tests.size)
    }

    @Test
    fun deletedPersonComesBackWhole() {
        val f = File(dir(), "data.json"); f.writeText(data(good.replace("\"me\"", "\"m\""))); Store.open(f)
        val back = Store.removeProfile("m")!!
        assertEquals(1, Store.profiles.size); assertTrue(Store.tests.isEmpty() && Store.visits.isEmpty() && Store.extra.isEmpty())
        back()
        assertEquals("Мама", Store.profiles[1].name)
        assertEquals(1, Store.tests.size); assertEquals(1, Store.visits.size); assertTrue(Store.extra.containsKey("hab:m"))
        assertNull(Store.removeProfile("me"))
    }

    // ---------- старите изследвания не вдигат тревога ----------
    @Test
    fun oldTestsStayInHistoryOnly() {
        val f = File(dir(), "data.json"); f.writeText(data(good)); Store.open(f); Store.tests.clear()
        fun k(id: String, date: String, v: Double) { Store.tests += LabTest(id, "me", date, "Рамус", "", listOf(r("k", v, "mmol/L", 3.5, 5.1)), 1) }
        k("a", "2019-03-01", 4.8); k("b", "2020-03-01", 5.3); k("c", "2021-03-01", 6.4)
        assertEquals(3, Store.history("me", "k").size)
        // Влошавал се е до 2021 – остава като „провери пак“, без тревога.
        assertTrue(bg.anastasov.izsledvaniya.data.Drift.of("me").single().old)
        assertTrue(bg.anastasov.izsledvaniya.data.NextTests.of("me").any { it.markerId == "k" && it.why.contains("2021") })
        assertTrue(Critical.now("me").isEmpty())
        assertTrue(bg.anastasov.izsledvaniya.data.NextTests.of("me").none { it.why == "беше високо" })
        assertFalse(bg.anastasov.izsledvaniya.data.Recent.news("2021-03-01"))
        // Същото, но с нов резултат – вече е за внимание.
        k("d", LocalDate.now().toString(), 6.6)
        // Продължава да се влошава: старите стойности влизат в сметката.
        assertFalse(bg.anastasov.izsledvaniya.data.Drift.of("me").single().old)
        assertEquals(1, Critical.now("me").size)
    }
}
