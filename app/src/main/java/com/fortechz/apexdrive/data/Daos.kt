package com.fortechz.apexdrive.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Insert
    suspend fun insert(trip: TripEntity): Long

    @Update
    suspend fun update(trip: TripEntity)

    @Delete
    suspend fun delete(trip: TripEntity)

    @Query("SELECT * FROM trips ORDER BY startTime DESC")
    fun all(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE startTime >= :since")
    suspend fun since(since: Long): List<TripEntity>
}

@Dao
interface FillUpDao {
    @Insert
    suspend fun insert(fill: FillUpEntity): Long

    @Delete
    suspend fun delete(fill: FillUpEntity)

    @Query("SELECT * FROM fillups ORDER BY time ASC")
    fun all(): Flow<List<FillUpEntity>>

    @Query("SELECT * FROM fillups ORDER BY time ASC")
    suspend fun allOnce(): List<FillUpEntity>
}

@Dao
interface ReminderDao {
    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("SELECT * FROM reminders WHERE done = 0")
    fun active(): Flow<List<ReminderEntity>>
}
