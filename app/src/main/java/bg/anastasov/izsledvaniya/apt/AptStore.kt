package bg.anastasov.izsledvaniya.apt

import android.content.Context
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Всички данни стоят в един JSON файл на телефона. */
object AptStore {
    private val lock = Any()
    private fun file(ctx: Context) = File(ctx.filesDir, "aptechka.json")

    fun load(ctx: Context): Db = synchronized(lock) {
        val f = file(ctx)
        val bak = File(f.parentFile, "aptechka.bak.json")
        if (!f.exists()) return@synchronized Db()
        runCatching { dbOf(f.readText()) }.getOrNull()?.let { db ->
            if (!bak.exists() || System.currentTimeMillis() - bak.lastModified() > 20 * 3600_000L) runCatching { f.copyTo(bak, overwrite = true) }
            return@synchronized db
        }
        // Повреден файл: пази се отделно и се връща последното добро копие – никога празна аптечка върху старата.
        runCatching { f.copyTo(File(f.parentFile, "povreden-${System.currentTimeMillis()}-${f.name}"), overwrite = true) }
        val old = runCatching { dbOf(bak.readText()) }.getOrNull()
        bg.anastasov.izsledvaniya.data.Store.notice = if (old != null) "Файлът на аптечката беше повреден. Върнах последното добро копие – провери лекарствата и часовете."
            else "Файлът на аптечката е повреден и не се отваря. Запазих го на телефона. Ако имаш резервно копие, върни го от Настройки."
        val db = old ?: Db()
        save(ctx, db)
        db
    }

    fun save(ctx: Context, db: Db) = synchronized(lock) {
        val f = file(ctx)
        val tmp = File(f.parentFile, f.name + ".tmp")
        java.io.FileOutputStream(tmp).use { it.write(db.json().toByteArray()); it.flush(); it.fd.sync() }
        tmp.renameTo(f)
        TodayWidget.refresh(ctx)
    }

    fun update(ctx: Context, change: (Db) -> Db): Db = synchronized(lock) {
        val n = change(load(ctx)); save(ctx, n); n
    }

    fun photoDir(ctx: Context) = File(ctx.filesDir, "apt_photos").apply { mkdirs() }
}

/** Минути от епохата ↔ дата и час. */
object Slots {
    private val z get() = ZoneId.systemDefault()
    fun of(t: LocalDateTime): Long = t.atZone(z).toEpochSecond() / 60
    fun time(slot: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(slot * 60), z)
    fun ms(slot: Long) = slot * 60_000

    /** Всички дози за деня. */
    fun day(db: Db, d: LocalDate): List<Dose> = db.meds.flatMap { m ->
        val p = m.plan ?: return@flatMap emptyList()
        if (!p.on(d)) emptyList() else p.times.map { t -> Dose(m, of(d.atStartOfDay().plusMinutes(t.toLong())), p.amount) }
    }.sortedBy { it.slot }

    fun taken(db: Db, med: Long, slot: Long) = db.takes.firstOrNull { it.med == med && it.slot == slot }

    /** Следващата минута с поне една неизпита доза след [after]. */
    fun next(db: Db, after: LocalDateTime): Long? {
        val a = of(after)
        for (k in 0..8) {
            val d = after.toLocalDate().plusDays(k.toLong())
            val s = day(db, d).firstOrNull { it.slot > a && taken(db, it.med.id, it.slot) == null }
            if (s != null) return s.slot
        }
        return null
    }

    fun hm(min: Int) = "%d:%02d".format(min / 60, min % 60)
    fun partOfDay(min: Int) = when (min / 60) { in 4..10 -> "сутрин"; in 11..13 -> "на обяд"; in 14..17 -> "следобед"; else -> "вечер" }
}

data class Dose(val med: Med, val slot: Long, val amount: Int)

object Logic {
    /** Записва изпита доза и намалява количеството. */
    fun take(db: Db, med: Long, slot: Long, skipped: Boolean = false): Db {
        if (Slots.taken(db, med, slot) != null) return db
        val cut = System.currentTimeMillis() - 90L * 86_400_000
        val takes = (db.takes + Take(med, slot, System.currentTimeMillis(), skipped)).filter { it.at > cut }
        val meds = if (skipped) db.meds else db.meds.map {
            if (it.id == med && it.qty > 0) it.copy(qty = maxOf(0, it.qty - (it.plan?.amount ?: 1))) else it
        }
        return db.copy(meds = meds, takes = takes)
    }

    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 4 }

    /** Хората, които са алергични към това лекарство (по име). */
    fun allergic(db: Db, name: String): List<Member> {
        val n = words(name)
        if (n.isEmpty()) return emptyList()
        return db.members.filter { m ->
            bg.anastasov.izsledvaniya.data.Allergy.group(m.allergies, name) != null || m.allergies.split(Regex("[,;·\\n]+")).map { it.trim().lowercase() }.filter { it.length >= 4 }.any { a ->
                n.any { w -> w.startsWith(a.take(5)) || a.startsWith(w.take(5)) }
            }
        }
    }

    /** „Мария е алергична…“ с причината: името или групата му. */
    fun allergyText(db: Db, name: String): String? {
        val who = allergic(db, name).ifEmpty { return null }
        val g = who.firstNotNullOfOrNull { bg.anastasov.izsledvaniya.data.Allergy.group(it.allergies, name) }
        return "Внимание, алергия: ${who.joinToString(", ") { it.name }}. " +
            (if (g != null) "Това лекарство е от групата на $g." else "Записана е алергия към това лекарство.") + " Не го давай, преди да питаш лекар или фармацевт."
    }

    /** По-слаба връзка: пеницилини ↔ цефалоспорини. */
    fun allergyHint(db: Db, name: String): String? = db.members.filter { bg.anastasov.izsledvaniya.data.Allergy.cross(it.allergies, name) }.takeIf { it.isNotEmpty() }?.let { l ->
        "${l.joinToString(", ") { it.name }}: при алергия към пеницилини или цефалоспорини понякога има реакция и към другата група. Питай лекаря."
    }

    /** Друго лекарство със същото име (първата дума). */
    fun duplicate(db: Db, name: String, except: Long): Med? {
        val first = words(name).firstOrNull() ?: return null
        return db.meds.filter { it.id != except && words(it.name).firstOrNull() == first }.minByOrNull { it.expEnd() ?: LocalDate.MAX }
    }

    fun ownerName(db: Db, id: String) = db.members.firstOrNull { it.id == id }?.name ?: "Общо"

    fun leftText(m: Med, today: LocalDate = LocalDate.now()): String {
        val d = m.daysLeft(today) ?: return ""
        return when {
            d < 0 -> "изтекло"
            d < 14 -> "$d дни"
            d <= 60 -> "${(d + 3) / 7} седм."
            d < 365 -> "${d / 30} мес."
            else -> "${d / 365} г."
        }
    }

    fun qtyText(m: Med) = if (m.qty < 0) "" else "${m.qty} ${m.form.unit}"

    /** Кратък текст на лекарствата, които човек пие постоянно. */
    fun constant(db: Db, member: String): List<String> = db.meds.filter { it.owner == member && it.plan != null }.map { m ->
        val times = m.plan!!.times.sorted().joinToString(", ") { Slots.partOfDay(it) }.ifEmpty { "по нужда" }
        "${m.name} · $times"
    }
}
