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
                val who = Store.profiles.firstOrNull { it.id == r.profileId }?.name ?: ""
                notify(ctx, r.id.hashCode(), "Време е за изследване" + (if (Store.profiles.size > 1) " · $who" else ""), r.text)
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
            val hits = runCatching { Drift.of(p.id) }.getOrDefault(emptyList())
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
