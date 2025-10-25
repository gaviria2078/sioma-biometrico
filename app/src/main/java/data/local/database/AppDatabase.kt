package com.example.siomausers.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.siomausers.data.local.dao.AttendanceDao
import com.example.siomausers.data.local.dao.WorkerDao
import com.example.siomausers.data.local.entities.AttendanceRecord
import com.example.siomausers.data.local.entities.Worker

/**
 * Base de datos principal de la aplicación usando Room
 */
@Database(
    entities = [Worker::class, AttendanceRecord::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun workerDao(): WorkerDao
    abstract fun attendanceDao(): AttendanceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sioma_biometric_db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}