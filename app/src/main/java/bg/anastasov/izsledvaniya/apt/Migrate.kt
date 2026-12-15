package bg.anastasov.izsledvaniya.apt

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

/** Еднократно пренасяне на данните от отделното приложение „Аптечка“. */
object Migrate {
    const val PKG = "bg.anastasov.aptechka"
    const val ACTION = "bg.anastasov.aptechka.EXPORT_ALL"

    fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)

    private fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    /** Чете архива от „Аптечка“ (aptechka.json + снимките) и го добавя към аптечката тук. */
    suspend fun run(ctx: Context, uri: Uri): String {
        val (json, photos) = withContext(Dispatchers.IO) {
            var text: String? = null
            val pics = HashMap<String, ByteArray>()
            runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { raw ->
                    ZipInputStream(raw).use { z ->
                        while (true) {
                            val e = z.nextEntry ?: break
                            val bytes = z.readBytes()
                            when {
                                e.name == "aptechka.json" -> text = String(bytes, Charsets.UTF_8)
                                e.name.startsWith("photos/") && !e.isDirectory -> pics[e.name.substringAfterLast('/')] = bytes
                            }
                        }
                    }
                }
            }
            text to pics
        }
        val old = json?.let { runCatching { dbOf(it) }.getOrNull() } ?: return "Не можах да прочета данните от „Аптечка“"
        return apply(ctx, old, photos)
    }

    /** Свързва хората с профилите по име (или прави нов профил) и добавя лекарствата, които още ги няма. */
    fun apply(ctx: Context, old: Db, photos: Map<String, ByteArray>): String {
        val main = bg.anastasov.izsledvaniya.data.Store
        val ids = HashMap<String, String>()
        val extras = ArrayList<Member>()
        old.members.forEach { m ->
            val p = main.profiles.firstOrNull { norm(it.name) == norm(m.name) } ?: main.addProfile(m.name)
            main.updateProfile(
                p.copy(
                    blood = p.blood.ifBlank { Fam.long(m.blood) },
                    allergies = p.allergies.ifBlank { m.allergies },
                    conditions = p.conditions.ifBlank { m.conditions },
                )
            )
            ids[m.id] = p.id
            extras += m.copy(id = p.id)
        }
        val dir = AptStore.photoDir(ctx)
        var added = 0
        AptStore.update(ctx) { d ->
            val have = d.meds.map { it.id }.toSet()
            val meds = old.meds.filter { it.id !in have }.map { m ->
                val photo = m.photo.takeIf { it.isNotEmpty() }?.substringAfterLast('/')?.let { name ->
                    photos[name]?.let { b -> runCatching { File(dir, name).apply { writeBytes(b) }.absolutePath }.getOrNull() }
                } ?: ""
                m.copy(owner = ids[m.owner] ?: "", photo = photo)
            }
            added = meds.size
            val members = d.members.map { cur -> extras.firstOrNull { it.id == cur.id }?.let { e ->
                cur.copy(
                    relation = cur.relation.ifBlank { e.relation }, age = cur.age.ifBlank { e.age },
                    doctor = cur.doctor.ifBlank { e.doctor }, doctorPhone = cur.doctorPhone.ifBlank { e.doctorPhone },
                    contact = cur.contact.ifBlank { e.contact }, contactPhone = cur.contactPhone.ifBlank { e.contactPhone },
                )
            } ?: cur } + extras.filter { e -> d.members.none { it.id == e.id } }
            val takes = (d.takes + old.takes.filter { t -> meds.any { it.id == t.med } })
            d.copy(
                meds = d.meds + meds, members = members, takes = takes,
                settings = d.settings.copy(known = old.settings.known + d.settings.known)
            )
        }
        return when (added) {
            0 -> "Всичко от „Аптечка“ вече е тук"
            1 -> "Пренесох 1 лекарство"
            else -> "Пренесох $added лекарства"
        }
    }
}
