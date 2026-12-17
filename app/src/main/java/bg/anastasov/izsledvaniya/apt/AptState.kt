package bg.anastasov.izsledvaniya.apt

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

enum class Tab(val title: String) { CABINET("Аптечка"), TAKING("Приемам"), TODAY("Днес"), MORE("Още") }

/** Екраните, които се отварят над разделите. */
sealed class Screen {
    data class Detail(val id: Long) : Screen()
    data class Edit(val med: Med, val isNew: Boolean) : Screen()
    data class Card(val id: String) : Screen()
    data class MemberEdit(val member: Member, val isNew: Boolean) : Screen()
    data class PlanEdit(val id: Long) : Screen()
}

class AppState(private val ctx: Context) {
    var db by mutableStateOf(Fam.sync(ctx, AptStore.load(ctx)))
        private set
    var tab by mutableStateOf(Tab.CABINET)
    var stack by mutableStateOf(listOf<Screen>())
    var addSheet by mutableStateOf(false)
    var busy by mutableStateOf("")
    var toast by mutableStateOf("")
    var today by mutableStateOf(LocalDate.now())
    var now by mutableStateOf(LocalDateTime.now())

    val top get() = stack.lastOrNull()
    fun open(s: Screen) { stack = stack + s }
    fun back() { stack = stack.dropLast(1) }
    fun replaceTop(s: Screen) { stack = stack.dropLast(1) + s }

    fun reload() { db = Fam.sync(ctx, AptStore.load(ctx)); tick() }
    fun tick() { today = LocalDate.now(); now = LocalDateTime.now() }

    fun change(f: (Db) -> Db) {
        db = AptStore.update(ctx, f)
        Notify.schedule(ctx)
    }

    fun med(id: Long) = db.meds.firstOrNull { it.id == id } ?: db.used.firstOrNull { it.id == id }

    /** Свърши или е изхвърлено: отива в „Използвани“ с датата – не се трие. */
    fun archive(id: Long, why: String) = change { d ->
        val m = d.meds.firstOrNull { it.id == id } ?: return@change d
        val today = java.time.LocalDate.now().toString()
        // Приемът спира днес (историята остава за изследванията).
        val plan = m.plan?.let { p -> if (p.to.isEmpty() || p.to > today) p.copy(to = today) else p }
        d.copy(meds = d.meds.filter { it.id != id }, used = listOf(m.copy(gone = System.currentTimeMillis(), goneWhy = why, plan = plan)) + d.used)
    }

    /** Обратно в аптечката. */
    fun restore(id: Long) = change { d ->
        val m = d.used.firstOrNull { it.id == id } ?: return@change d
        d.copy(used = d.used.filter { it.id != id }, meds = d.meds + m.copy(gone = 0, goneWhy = ""))
    }

    /** Нова опаковка от същото: ново id, без срок и брой; разписанието минава на новата. */
    fun newPack(m: Med): Med = m.copy(
        id = System.currentTimeMillis(), expY = 0, expM = 0, qty = -1, opened = 0, added = System.currentTimeMillis(),
        gone = 0, goneWhy = "", plan = m.plan?.copy(to = "")
    )
    fun member(id: String) = db.members.firstOrNull { it.id == id }

    fun saveMed(m: Med) {
        if (m.gone > 0) { change { d -> d.copy(used = d.used.map { if (it.id == m.id) m else it }) }; return }
        change { d ->
            val known = if (m.gtin.isNotEmpty() && m.name.isNotBlank()) d.settings.known + (m.gtin to m.name) else d.settings.known
            val isNew = d.meds.none { it.id == m.id }
            // Нова опаковка с разписание: напомнянията минават на нея, старата спира да напомня.
            val others = if (isNew && m.plan != null) d.meds.map { if (it.plan != null && it.name.equals(m.name, true)) it.copy(plan = null) else it } else d.meds
            val list = if (!isNew) others.map { if (it.id == m.id) m else it } else others + m
            // нов срок → пак може да напомни
            d.copy(meds = list, settings = d.settings.copy(known = known, notified = d.settings.notified - m.id))
        }
    }

