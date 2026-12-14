package bg.anastasov.izsledvaniya.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The marker base lives in GitHub (markers.json in the repo). The app downloads it, keeps a copy on the phone
 * and lays it over the built-in list — new markers and explanations arrive without a new version.
 */
object MarkerDb {
    private const val URL_RAW = "https://raw.githubusercontent.com/ivo831012/izsledvaniya/main/markers.json"
    private const val REPO = "ivo831012/izsledvaniya"
    private lateinit var file: File

    /** Version of the base in use (0 = only the built-in list) and how many markers it has. */
    var version = 0; private set
    var count = 0; private set

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "markers.json")
        if (file.exists()) runCatching { apply(JSONObject(file.readText())) }
    }

    fun parse(o: JSONObject): Pair<List<Marker>, Map<String, MarkerInfo>> {
        val a = o.getJSONArray("markers")
        val ms = ArrayList<Marker>(); val info = HashMap<String, MarkerInfo>()
        for (i in 0 until a.length()) {
            val m = a.getJSONObject(i)
            val id = m.getString("id")
            val sys = runCatching { Sys.valueOf(m.optString("sys", "OTHER")) }.getOrDefault(Sys.OTHER)
            val al = m.optJSONArray("aliases")?.let { x -> (0 until x.length()).map { x.getString(it) } } ?: emptyList()
            ms += Marker(id, m.optString("name"), sys, m.optString("unit"), al, m.optString("about"),
                refLo = if (m.has("refLo")) m.getDouble("refLo") else null, refHi = if (m.has("refHi")) m.getDouble("refHi") else null)
            if (m.has("about") || m.has("high") || m.has("low")) info[id] = MarkerInfo(m.optString("about"), m.optString("high"), m.optString("low"))
        }
        return ms to info
    }

    private fun apply(o: JSONObject) {
        val (ms, info) = parse(o)
        Markers.setRemote(ms); Info.online = info
        version = o.optInt("version"); count = ms.size
    }

    /** Downloads the base if it changed. Returns true when something new was applied. */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val c = (URL("$URL_RAW?t=${System.currentTimeMillis() / 600000}").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 15000; useCaches = false
            }
            if (c.responseCode != 200) return@runCatching false
            val text = c.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(text)
            if (o.optInt("version") == version && file.exists()) return@runCatching false
            parse(o) // validate before saving
            file.writeText(text)
            withContext(Dispatchers.Main) { apply(o) }
            true
        }.getOrDefault(false)
    }

    /** A ready GitHub issue with the unknown markers — names, units and labs only, never the values. */
    fun issueUrl(items: List<Triple<String, String, String>>): String {
        val title = if (items.size == 1) "Нов показател: ${items[0].first}" else "Нови показатели (${items.size})"
        val body = buildString {
            append("Приложението не познава тези показатели:\n\n")
            items.forEach { (name, unit, lab) -> append("- **").append(name).append("**").append(if (unit.isNotEmpty()) " ($unit)" else "").append(if (lab.isNotEmpty()) " · $lab" else "").append('\n') }
            append("\nМоля, добави ги в markers.json с описание: за какво е, какво значи висок и нисък.")
        }
        return "https://github.com/$REPO/issues/new?labels=pokazatel&title=${Uri.encode(title)}&body=${Uri.encode(body)}"
    }
}
