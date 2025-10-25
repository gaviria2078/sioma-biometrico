package com.example.siomausers.data.local.dao

import androidx.room.*
import com.example.siomausers.data.local.entities.AttendanceRecord
import kotlinx.coroutines.flow.Flow

/**
 * DAO para operaciones con registros de asistencia
 */
@Dao
interface AttendanceDao {

    @Query("SELECT * FROM attendance_records ORDER BY timestamp DESC LIMIT 100")
    fun getRecentRecords(): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records WHERE worker_id = :workerId ORDER BY timestamp DESC")
    fun getRecordsByWorker(workerId: Long): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records WHERE is_synced = 0 ORDER BY timestamp ASC")
    suspend fun getUnsyncedRecords(): List<AttendanceRecord>

    @Query("SELECT * FROM attendance_records WHERE timestamp BETWEEN :startDate AND :endDate ORDER BY timestamp DESC")
    suspend fun getRecordsByDateRange(startDate: Long, endDate: Long): List<AttendanceRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: AttendanceRecord): Long

    @Update
    suspend fun updateRecord(record: AttendanceRecord)

    @Query("UPDATE attendance_records SET is_synced = 1 WHERE id IN (:recordIds)")
    suspend fun markAsSynced(recordIds: List<Long>)

    @Query("DELETE FROM attendance_records WHERE timestamp < :timestamp")
    suspend fun deleteOldRecords(timestamp: Long)

    @Query("SELECT COUNT(*) FROM attendance_records WHERE is_synced = 0")
    suspend fun getUnsyncedCount(): Int
}