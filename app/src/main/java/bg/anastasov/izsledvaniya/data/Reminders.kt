package bg.anastasov.izsledvaniya.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import bg.anastasov.izsledvaniya.MainActivity
import bg.anastasov.izsledvaniya.R
import java.time.LocalDate
import kotlinx.coroutines.launch
import java.util.Calendar

/** A once-a-day check that sends "време е за изследване" reminders, even when the app is closed. */
object Reminders {
    private const val CHANNEL = "remind"

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val first = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 10); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
        }
        // Twice a day: 10:00 and 22:00 (the evening one finds results that came in during the day).
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, first.timeInMillis, AlarmManager.INTERVAL_HALF_DAY, pi)
    }

    const val ACTION_VISIT = "bg.anastasov.izsledvaniya.VISIT"

    /** Алармата за най-близкия записан час – 2 часа преди него. */
    fun scheduleVisit(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        fun pi(id: String) = PendingIntent.getBroadcast(ctx, 8, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_VISIT).putExtra("visit", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi(""))
        val now = java.time.LocalDateTime.now()
        val (v, at) = Store.visits.filter { it.booked }.mapNotNull { v -> v.at?.minusHours(2)?.let { v to it } }
            .filter { it.second.isAfter(now) }.minByOrNull { it.second } ?: return
        val ms = at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi(v.id)) }
            .onFailure { runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi(v.id)) } }
    }

    fun visitSoon(ctx: Context, id: String) {
        if (!Store.ready) Store.init(ctx)
        Store.visits.firstOrNull { it.id == id }?.let { v ->
            val who = listOf(v.kind.takeIf { it != "Преглед" }, v.specialty.ifBlank { null }, v.doctor.ifBlank { null }).filterNotNull().joinToString(" · ").ifEmpty { "Преглед" }
            val q = Questions.of(v.id).count { it.answer.isBlank() }
            notify(ctx, ("soon:" + v.id).hashCode(), "Днес в ${v.nextTime} имаш час" + person(v.profileId),
                who + (if (v.place.isNotBlank()) " (${v.place})" else "") + (if (q > 0) ". Имаш $q ${if (q == 1) "въпрос" else "въпроса"} към лекаря." else ""))
        }
        // Няколко души могат да имат час по едно и също време – следващият се планира отново.
        scheduleVisit(ctx)
    }

    private fun person(pid: String) = Store.profiles.firstOrNull { it.id == pid }?.name?.takeIf { Store.profiles.size > 1 }?.let { " · $it" } ?: ""

    /** Заглавието според това за какво е напомнянето: час при лекар, кръводаряване или изследване. */
    fun title(r: Reminder, v: Visit?, today: LocalDate): String = when {
        v != null && !v.booked -> "Запиши си час при лекар"
        v?.next != null -> when (java.time.temporal.ChronoUnit.DAYS.between(today, LocalDate.parse(v.next))) {
            0L -> "Днес имаш час"
            1L -> "Утре имаш час"
            else -> "Имаш час на ${v.next.split("-").reversed().joinToString(".")}"
        }
        r.text.contains("дариш кръв") -> "Можеш да дариш кръв"
        r.text.startsWith("Изследвай") -> "Време е за изследване"
        else -> "Напомняне"
    }

    private fun channel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Напомняния за изследвания", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    fun notify(ctx: Context, id: Int, title: String, text: String) {
        channel(ctx)
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    /** What is due today: personal reminders and "N months since the last test". */
    fun check(ctx: Context) {
        Store.init(ctx)
        runCatching { Backup.auto(ctx) }
        val today = LocalDate.now()
        var changed = false
        for (r in Store.reminders) {
            val key = "r:" + r.id
            if (!LocalDate.parse(r.date).isAfter(today) && Store.nudged[key] == null) {
                val v = Store.visits.firstOrNull { it.reminderId == r.id }
                // Старите напомняния пазят „Утре: “ в текста; денят вече е в заглавието. Минал час не се обявява.
                if (v == null || !v.booked || v.next == null || v.next >= today.toString())
                    notify(ctx, r.id.hashCode(), title(r, v, today) + person(r.profileId), r.text.removePrefix("Утре: "))
                Store.nudged[key] = today.toString(); changed = true
            }
        }
        for (p in Store.profiles) {
            if (p.remindMonths <= 0) continue
            val last = Store.testsOf(p.id).firstOrNull() ?: continue
            val due = LocalDate.parse(last.date).plusMonths(p.remindMonths.toLong())
            if (!due.isAfter(today) && Store.nudged[p.id] != last.date) {
                notify(ctx, p.id.hashCode(), "Време е за ново изследване",
                    (if (Store.profiles.size > 1) "${p.name}: " else "") + "минаха ${p.remindMonths} месеца от последното изследване (${last.lab}).")
                Store.nudged[p.id] = last.date; changed = true
            }
        }
        // Базите (показатели, МКБ, справочник за лекарства) – тихо, най-много веднъж на ден.
        val day = today.toString()
        if (Store.nudged["bases"] != day) {
            Store.nudged["bases"] = day; changed = true
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching { MarkerDb.refresh() }; runCatching { Icd.refresh() }; runCatching { bg.anastasov.izsledvaniya.apt.MedInfo.refresh(ctx) }
            }
        }
        // Показател, който се влошава 3 поредни пъти — веднъж за всяко ново изследване.
        for (p in Store.profiles) {
            val hits = runCatching { Drift.of(p.id) }.getOrDefault(emptyList()).filter { !it.old }
            for (h in hits) {
                val key = "drift:${p.id}:${h.markerId}"
                if (Store.nudged[key] == h.lastTest.id) continue
                val name = Markers.nameOf(h.markerId)
                notify(ctx, key.hashCode(), "$name се влошава 3 поредни пъти" + (if (Store.profiles.size > 1) " · ${p.name}" else ""),
                    h.values.joinToString(" → ") { Num.show(it) } + (if (h.outside) " — вече извън нормата." else " — още в нормата, но върви към края ѝ.") + " Покажи го на лекаря.")
                Store.nudged[key] = h.lastTest.id; changed = true
            }
        }
        // Контролни изследвания заради лекарствата — най-много веднъж месечно за лекарство.
        val month = today.toString().take(7)
        for (p in Store.profiles) {
            val names = (Store.medsOf(p.id).filter { it.end == null }.map { it.name } +
                runCatching { bg.anastasov.izsledvaniya.apt.AptStore.load(ctx).meds.filter { it.plan != null && it.owner == p.id }.map { it.name } }.getOrDefault(emptyList()))
                .distinctBy { it.lowercase() }
            for (n in names) {
                val due = MedWatch.due(p.id, n)
                if (due.isEmpty()) continue
                val key = "watch:${p.id}:${n.lowercase()}"
                if (Store.nudged[key] == month) continue
                notify(ctx, key.hashCode(), "Време е за контролно изследване" + (if (Store.profiles.size > 1) " · ${p.name}" else ""),
                    "Заради $n: " + due.joinToString(", ") { Markers.nameOf(it.marker) } + ".")
                Store.nudged[key] = month; changed = true
            }
        }
        // Лекарство с напомняне, което свършва до 5 дни – веднъж за опаковка.
        runCatching {
            val db = bg.anastasov.izsledvaniya.apt.AptStore.load(ctx)
            for (m in db.meds) {
                val d = RunOut.days(m) ?: continue
                if (d > 5) continue
                val key = "out:${m.id}"
                if (Store.nudged[key] == "${m.qty <= 0}") continue
                notify(ctx, key.hashCode(), if (d <= 0) "${m.name} свърши" else "${m.name} свършва след $d ${if (d == 1) "ден" else "дни"}",
                    "Купи нова опаковка или поискай рецепта. В аптечката натисни „Нова опаковка“, когато я имаш.")
                Store.nudged[key] = "${m.qty <= 0}"; changed = true
            }
        }
        if (changed) Store.save()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.MY_PACKAGE_REPLACED") {
            Reminders.schedule(ctx)
            runCatching { if (!Store.ready) Store.init(ctx); Reminders.scheduleVisit(ctx) }
        } else if (intent.action == Reminders.ACTION_VISIT) {
            Reminders.visitSoon(ctx, intent.getStringExtra("visit").orEmpty())
        } else {
            Reminders.check(ctx)
            // Waiting lab slips are checked over the network: keep the receiver alive until done.
            val pending = goAsync()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                try { kotlinx.coroutines.withTimeoutOrNull(50_000) { GLab.checkWaiting(ctx) } } finally { pending.finish() }
            }
        }
    }
}
