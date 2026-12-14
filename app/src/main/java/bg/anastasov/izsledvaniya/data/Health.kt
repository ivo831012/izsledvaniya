package bg.anastasov.izsledvaniya.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodPressureRecord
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
        HealthPermission.getReadPermission(RestingHeartRateRecord::class)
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
        return Store.addVitals(out)
    }
}
