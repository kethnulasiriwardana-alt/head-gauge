package com.fortechz.apexdrive.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One automatically detected trip. */
@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long,
    val distanceKm: Double,
    val durationSec: Long,
    val movingSec: Long,
    val idleSec: Long,
    val maxSpeedKmh: Double,
    val avgSpeedKmh: Double,
    val harshBrakes: Int,
    val harshAccels: Int,
    val score: Int,
    val fuelUsedL: Double,
    val cost: Double,
    val business: Boolean = false,
)

/** A fuel fill-up entered by the driver. */
@Entity(tableName = "fillups")
data class FillUpEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val odometerKm: Double,
    val litres: Double,
    val pricePerL: Double,
    val fullTank: Boolean,
)

object ReminderCategory {
    const val SERVICE = "SERVICE"
    const val DOCUMENT = "DOCUMENT"
}

/**
 * A service item (oil change, tyres…) or a document renewal (insurance, revenue licence…).
 * It can be due by distance, by date, or both. If an interval is set, marking it done
 * schedules the next one automatically.
 */
@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String,
    val dueKm: Double? = null,
    val dueDate: Long? = null,
    val intervalKm: Double? = null,
    val intervalDays: Int? = null,
    val done: Boolean = false,
)
