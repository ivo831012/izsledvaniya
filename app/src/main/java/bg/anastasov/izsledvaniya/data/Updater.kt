package bg.anastasov.izsledvaniya.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class UpdateInfo(val version: String, val build: Int, val notes: String, val apkUrl: String, val size: Long)

/** Checks the public GitHub releases of the app and installs a newer APK. */
object Updater {
    private const val REPO = "ivo831012/izsledvaniya"

    fun currentBuild(ctx: Context): Int = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }.getOrDefault(0)

    suspend fun check(ctx: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "Izsledvaniya-Android")
            if (c.responseCode != 200) return@runCatching null
            val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            c.disconnect()
            val tag = o.getString("tag_name").removePrefix("v")
            val build = tag.substringAfterLast('.').toIntOrNull() ?: return@runCatching null
            val assets = o.getJSONArray("assets")
            var url = ""; var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); size = a.optLong("size") }
            }
            if (url.isEmpty() || build <= currentBuild(ctx)) null
            else UpdateInfo(tag, build, o.optString("body"), url, size)
        }.getOrNull()
    }

    /** Downloads the APK, reporting progress 0..1. Returns the file or null. */
    suspend fun download(ctx: Context, info: UpdateInfo, progress: (Float) -> Unit): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val f = File(dir, "Izsledvaniya-${info.version}.apk")
            var c = URL(info.apkUrl).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Izsledvaniya-Android")
            var redirects = 0
            while (c.responseCode in 300..399 && redirects < 5) {
                val loc = c.getHeaderField("Location"); c.disconnect()
                c = URL(loc).openConnection() as HttpURLConnection; redirects++
            }
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.size
            c.inputStream.use { inp ->
                f.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L; var n: Int
                    while (inp.read(buf).also { n = it } > 0) {
                        out.write(buf, 0, n); done += n
                        if (total > 0) withContext(Dispatchers.Main) { progress((done.toFloat() / total).coerceIn(0f, 1f)) }
                    }
                }
            }
            c.disconnect()
            f
        }.getOrNull()
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
