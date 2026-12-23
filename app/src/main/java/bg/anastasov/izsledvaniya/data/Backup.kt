package bg.anastasov.izsledvaniya.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The whole app in one .zip: data.json plus every photo and file kept with the visits.
 * An old .json backup is still accepted.
 */
object Backup {
    fun fileName(pass: String = "") = "izsledvaniya-${LocalDate.now()}." + if (pass.isEmpty()) "zip" else "izs"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("backup", Context.MODE_PRIVATE)
    /** Паролата стои само на телефона (нужна е за седмичното копие) и не влиза в самото копие. */
    fun password(ctx: Context): String = prefs(ctx).getString("pass", "").orEmpty()
    fun setPassword(ctx: Context, p: String) { prefs(ctx).edit().putString("pass", p).apply() }

    /** Дали избраният файл е копие с парола. */
    fun isLocked(open: () -> InputStream?): Boolean = open()?.use { s ->
        val head = ByteArray(Crypt.headSize); var n = 0
        while (n < head.size) { val k = s.read(head, n, head.size - n); if (k < 0) break; n += k }
        n == head.size && Crypt.isOurs(head)
    } ?: false

    fun write(ctx: Context, out: OutputStream, pass: String = "") {
        ZipOutputStream((if (pass.isEmpty()) out else Crypt.encrypt(out.buffered(), pass)).buffered()).use { z ->
            z.putNextEntry(ZipEntry("data.json")); z.write(Store.exportText().toByteArray()); z.closeEntry()
            val root = File(ctx.filesDir, "visits")
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                z.putNextEntry(ZipEntry("visits/" + f.relativeTo(root).path.replace(File.separatorChar, '/')))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
            // Аптечката: лекарствата и снимките на кутиите.
            File(ctx.filesDir, "aptechka.json").takeIf { it.exists() }?.let { f ->
                z.putNextEntry(ZipEntry("aptechka.json")); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
            File(ctx.filesDir, "apt_photos").listFiles()?.filter { it.isFile }?.forEach { f ->
                z.putNextEntry(ZipEntry("apt_photos/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
    }

    /** Restores a .zip, a locked copy or an old .json. Returns false if it is not one of ours; throws [Crypt.WrongPassword]. */
    fun read(ctx: Context, pass: String = "", source: () -> InputStream?): Boolean {
        val open: () -> InputStream? = if (isLocked(source)) ({ source()?.let { Crypt.decrypt(it.buffered(), pass) } }) else source
        val head = open()?.use { s -> ByteArray(2).also { s.read(it) } } ?: return false
        if (!(head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte())) {
            val text = open()?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return false
            return Store.importText(text)
        }
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try { return readZip(ctx, tmp, open) } finally { tmp.deleteRecursively() }
    }

    private fun readZip(ctx: Context, tmp: File, open: () -> InputStream?): Boolean {
        var json: String? = null
        open()?.use { s ->
            ZipInputStream(s.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name.replace('\\', '/')
                    if (name.contains("..")) continue
                    if (name == "data.json") json = z.readBytes().toString(Charsets.UTF_8)
                    else if ((name == "aptechka.json" || name.startsWith("visits/") || name.startsWith("apt_photos/")) && !e.isDirectory) {
                        val f = File(tmp, name); f.parentFile?.mkdirs()
                        f.outputStream().use { z.copyTo(it) }
                    }
                }
            }
        }
        val text = json ?: return false
        if (!Store.importText(text)) return false
        // Files go back in place, and every visit points at its own copy on this phone.
        val root = File(ctx.filesDir, "visits")
        File(tmp, "visits").takeIf { it.exists() }?.let { src -> root.deleteRecursively(); src.copyRecursively(root, overwrite = true) }
        // Аптечката: снимките отиват на място и лекарствата сочат към тях.
        val photos = File(ctx.filesDir, "apt_photos")
        File(tmp, "apt_photos").takeIf { it.exists() }?.let { src -> photos.deleteRecursively(); src.copyRecursively(photos, overwrite = true) }
        File(tmp, "aptechka.json").takeIf { it.exists() }?.let { f ->
            runCatching {
                val db = bg.anastasov.izsledvaniya.apt.dbOf(f.readText())
                val fixed = db.copy(meds = db.meds.map { m -> if (m.photo.isEmpty()) m else m.copy(photo = File(photos, m.photo.substringAfterLast('/')).absolutePath) })
                bg.anastasov.izsledvaniya.apt.AptStore.save(ctx, fixed)
            }
        }
        Store.visits.replaceAll { v -> v.copy(files = v.files.map { a -> a.copy(path = File(root, "${v.id}/${a.name}").absolutePath) }) }
        Store.save()
        return true
    }

    /** Weekly copy into the chosen folder (checked by the daily alarm). Keeps the last 4. */
    fun auto(ctx: Context) {
        if (Store.backupDir.isEmpty()) return
        val last = Store.backupLast.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) }
        if (last != null && last.plusDays(7).isAfter(LocalDate.now())) return
        runCatching {
            val dir = DocumentFile.fromTreeUri(ctx, Uri.parse(Store.backupDir)) ?: return
            val pass = password(ctx)
            val f = dir.createFile("application/octet-stream", fileName(pass)) ?: return
            ctx.contentResolver.openOutputStream(f.uri)?.use { write(ctx, it, pass) }
            dir.listFiles().filter { it.name?.startsWith("izsledvaniya-") == true }.sortedByDescending { it.name }.drop(4).forEach { it.delete() }
            Store.backupLast = LocalDate.now().toString(); Store.save()
        }
    }
}
