package dev.xrob0t.base.core.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.xrob0t.base.core.health.di.HealthIoDispatcher
import dev.xrob0t.base.core.model.BodyDay
import dev.xrob0t.base.core.model.DataError
import dev.xrob0t.base.core.model.DataResult
import dev.xrob0t.base.core.observability.Telemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import javax.inject.Inject
import kotlin.reflect.KClass

/**
 * [BodySource] on Health Connect.
 *
 * Reads only, and only while the screen asking is in front: Health Connect
 * refuses background reads without a further permission this app does not ask
 * for, because nothing here needs to run when nobody is looking.
 */
internal class HealthConnectBodySource @Inject constructor(
    @ApplicationContext private val context: Context,
    @HealthIoDispatcher private val io: CoroutineDispatcher,
    private val telemetry: Telemetry,
) : BodySource {
    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    override fun availability(): BodyAvailability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> BodyAvailability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> BodyAvailability.NEEDS_UPDATE
        else -> BodyAvailability.UNAVAILABLE
    }

    /** Falls back to the plain read permissions if the provider cannot say what it supports. */
    override suspend fun permissionsToRequest(): Set<String> = guarded(OP_FEATURES, { READ }) {
        val history = client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)
        READ + if (history == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) setOf(HISTORY) else emptySet()
    }

    /** Not connected, rather than a crash, when the provider cannot answer: the screen offers to connect. */
    override suspend fun isConnected(): Boolean = guarded(OP_GRANTED, { false }) {
        client.permissionController.getGrantedPermissions().any { it in READ }
    }

    /** A revoked permission mid-read lands in the failure too; the screen asks again. */
    override suspend fun read(from: LocalDate, until: LocalDate, zone: ZoneId): DataResult<List<BodyDay>> {
        require(from < until) { "A read covers at least one day." }
        return guarded(OP_READ, { DataResult.Failure(DataError.Unexpected(it)) }) {
            DataResult.Success(daysBetween(from, until, zone))
        }
    }

    /** The provider's failures reported and turned into [fallback]; cancellation passed on, as it must be. */
    private suspend fun <T> guarded(operation: String, fallback: (Exception) -> T, block: suspend () -> T): T =
        withContext(io) {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (@Suppress("TooGenericExceptionCaught") unexpected: Exception) {
                telemetry.reportFailure(operation, unexpected)
                fallback(unexpected)
            }
        }

    /** Each measure only when its permission is granted: someone who logs no food can still see weight and sleep. */
    private suspend fun daysBetween(from: LocalDate, until: LocalDate, zone: ZoneId): List<BodyDay> {
        val granted = client.permissionController.getGrantedPermissions()
        val start = from.atStartOfDay(zone).toInstant()
        val end = until.atStartOfDay(zone).toInstant()
        val weights = if (WEIGHT in granted) dailyWeight(start, end, zone) else emptyMap()
        val energy = if (NUTRITION in granted) dailyEnergy(from, until) else emptyMap()
        val sleep = if (SLEEP in granted) nightlySleep(start, end, zone) else emptyMap()

        return (weights.keys + energy.keys + sleep.keys).sorted().map { date ->
            BodyDay(date, weights[date], energy[date], sleep[date])
        }
    }

    private suspend fun dailyWeight(start: Instant, end: Instant, zone: ZoneId): Map<LocalDate, Double> =
        lastWeightByDay(records(WeightRecord::class, start, end).map { WeighIn(it.time, it.weight.inKilograms) }, zone)

    private suspend fun nightlySleep(start: Instant, end: Instant, zone: ZoneId): Map<LocalDate, Double> =
        asleepHoursByDay(records(SleepSessionRecord::class, start, end).mapNotNull { it.toNight() }, zone)

    /** Kilocalories per local day, summed by Health Connect so overlapping sources are deduplicated. */
    private suspend fun dailyEnergy(from: LocalDate, until: LocalDate): Map<LocalDate, Double> = client
        .aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(NutritionRecord.ENERGY_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(from.atStartOfDay(), until.atStartOfDay()),
                timeRangeSlicer = Period.ofDays(1),
            ),
        )
        .mapNotNull { day ->
            day.result[NutritionRecord.ENERGY_TOTAL]?.let { day.startTime.toLocalDate() to it.inKilocalories }
        }
        .filter { (_, kcal) -> kcal > 0 }
        .toMap()

    /** Every record of [type] in the range, following page tokens until there are none. */
    private tailrec suspend fun <T : Record> records(
        type: KClass<T>,
        start: Instant,
        end: Instant,
        token: String? = null,
        read: List<T> = emptyList(),
    ): List<T> {
        val page = client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(start, end), pageToken = token))
        val all = read + page.records
        val next = page.pageToken ?: return all
        return records(type, start, end, next, all)
    }

    private fun SleepSessionRecord.toNight(): Night? = Span.of(startTime, endTime)?.let { span ->
        Night(span, stages.filter { it.stage in AWAKE_STAGES }.mapNotNull { Span.of(it.startTime, it.endTime) })
    }

    private companion object {
        val WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)
        val NUTRITION = HealthPermission.getReadPermission(NutritionRecord::class)
        val SLEEP = HealthPermission.getReadPermission(SleepSessionRecord::class)
        val READ = setOf(WEIGHT, NUTRITION, SLEEP)
        const val HISTORY = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
        const val OP_READ = "health.read"
        const val OP_FEATURES = "health.features"
        const val OP_GRANTED = "health.granted"

        /** Awake in the night, out of bed, or awake in bed: in bed, and not asleep. */
        val AWAKE_STAGES = setOf(
            SleepSessionRecord.STAGE_TYPE_AWAKE,
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
        )
    }
}
