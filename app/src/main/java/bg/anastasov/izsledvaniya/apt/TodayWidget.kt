package bg.anastasov.izsledvaniya.apt

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import bg.anastasov.izsledvaniya.R
import java.time.LocalDate
import java.time.LocalDateTime

/** Уиджет „Днес“: следващите дози с бутон „Изпих го“ и следващият преглед. */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = draw(ctx, mgr, ids)

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == ACTION_TAKE) {
            val med = intent.getLongExtra("med", 0); val slot = intent.getLongExtra("slot", 0)
            if (med != 0L && slot != 0L) {
                AptStore.update(ctx) { Logic.take(it, med, slot) }
                Notify.cancel(ctx, slot)
                Notify.schedule(ctx)
            }
            refresh(ctx)
            return
        }
        super.onReceive(ctx, intent)
    }

    companion object {
        const val ACTION_TAKE = "bg.anastasov.izsledvaniya.WIDGET_TAKE"
        private val rows = listOf(
            intArrayOf(R.id.row1, R.id.time1, R.id.name1, R.id.take1),
            intArrayOf(R.id.row2, R.id.time2, R.id.name2, R.id.take2),
            intArrayOf(R.id.row3, R.id.time3, R.id.name3, R.id.take3),
        )

        fun refresh(ctx: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))
                if (ids.isNotEmpty()) draw(ctx, mgr, ids)
            }
        }

        private fun draw(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            val db = AptStore.load(ctx)
            val today = LocalDate.now()
            val doses = Slots.day(db, today)
            val left = doses.filter { Slots.taken(db, it.med.id, it.slot) == null }
            // Пропуснатите от последния час и следващите.
            val now = Slots.of(LocalDateTime.now())
            val shown = left.filter { it.slot >= now - 60 }.ifEmpty { left }.take(3)

            val v = RemoteViews(ctx.packageName, R.layout.widget_today)
            v.setTextViewText(R.id.title, "Днес")
            v.setTextViewText(R.id.count, if (doses.isEmpty()) "" else "${doses.count { d -> Slots.taken(db, d.med.id, d.slot)?.skipped == false }} от ${doses.size} изпити")
            v.setViewVisibility(R.id.empty, if (shown.isEmpty()) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.empty, if (doses.isEmpty()) "Няма лекарства с напомняне" else "Всичко за днес е отбелязано ✓")
            rows.forEachIndexed { i, r ->
                val d = shown.getOrNull(i)
                if (d == null) { v.setViewVisibility(r[0], View.GONE); return@forEachIndexed }
                v.setViewVisibility(r[0], View.VISIBLE)
                val t = Slots.time(d.slot)
                v.setTextViewText(r[1], "%d:%02d".format(t.hour, t.minute))
                val who = d.med.owner.takeIf { it.isNotEmpty() }?.let { o -> db.members.firstOrNull { it.id == o }?.name }
                v.setTextViewText(r[2], d.med.name + (if (d.amount > 1) " ×${d.amount}" else "") + (who?.let { " · $it" } ?: ""))
                val take = Intent(ctx, TodayWidget::class.java).setAction(ACTION_TAKE).putExtra("med", d.med.id).putExtra("slot", d.slot)
                v.setOnClickPendingIntent(r[3], PendingIntent.getBroadcast(ctx, (d.med.id + d.slot).toInt(), take, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            // Следващият преглед в следващите 30 дни.
            val visit = runCatching {
                val main = bg.anastasov.izsledvaniya.data.Store
                if (!main.ready) main.init(ctx)
                val t = today.toString(); val end = today.plusDays(30).toString()
                main.visits.filter { it.next != null && it.next >= t && it.next <= end }.minByOrNull { it.next!! }
            }.getOrNull()
            if (visit != null) {
                val d = visit.next!!.split("-").reversed().joinToString(".")
                v.setViewVisibility(R.id.visit, View.VISIBLE)
                v.setTextViewText(R.id.visit, "Преглед $d" + (if (visit.nextTime.isNotEmpty()) " в ${visit.nextTime}" else "") + " · " + listOf(visit.specialty, visit.doctor).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { visit.kind })
            } else v.setViewVisibility(R.id.visit, View.GONE)

            val open = Intent(ctx, bg.anastasov.izsledvaniya.MainActivity::class.java).putExtra("apt", "today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 31, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            mgr.updateAppWidget(ids, v)
        }
    }
}
