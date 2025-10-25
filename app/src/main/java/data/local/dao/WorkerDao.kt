package com.example.siomausers.data.local.dao

import androidx.room.*
import com.example.siomausers.data.local.entities.Worker
import kotlinx.coroutines.flow.Flow

/**
 * DAO para operaciones con trabajadores
 */
@Dao
interface WorkerDao {

    @Query("SELECT * FROM workers WHERE is_active = 1 ORDER BY worker_name ASC")
    fun getAllActiveWorkers(): Flow<List<Worker>>

    @Query("SELECT * FROM workers WHERE id = :workerId")
    suspend fun getWorkerById(workerId: Long): Worker?

    @Query("SELECT * FROM workers WHERE worker_id_number = :idNumber")
    suspend fun getWorkerByIdNumber(idNumber: String): Worker?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorker(worker: Worker): Long

    @Update
    suspend fun updateWorker(worker: Worker)

    @Delete
    suspend fun deleteWorker(worker: Worker)

    @Query("UPDATE workers SET is_active = :isActive WHERE id = :workerId")
    suspend fun updateWorkerStatus(workerId: Long, isActive: Boolean)

    @Query("SELECT COUNT(*) FROM workers WHERE is_active = 1")
    suspend fun getActiveWorkersCount(): Int
}