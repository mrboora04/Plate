package com.mrboora.plate.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.LocalDate
import java.time.Period

/**
 * Steps from Health Connect, read only, and only after the person said yes (Profile switch
 * "Steps from your phone"). Plate asks for one permission: read steps. Nothing is written to
 * Health Connect, nothing leaves the phone, and steps are not saved by Plate: they're read again
 * when needed. They pick the regular day's activity level, and add to the aim on a day the person
 * calls irregular ([WeekBurn]).
 */
object HealthSteps {
    val PERMISSIONS = setOf(HealthPermission.getReadPermission(StepsRecord::class))

    /** [day]: the epoch day it was read. [allowed] false: the phone doesn't let Plate read steps (any more). */
    data class Read(val day: Long, val usual: Int? = null, val today: Long = 0L, val lastActive: WeekBurn.Active? = null, val allowed: Boolean = true) {
        companion object {
            fun of(byDay: Map<LocalDate, Long>, today: LocalDate) =
                Read(today.toEpochDay(), WeekBurn.usual(byDay, today), byDay[today] ?: 0L, WeekBurn.lastActive(byDay, today))
        }
    }

    /** Health Connect is on this phone (built in from Android 14, an app before that). */
    fun available(c: Context): Boolean =
        HealthConnectClient.getSdkStatus(c) == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(c: Context): Boolean = runCatching {
        HealthConnectClient.getOrCreate(c).permissionController.getGrantedPermissions().containsAll(PERMISSIONS)
    }.getOrDefault(false)

    /** The last 28 days plus today, per day. Null when Health Connect couldn't answer. */
    suspend fun read(c: Context, today: LocalDate): Read? = runCatching {
        if (!available(c) || !granted(c)) return Read(today.toEpochDay(), allowed = false)
        val client = HealthConnectClient.getOrCreate(c)
        val start = today.minusDays(WeekBurn.STEP_DAYS.toLong()).atStartOfDay()
        val end = today.plusDays(1).atStartOfDay()
        val buckets = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(start, end),
                timeRangeSlicer = Period.ofDays(1),
            ),
        )
        val byDay = buckets.associate { it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }
        Read.of(byDay, today)
    }.getOrNull()
}