    /** Маха лекарството с „Върни“ за 6 секунди; снимката се трие чак след това. */
    fun deleteMed(id: Long) {
        val m = med(id) ?: return
        val takes = db.takes.filter { it.med == id }
        val wasUsed = db.used.any { it.id == id }
        change { d -> d.copy(meds = d.meds.filter { it.id != id }, used = d.used.filter { it.id != id }, takes = d.takes.filter { it.med != id }) }
        bg.anastasov.izsledvaniya.ui.Ui.deleted("${m.name} е изтрито", {
            change { d -> if (d.meds.any { it.id == id } || d.used.any { it.id == id }) d
                else if (wasUsed) d.copy(used = listOf(m) + d.used, takes = d.takes + takes) else d.copy(meds = d.meds + m, takes = d.takes + takes) }
        }) { m.photo.takeIf { it.isNotEmpty() }?.let { runCatching { java.io.File(it).delete() } } }
    }

    /** Записва човека и в профила му в „Изследвания“ (нов човек = нов профил). */
    fun saveMember(m: Member) {
        val saved = Fam.toProfile(m)
        change { d -> d.copy(members = if (d.members.any { it.id == m.id }) d.members.map { if (it.id == m.id) saved else it } else d.members + saved) }
    }

    fun take(med: Long, slot: Long, skipped: Boolean = false) {
        change { Logic.take(it, med, slot, skipped) }
        Notify.cancel(ctx, slot)
    }

    fun undoTake(med: Long, slot: Long) = change { d ->
        val t = Slots.taken(d, med, slot) ?: return@change d
        d.copy(
            takes = d.takes - t,
            meds = if (t.skipped) d.meds else d.meds.map { if (it.id == med && it.qty >= 0) it.copy(qty = it.qty + (it.plan?.amount ?: 1)) else it }
        )
    }

    fun settings(f: (Settings) -> Settings) = change { it.copy(settings = f(it.settings)) }

    fun say(text: String) { toast = text }

    fun wipe() {
        AptStore.photoDir(ctx).listFiles()?.forEach { it.delete() }
        change { Db(settings = it.settings.copy(notified = emptyMap())) }
    }
}

val LocalApp = staticCompositionLocalOf<AppState> { error("no app") }

/** Хората в аптечката са профилите от „Изследвания“; тук се пазят само допълнителните им данни (лекар, кого да се търси…). */
object Fam {
    private val Main get() = bg.anastasov.izsledvaniya.data.Store

    /** Прави списъка с хора да съвпада с профилите. */
    fun sync(ctx: Context, d: Db): Db {
        val profiles = runCatching { Main.profiles.toList() }.getOrDefault(emptyList())
        if (profiles.isEmpty()) return d
        val members = profiles.mapIndexed { i, p ->
            val e = d.members.firstOrNull { it.id == p.id }
            Member(
                p.id, p.name, e?.relation ?: "", e?.age?.takeIf { it.isNotBlank() } ?: p.age?.let { "$it г." } ?: "",
                short(p.blood), p.allergies, p.conditions,
                e?.doctor ?: "", e?.doctorPhone ?: "", e?.contact ?: "", e?.contactPhone ?: "", e?.color ?: i
            )
        }
        val ids = members.map { it.id }.toSet()
        val meds = d.meds.map { if (it.owner.isNotEmpty() && it.owner !in ids) it.copy(owner = "") else it }
        val n = d.copy(members = members, meds = meds)
        if (n != d) AptStore.save(ctx, n)
        return n
    }

    /** „A Rh+“ (профил) ↔ „A+“ (аптечка). */
    fun short(b: String): String {
        val g = b.substringBefore(" ").trim(); val rh = b.substringAfter("Rh", "").trim()
        return if (g.isEmpty()) "" else g + rh.replace("-", "−")
    }

    fun long(b: String): String {
        val t = b.trim(); if (t.isEmpty()) return ""
        val sign = t.lastOrNull()?.takeIf { it == '+' || it == '−' || it == '-' }
        val g = if (sign != null) t.dropLast(1) else t
        return if (sign == null) g else "$g Rh" + (if (sign == '+') "+" else "−")
    }

    /** Записва името, кръвта, алергиите и заболяванията в профила; връща човека с id-то на профила. */
    fun toProfile(m: Member): Member {
        val p = Main.profiles.firstOrNull { it.id == m.id } ?: Main.addProfile(m.name)
        Main.updateProfile(p.copy(name = m.name.trim(), blood = long(m.blood), allergies = m.allergies, conditions = m.conditions))
        return m.copy(id = p.id)
    }
}
