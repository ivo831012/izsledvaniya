package bg.anastasov.izsledvaniya.apt

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import bg.anastasov.izsledvaniya.R
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime

object Notify {
    const val CH_DOSE = "dose"
    const val CH_EXP = "expiry"
    const val ACTION_DOSE = "bg.anastasov.izsledvaniya.DOSE"
    const val ACTION_TAKE = "bg.anastasov.izsledvaniya.TAKE"
    const val ACTION_SNOOZE = "bg.anastasov.izsledvaniya.SNOOZE"
    private const val RC_NEXT = 1
    const val ACTION_SKIP = "bg.anastasov.izsledvaniya.SKIP"
    /** Колко пъти звъни отново, ако никой не отбележи дозата. */
    const val MAX_AGAIN = 3
    private const val RC_EXP = 3

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_DOSE, "Време за лекарство", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Напомняне за прием по часовете, които си задал"
            enableVibration(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_EXP, "Срокове", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Лекарства, които изтичат скоро или са изтекли"
        })
    }

    private fun bc(ctx: Context, rc: Int, action: String, fill: Intent.() -> Unit = {}): PendingIntent =
        PendingIntent.getBroadcast(ctx, rc, Intent(ctx, DoseReceiver::class.java).setAction(action).apply(fill),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Планира следващото напомняне за прием и проверката на сроковете. */
    fun schedule(ctx: Context) {
        val db = AptStore.load(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(bc(ctx, RC_NEXT, ACTION_DOSE))
        Slots.next(db, LocalDateTime.now())?.let { slot ->
            val show = PendingIntent.getActivity(ctx, 10, Intent(ctx, bg.anastasov.izsledvaniya.MainActivity::class.java).putExtra("apt", "today"), PendingIntent.FLAG_IMMUTABLE)
            runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(Slots.ms(slot), show), bc(ctx, RC_NEXT, ACTION_DOSE) { putExtra("slot", slot) }) }
        }
        val exp = PendingIntent.getBroadcast(ctx, RC_EXP, Intent(ctx, ExpiryReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(exp)
        if (db.settings.expiryAlerts) {
            var t = LocalDate.now().atTime(db.settings.alertHour, 0)
            if (!t.isAfter(LocalDateTime.now())) t = t.plusDays(1)
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, Slots.ms(Slots.of(t)), exp) }
        }
    }

    /** Отделна аларма за всеки час по разписание, за да не си пречат две близки дози. */
    private fun rcAgain(slot: Long) = 10_000 + (slot % 20_000).toInt()

    private fun again(ctx: Context, slot: Long, meds: LongArray, minutes: Int, n: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        val show = PendingIntent.getActivity(ctx, 11, Intent(ctx, bg.anastasov.izsledvaniya.MainActivity::class.java).putExtra("apt", "today"), PendingIntent.FLAG_IMMUTABLE)
        runCatching {
            ctx.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at, show),
                bc(ctx, rcAgain(slot), ACTION_DOSE) { putExtra("slot", slot); putExtra("meds", meds); putExtra("again", n) })
        }
    }

    /** Спира повторното звънене, щом всички дози за този час са отбелязани. */
    fun settle(ctx: Context, slot: Long) {
        val db = AptStore.load(ctx)
        val left = Slots.day(db, Slots.time(slot).toLocalDate()).any { it.slot == slot && Slots.taken(db, it.med.id, slot) == null }
        if (!left) { cancel(ctx, slot); runCatching { ctx.getSystemService(AlarmManager::class.java).cancel(bc(ctx, rcAgain(slot), ACTION_DOSE)) } }
    }

    fun snooze(ctx: Context, slot: Long, meds: LongArray, minutes: Int = 15) {
        again(ctx, slot, meds, minutes, 0)
        cancel(ctx, slot)
    }

    fun cancel(ctx: Context, slot: Long) = runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(slot.toInt()) }

    /** Показва напомнянето: известие + екран на цял екран. */
    fun ring(ctx: Context, slot: Long, only: LongArray?, n: Int = 0) {
        channels(ctx)
        val db = AptStore.load(ctx)
        val doses = Slots.day(db, Slots.time(slot).toLocalDate())
            .filter { it.slot == slot && Slots.taken(db, it.med.id, slot) == null && (only == null || it.med.id in only) }
        if (doses.isEmpty()) return
        val ids = doses.map { it.med.id }.toLongArray()
        val every = db.settings.repeat
        if (every > 0 && n < MAX_AGAIN) again(ctx, slot, ids, every, n + 1)
        val full = PendingIntent.getActivity(ctx, slot.toInt(),
            Intent(ctx, DoseActivity::class.java).putExtra("slot", slot).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val names = doses.joinToString(", ") { it.med.name }
        val who = doses.map { it.med.owner }.distinct().singleOrNull()?.takeIf { it.isNotEmpty() }?.let { Logic.ownerName(db, it) }
        val n = Notification.Builder(ctx, CH_DOSE).setSmallIcon(R.drawable.ic_notif)
            .setContentTitle((if (n > 0) "Още не си отбелязал лекарството" else "Време за лекарство") + (who?.let { " · $it" } ?: ""))
            .setContentText(names)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(full).setFullScreenIntent(full, true)
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Изпих го", bc(ctx, 100 + slot.toInt() % 1000, ACTION_TAKE) { putExtra("slot", slot); putExtra("meds", ids) }).build())
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "След 15 мин", bc(ctx, 2000 + slot.toInt() % 1000, ACTION_SNOOZE) { putExtra("slot", slot); putExtra("meds", ids) }).build())
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Пропускам", bc(ctx, 4000 + slot.toInt() % 1000, ACTION_SKIP) { putExtra("slot", slot); putExtra("meds", ids) }).build())
            .setAutoCancel(true)
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(slot.toInt(), n) }
    }

    fun takeAll(ctx: Context, slot: Long, meds: LongArray, skipped: Boolean = false) {
        AptStore.update(ctx) { db -> meds.fold(db) { d, m -> Logic.take(d, m, slot, skipped) } }
        cancel(ctx, slot); settle(ctx, slot)
        schedule(ctx)
    }

    /** Проверява сроковете и казва веднъж за всяко лекарство: месец преди и когато изтече. */
    fun checkExpiry(ctx: Context) {
        channels(ctx)
        val db = AptStore.load(ctx)
        if (!db.settings.expiryAlerts) return
        val notified = db.settings.notified.toMutableMap()
        val expired = mutableListOf<Med>(); val soon = mutableListOf<Med>()
        for (m in db.meds) {
            val d = m.daysLeft() ?: continue
            val stage = when { d < 0 -> 2; d <= 30 -> 1; else -> 0 }
            if (stage > (notified[m.id] ?: 0)) {
                if (stage == 2) expired += m else soon += m
                notified[m.id] = stage
            }
        }
        if (expired.isEmpty() && soon.isEmpty()) return
        val open = PendingIntent.getActivity(ctx, 12, Intent(ctx, bg.anastasov.izsledvaniya.MainActivity::class.java).putExtra("apt", "cabinet"), PendingIntent.FLAG_IMMUTABLE)
        val title = when {
            expired.isNotEmpty() && soon.isNotEmpty() -> "Изтекли и изтичащи лекарства"
            expired.isNotEmpty() -> if (expired.size == 1) "Изтече: ${expired[0].name}" else "Изтекоха ${expired.size} лекарства"
            else -> if (soon.size == 1) "Изтича до месец: ${soon[0].name}" else "${soon.size} лекарства изтичат до месец"
        }
        val text = (expired + soon).joinToString(", ") { "${it.name} (${it.expText})" }
        val n = Notification.Builder(ctx, CH_EXP).setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(777, n) }
        AptStore.update(ctx) { it.copy(settings = it.settings.copy(notified = notified)) }
    }
}

class DoseReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val slot = intent.getLongExtra("slot", 0)
        val meds = intent.getLongArrayExtra("meds")
        when (intent.action) {
            Notify.ACTION_DOSE -> { if (slot > 0) Notify.ring(ctx, slot, meds, intent.getIntExtra("again", 0)); Notify.schedule(ctx) }
            Notify.ACTION_TAKE -> if (slot > 0 && meds != null) Notify.takeAll(ctx, slot, meds)
            Notify.ACTION_SKIP -> if (slot > 0 && meds != null) Notify.takeAll(ctx, slot, meds, skipped = true)
            Notify.ACTION_SNOOZE -> if (slot > 0 && meds != null) Notify.snooze(ctx, slot, meds)
        }
    }
}

class ExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Notify.checkExpiry(ctx)
        Notify.schedule(ctx)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = Notify.schedule(ctx)
}
