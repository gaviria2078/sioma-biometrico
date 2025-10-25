package com.example.siomausers.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

/**
 * Entidad que representa un trabajador registrado en el sistema
 */
@Entity(tableName = "workers")
data class Worker(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "worker_name")
    val name: String,

    @ColumnInfo(name = "worker_id_number")
    val idNumber: String,

    @ColumnInfo(name = "face_embeddings")
    val faceEmbeddings: String, // JSON string con los embeddings del rostro

    @ColumnInfo(name = "photo_path")
    val photoPath: String? = null,

    @ColumnInfo(name = "registration_date")
    val registrationDate: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true
)