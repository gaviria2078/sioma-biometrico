package com.example.siomausers

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.siomausers.data.local.database.AppDatabase
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Actividad principal - Menú de opciones
 */
class MainActivity : AppCompatActivity() {

    private lateinit var database: AppDatabase
    private lateinit var cardRegister: MaterialCardView
    private lateinit var cardAttendance: MaterialCardView
    private lateinit var tvWorkerCount: TextView
    private lateinit var tvSyncStatus: TextView

    companion object {
        private const val CAMERA_PERMISSION_CODE = 100
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Inicializar base de datos
        database = AppDatabase.getDatabase(this)

        // Inicializar vistas
        initViews()

        // Configurar listeners
        setupListeners()

        // Actualizar información
        updateWorkerCount()
        updateSyncStatus()

        // Solicitar permisos de cámara
        checkCameraPermission()
    }

    private fun initViews() {
        cardRegister = findViewById(R.id.cardRegister)
        cardAttendance = findViewById(R.id.cardAttendance)
        tvWorkerCount = findViewById(R.id.tvWorkerCount)
        tvSyncStatus = findViewById(R.id.tvSyncStatus)
    }

    private fun setupListeners() {
        cardRegister.setOnClickListener {
            if (hasCameraPermission()) {
                val intent = Intent(this, RegisterActivity::class.java)
                startActivity(intent)
            } else {
                requestCameraPermission()
            }
        }

        cardAttendance.setOnClickListener {
            if (hasCameraPermission()) {
                lifecycleScope.launch {
                    val workerCount = database.workerDao().getActiveWorkersCount()
                    if (workerCount > 0) {
                        val intent = Intent(this@MainActivity, AttendanceActivity::class.java)
                        startActivity(intent)
                    } else {
                        Snackbar.make(
                            cardAttendance,
                            "Primero debes registrar trabajadores",
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                }
            } else {
                requestCameraPermission()
            }
        }
    }

    private fun checkCameraPermission() {
        if (!hasCameraPermission()) {
            requestCameraPermission()
        }
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestCameraPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CAMERA),
            CAMERA_PERMISSION_CODE
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Snackbar.make(
                    cardRegister,
                    "Permiso de cámara concedido",
                    Snackbar.LENGTH_SHORT
                ).show()
            } else {
                Snackbar.make(
                    cardRegister,
                    "Permiso de cámara denegado. La app necesita acceso a la cámara.",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun updateWorkerCount() {
        lifecycleScope.launch {
            val count = database.workerDao().getActiveWorkersCount()
            tvWorkerCount.text = "$count trabajadores registrados"
        }
    }

    private fun updateSyncStatus() {
        lifecycleScope.launch {
            val unsyncedCount = database.attendanceDao().getUnsyncedCount()
            if (unsyncedCount > 0) {
                tvSyncStatus.text = "$unsyncedCount registros sin sincronizar"
                tvSyncStatus.setTextColor(getColor(android.R.color.holo_orange_dark))
            } else {
                tvSyncStatus.text = "Todo sincronizado"
                tvSyncStatus.setTextColor(getColor(android.R.color.holo_green_dark))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Actualizar contadores al volver a la pantalla
        updateWorkerCount()
        updateSyncStatus()
    }
}