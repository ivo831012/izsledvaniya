package bg.anastasov.izsledvaniya.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import java.time.LocalDate
import java.time.Period
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Blood pressure, weight and resting pulse from Health Connect (Mi Fitness, Samsung Health, a smart scale…). */
object Health {
    val permissions = setOf(
        HealthPermission.getReadPermission(BloodPressureRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class)
    )

    fun available(ctx: Context) = HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(ctx: Context): Set<String> =
        runCatching { HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    private fun local(i: Instant) = LocalDateTime.ofInstant(i, ZoneId.systemDefault()).truncatedTo(ChronoUnit.MINUTES).toString()

    /** Reads the last two years and returns how many new readings were added. */
    suspend fun import(ctx: Context, pid: String): Int {
        val c = HealthConnectClient.getOrCreate(ctx)
        val ok = granted(ctx)
        val range = TimeRangeFilter.after(Instant.now().minus(730, ChronoUnit.DAYS))
        val out = ArrayList<Vital>()
        if (HealthPermission.getReadPermission(BloodPressureRecord::class) in ok) runCatching {
            c.readRecords(ReadRecordsRequest(BloodPressureRecord::class, range)).records.forEach {
                out += Vital(Store.id(), pid, local(it.time), "bp", it.systolic.inMillimetersOfMercury, it.diastolic.inMillimetersOfMercury, "Health Connect")
            }
        }
        if (HealthPermission.getReadPermission(WeightRecord::class) in ok) runCatching {
            c.readRecords(ReadRecordsRequest(WeightRecord::class, range)).records.forEach {
                out += Vital(Store.id(), pid, local(it.time), "weight", Math.round(it.weight.inKilograms * 10) / 10.0, null, "Health Connect")
            }
        }
        if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in ok) runCatching {
            c.readRecords(ReadRecordsRequest(RestingHeartRateRecord::class, range)).records.forEach {
                out += Vital(Store.id(), pid, local(it.time), "pulse", it.beatsPerMinute.toDouble(), null, "Health Connect")
            }
        }
        // Daily totals for the last 6 months.
        val from = LocalDate.now().minusDays(180).atStartOfDay()
        val to = LocalDate.now().plusDays(1).atStartOfDay()
        suspend fun <T : Any> daily(perm: String, metric: androidx.health.connect.client.aggregate.AggregateMetric<T>, kind: String, value: (T) -> Double) {
            if (perm !in ok) return
            runCatching {
                c.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(metric), TimeRangeFilter.between(from, to), Period.ofDays(1))).forEach { g ->
                    g.result[metric]?.let { v -> val x = value(v); if (x > 0) out += Vital(Store.id(), pid, g.startTime.toLocalDate().toString() + "T00:00", kind, x, null, "Health Connect") }
                }
            }
        }
        daily(HealthPermission.getReadPermission(StepsRecord::class), StepsRecord.COUNT_TOTAL, "steps") { it.toDouble() }
        daily(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class), ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, "kcal") { Math.round(it.inKilocalories).toDouble() }
        daily(HealthPermission.getReadPermission(SleepSessionRecord::class), SleepSessionRecord.SLEEP_DURATION_TOTAL, "sleep") { Math.round(it.toMinutes() / 6.0) / 10.0 }
        return Store.addVitals(out)
    }
}
