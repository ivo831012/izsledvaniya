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
    class Fail(msg: String, val badLogin: Boolean = false) : Exception(msg)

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

    /** Logs in and returns the newest result as PDF files (one per language the lab gives), and the referral. */
    suspend fun fetch(portal: String, user: String, pass: String, log: (String) -> Unit = {}): Pair<List<ByteArray>, Referral> = withContext(Dispatchers.IO) {
        val origin = URL(portal).let { "${it.protocol}://${it.host}" }
        val api = runCatching { JSONObject(call("$origin/config.json?ts=${System.currentTimeMillis()}", null, origin = origin).second).getString("apiBaseUrl") }
            .getOrNull()?.trimEnd('/') ?: throw Fail("Сайтът на лабораторията не отговаря")
        log("api $api")

        val (lc, lt) = call("$api/LoginService/LoginPatient", JSONObject().put("username", user).put("password", pass), origin = origin)
        log("вход $lc")
        if (lc == 403 || lc == 401) throw Fail(error(lt) ?: "Грешен потребител или парола", badLogin = true)
        if (lc !in 200..299) throw Fail(error(lt) ?: "Входът не мина ($lc)")
        val jwt = JSONObject(lt).getString("value")
        val pid = patientId(jwt)

        val (rc, rt) = call("$api/GLabService/GetReferralPatient", JSONObject().put("IDPacient", pid).put("DateFrom", "").put("DateTo", ""), jwt, origin)
        log("списък $rc")
        if (rc !in 200..299) throw Fail(error(rt) ?: "Не успях да взема списъка с изследвания")
        val arr = JSONArray(rt)
        val refs = (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { Referral(it.getLong("IdEpruvetka"), iso(it.optString("DateRefferal")), it.optString("Paket"), it.optInt("TipRezultat", 1)) }
            .sortedByDescending { it.date }
        val ref = refs.firstOrNull() ?: throw Fail("Още няма резултати за това картонче")

        // The language code is not documented: take every PDF the lab gives; the caller keeps the Bulgarian one.
        val pdfs = ArrayList<ByteArray>()
        for (lang in listOf(1, 0, 2)) {
            val (pc, pt) = call("$api/GLabService/GetReferralPatientPDF",
                JSONObject().put("IDEpruvetka", ref.id).put("TipLanguage", lang).put("TipResultat", ref.type), jwt, origin)
            log("pdf език $lang → $pc")
            if (pc !in 200..299) continue
            val b64 = runCatching { JSONArray(pt).getJSONObject(0).getString("DocumentPdf") }.getOrNull() ?: continue
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
            if (bytes.size > 100 && pdfs.none { it.contentEquals(bytes) }) pdfs += bytes
        }
        if (pdfs.isEmpty()) throw Fail("Резултатът още не е готов или не успях да го взема")
        pdfs to ref
    }
}
