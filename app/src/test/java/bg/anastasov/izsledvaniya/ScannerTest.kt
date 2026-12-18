package bg.anastasov.izsledvaniya

import bg.anastasov.izsledvaniya.apt.BoxCode
import bg.anastasov.izsledvaniya.apt.WebLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Скенерът и търсенето по баркод – само с измислени кодове и страници. */
class ScannerTest {
    private val ean = "3801234567898"
    private val gs = '\u001d'

    @Test
    fun eanCheckDigit() {
        assertTrue(BoxCode.checkOk(ean))
        assertFalse(BoxCode.checkOk("3801234567897"))
        assertTrue(BoxCode.checkOk("38012341"))
        assertTrue(BoxCode.checkOk("03801234567898"))
        assertFalse(BoxCode.checkOk("38012"))
        assertTrue(BoxCode.gtinOk("3800000000010"))
    }

    @Test
    fun gs1DataMatrixGivesGtinAndExpiry() {
        val f = BoxCode.gs1("01" + "0$ean" + "17" + "280331" + "10" + "LOT7" + gs + "21" + "SER1")
        assertEquals(ean, f.gtin)
        assertEquals(2028, f.expY)
        assertEquals(3, f.expM)
        // С разделител отпред (FNC1), както го дава камерата.
        assertEquals(ean, BoxCode.gs1("$gs" + "01" + "0$ean" + "17" + "270900").gtin)
    }

    @Test
    fun stableNeedsThreeSameReads() {
        val s = BoxCode.Stable()
        val good = BoxCode.Read(ean, false)
        assertNull(s.feed(listOf(good)))
        assertNull(s.feed(listOf(BoxCode.Read("3801234567897", false)))) // грешна контролна цифра – не се брои
        assertNull(s.feed(listOf(good)))
        assertEquals(ean, s.feed(listOf(good)))
    }

    @Test
    fun stablePrefersDataMatrix() {
        val s = BoxCode.Stable()
        val dm = "01" + "0$ean" + "17" + "290131"
        val plain = BoxCode.Read(ean, false)
        val matrix = BoxCode.Read(dm, true)
        // В един кадър и двата: взима квадратния.
        assertNull(s.feed(listOf(plain, matrix)))
        // После само обикновеният: чака, защото е зърнал квадратен код.
        assertNull(s.feed(listOf(plain)))
        assertNull(s.feed(listOf(plain)))
        assertNull(s.feed(listOf(plain)))
        assertNull(s.feed(listOf(matrix)))
        assertEquals(dm, s.feed(listOf(matrix)))
    }

    @Test
    fun duckDuckGoResults() {
        val html = """
            <div class="result"><h2 class="result__title">
            <a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.framar.bg%2Fprimerin%2D500&amp;rut=x1">ПРИМЕРИН 500 мг 20 таблетки | Framar.bg</a>
            </h2></div>
            <a class="result__a" href="https://example.com/barcode/$ean">Barcode $ean</a>
        """.trimIndent()
        val links = WebLookup.ddgLinks(html)
        assertEquals("https://www.framar.bg/primerin-500", links[0].first)
        assertEquals(1, WebLookup.pick(links).size)
        assertEquals("Framar", WebLookup.shopOf(links[0].first))
        assertEquals("Примерин 500 мг 20 таблетки", WebLookup.clean(links[0].second, ean))
    }

    @Test
    fun bingResultsUnwrapRedirect() {
        val html = """<ol><li class="b_algo"><div><h2><a target="_blank" href="https://www.bing.com/ck/a?!&amp;&amp;p=1&amp;u=a1aHR0cHM6Ly9zb3BoYXJtYWN5LmJnL2JnL3Byb2R1Y3QvcHJpbWVyLTEyMw&amp;ntb=1">Примерин Форте 400 мг х 10 - SOpharmacy</a></h2></div></li></ol>"""
        val links = WebLookup.bingLinks(html)
        assertEquals("https://sopharmacy.bg/bg/product/primer-123", links[0].first)
        assertEquals("SOpharmacy", WebLookup.shopOf(links[0].first))
        assertEquals("Примерин Форте 400 мг х 10", WebLookup.clean(links[0].second))
    }

    @Test
    fun pageNameAndCleaning() {
        val page = """<html><head><title>Купи онлайн | Аптека</title><meta property="og:title" content="Примерин сироп &amp; капки"></head>
            <body><h1 class="p"> ПРИМЕРИН СИРОП 100 мл </h1></body></html>"""
        assertEquals("ПРИМЕРИН СИРОП 100 мл", WebLookup.pageName(page))
        assertEquals("Примерин сироп 100 мл", WebLookup.clean(WebLookup.pageName(page)))
        assertEquals("Примерин сироп & капки", WebLookup.pageName("""<meta property="og:title" content="Примерин сироп &amp; капки">"""))
        assertEquals("Примерин форте 400 мг x 10", WebLookup.clean("КУПИ ПРИМЕРИН ФОРТЕ 400 мг x 10 - цена | SOpharmacy"))
        assertEquals("", WebLookup.clean("Цена | Framar.bg"))
    }
}
