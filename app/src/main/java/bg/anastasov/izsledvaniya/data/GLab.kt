package bg.anastasov.izsledvaniya.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Labs on the GLab platform (Global System Solutions — Рамус and others on *.glab.bg): the results are taken
 * straight from the lab's service, without opening the site: login → list of referrals → the result as PDF.
 */
object GLab {
    class Referral(val id: Long, val date: String, val packet: String, val type: Int)
    class Fail(msg: String, val badLogin: Boolean = false, val blocked: Boolean = false) : Exception(msg)

    fun handles(portal: String) = runCatching { URL(portal).host.endsWith("glab.bg") }.getOrDefault(false)

    private fun call(url: String, body: JSONObject?, token: String? = null, origin: String): Pair<Int, String> {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 30000
            requestMethod = if (body == null) "GET" else "POST"
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("Origin", origin); setRequestProperty("Referer", "$origin/")
            token?.let { setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
        }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        return code to text
    }

    private fun error(text: String) = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull()

    /** The patient number is inside the login token ("usrlab"). */
    private fun patientId(jwt: String): Long {
        val payload = jwt.split(".").getOrNull(1) ?: throw Fail("Неочакван отговор при входа")
        val json = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))
        return JSONObject(json).getLong("usrlab")
    }

    private fun iso(d: String) = d.split(".").let { if (it.size == 3) "${it[2]}-${it[1].padStart(2, '0')}-${it[0].padStart(2, '0')}" else d }

    class Session(val api: String, val jwt: String, val pid: Long, val origin: String)

    /** Logs in. */
    suspend fun login(portal: String, user: String, pass: String, log: (String) -> Unit = {}): Session = withContext(Dispatchers.IO) {
        val origin = URL(portal).let { "${it.protocol}://${it.host}" }
        val api = runCatching { JSONObject(call("$origin/config.json?ts=${System.currentTimeMillis()}", null, origin = origin).second).getString("apiBaseUrl") }
            .getOrNull()?.trimEnd('/') ?: throw Fail("Сайтът на лабораторията не отговаря")
        log("api $api")
        val (lc, lt) = call("$api/LoginService/LoginPatient", JSONObject().put("username", user).put("password", pass), origin = origin)
        log("вход $lc")
        val msg = error(lt)
        // After a few wrong tries the lab blocks the phone for a while.
        if (msg != null && msg.contains("блокиран", true)) throw Fail("Рамус временно спря входа от този телефон след няколко грешни опита. Опитай пак след няколко минути", blocked = true)
        if (lc == 403 || lc == 401) throw Fail(msg ?: "Грешен потребител или парола", badLogin = true)
        if (lc !in 200..299) throw Fail(error(lt) ?: "Входът не мина ($lc)")
        val jwt = JSONObject(lt).getString("value")
        Session(api, jwt, patientId(jwt), origin)
    }

    /**
     * Every referral of the patient, newest first. The site filters by date (a year back by default), so we also ask
     * for a wide period, in both date formats, and keep everything that comes back.
     */
    suspend fun list(s: Session): List<Referral> = withContext(Dispatchers.IO) {
        val today = java.time.LocalDate.now()
        val ranges = listOf("" to "", "2000-01-01" to today.toString(), "01.01.2000" to today.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")))
        val all = LinkedHashMap<Long, Referral>()
        var firstError: String? = null
        for ((from, to) in ranges) {
            val (rc, rt) = runCatching {
                call("${s.api}/GLabService/GetReferralPatient", JSONObject().put("IDPacient", s.pid).put("DateFrom", from).put("DateTo", to), s.jwt, s.origin)
            }.getOrDefault(0 to "")
            if (rc !in 200..299) { if (firstError == null) firstError = error(rt); continue }
            val arr = runCatching { JSONArray(rt) }.getOrNull() ?: continue
            (0 until arr.length()).map { arr.getJSONObject(it) }.forEach {
                val r = Referral(it.getLong("IdEpruvetka"), iso(it.optString("DateRefferal")), it.optString("Paket"), it.optInt("TipRezultat", 1))
                all.putIfAbsent(r.id, r)
            }
        }
        if (all.isEmpty() && firstError != null) throw Fail(firstError!!)
        all.values.sortedByDescending { it.date }
    }

    /** The result as PDF files (one per language the lab gives); empty if it is not ready. */
    suspend fun pdfs(s: Session, ref: Referral, log: (String) -> Unit = {}): List<ByteArray> = withContext(Dispatchers.IO) {
        // The language code is not documented: take every PDF the lab gives; the caller keeps the Bulgarian one.
        val out = ArrayList<ByteArray>()
        for (lang in listOf(1, 0, 2)) {
            val (pc, pt) = runCatching {
                call("${s.api}/GLabService/GetReferralPatientPDF", JSONObject().put("IDEpruvetka", ref.id).put("TipLanguage", lang).put("TipResultat", ref.type), s.jwt, s.origin)
            }.getOrDefault(0 to "")
            log("pdf език $lang → $pc")
            if (pc !in 200..299) continue
            val b64 = runCatching { JSONArray(pt).getJSONObject(0).getString("DocumentPdf") }.getOrNull() ?: continue
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
            if (bytes.size > 100 && out.none { it.contentEquals(bytes) }) out += bytes
        }
        out
    }

    /** Logs in and returns the newest result. */
    suspend fun fetch(portal: String, user: String, pass: String, log: (String) -> Unit = {}): Pair<List<ByteArray>, Referral> {
        val s = login(portal, user, pass, log)
        val ref = list(s).firstOrNull() ?: throw Fail("Още няма резултати за това картонче")
        val p = pdfs(s, ref, log)
        if (p.isEmpty()) throw Fail("Резултатът още не е готов или не успях да го взема")
        return p to ref
    }

    /** The Bulgarian text of a result: of the PDFs, the one with the most Cyrillic. */
    suspend fun text(ctx: android.content.Context, pdfs: List<ByteArray>): String =
        pdfs.map { b -> Reader.pdfText(ctx) { Labs.stream(b) } }.maxByOrNull { t -> t.count { it in 'а'..'я' || it in 'А'..'Я' } } ?: ""

    /**
     * Saves a result as a test (date from the lab when the sheet has none) and remembers it was taken.
     * Returns the test, or null when nothing could be read.
     */
    fun save(pid: String, lab: String, ref: Referral, text: String, slipId: String?): LabTest? {
        val p = Parser.parse(text)
        if (p.readings.isEmpty()) return null
        val t = LabTest(Store.id(), pid, p.date ?: ref.date, lab, "Сайт", p.readings, System.currentTimeMillis())
        Store.addTest(t)
        Store.glabDone += "$lab:${ref.id}"
        slipId?.let { sid -> Store.slips.firstOrNull { it.id == sid }?.let { Store.addSlip(it.copy(testId = t.id)) } }
        Store.save()
        return t
    }

    /**
     * Every saved slip of a GLab lab, one after another (with a pause, so the lab does not block the phone):
     * brings in the results not taken yet. Returns (imported, slips that did not log in).
     */
    suspend fun importAll(ctx: android.content.Context, pid: String, progress: (String) -> Unit): Pair<Int, Int> {
        var ok = 0; var bad = 0
        val slips = Store.slips.toList().filter { it.profileId == pid && handles(Labs.portal(it.lab)) && !it.badLogin }.distinctBy { it.lab + it.user }
        for ((i, slip) in slips.withIndex()) {
            progress("Картонче ${i + 1} от ${slips.size} · ${slip.lab}…")
            try {
                val s = login(Labs.portal(slip.lab), slip.user, slip.pass)
                for (ref in list(s).filter { "${slip.lab}:${it.id}" !in Store.glabDone }) {
                    val p = pdfs(s, ref)
                    if (p.isNotEmpty() && save(pid, slip.lab, ref, text(ctx, p), slip.id) != null) ok++
                }
            } catch (e: Fail) {
                if (e.badLogin) { Store.markSlip(slip.id, true); bad++ }
                if (e.blocked) { progress(e.message ?: ""); break }
            } catch (e: Exception) { }
            kotlinx.coroutines.delay(2500)
        }
        return ok to bad
    }

    /**
     * The evening check: for slips still waiting (no result yet, from the last 30 days), see if the lab has it.
     * New results are saved and announced. Runs from the alarm, without the app open.
     */
    suspend fun checkWaiting(ctx: android.content.Context) {
        val now = System.currentTimeMillis()
        val since = now - 30L * 24 * 3600 * 1000
        // Only slips that logged in fine before, at most every 6 hours, and only one per lab login.
        val waiting = Store.slips.toList().filter { it.testId == null && it.added > since && !it.badLogin && now - it.lastTry > 6 * 3600 * 1000L }
            .distinctBy { it.lab + it.user }
        for (slip in waiting) {
            val portal = Labs.portal(slip.lab)
            if (!handles(portal)) continue
            runCatching {
                Store.markSlip(slip.id, false)
                val s = try { login(portal, slip.user, slip.pass) } catch (e: Fail) {
                    if (e.badLogin) Store.markSlip(slip.id, true)
                    if (e.blocked) return
                    return@runCatching
                }
                // Чакаме новия резултат: старите изследвания в сайта (отпреди картончето) не са новина.
                val from = java.time.Instant.ofEpochMilli(slip.added).atZone(java.time.ZoneId.systemDefault()).toLocalDate().minusDays(45).toString()
                val ref = list(s).firstOrNull { it.date >= from && "${slip.lab}:${it.id}" !in Store.glabDone } ?: return@runCatching
                val p = pdfs(s, ref)
                if (p.isEmpty()) return@runCatching
                val t = save(slip.profileId, slip.lab, ref, text(ctx, p), slip.id) ?: return@runCatching
                val bad = t.readings.count { it.status() == Status.LOW || it.status() == Status.HIGH }
                val who = Store.profiles.firstOrNull { it.id == slip.profileId }?.name ?: ""
                val crit = Critical.of(t)
                if (crit.isNotEmpty()) Reminders.notify(ctx, t.id.hashCode() + 1, "Обади се на лекар днес" + (if (Store.profiles.size > 1) " · $who" else ""),
                    crit.joinToString("\n") { "${it.name}: ${it.shown}. ${it.why}" })
                Reminders.notify(ctx, t.id.hashCode(), "Резултатите от ${slip.lab} са готови" + (if (Store.profiles.size > 1) " · $who" else ""),
                    "${t.readings.size} показателя" + (if (bad > 0) ", $bad извън нормата" else ", всички в норма") + ". Отвори „Изследвания“.")
            }
        }
    }
}
