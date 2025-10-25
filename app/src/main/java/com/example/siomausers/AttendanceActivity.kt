package com.example.siomausers

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.siomausers.data.local.database.AppDatabase
import com.example.siomausers.data.local.entities.AttendanceRecord
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import com.example.siomausers.ml.FaceRecognitionHelper
import java.io.ByteArrayOutputStream

/**
 * Actividad para marcar asistencia con reconocimiento facial
 */
class AttendanceActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var toolbar: MaterialToolbar
    private lateinit var tvWorkerName: TextView
    private lateinit var tvWorkerId: TextView
    private lateinit var tvConfidence: TextView
    private lateinit var tvLastRecord: TextView
    private lateinit var btnEntry: MaterialButton
    private lateinit var btnExit: MaterialButton
    private lateinit var layoutSearching: LinearLayout
    private lateinit var cardInfo: MaterialCardView

    private lateinit var database: AppDatabase
    private lateinit var cameraExecutor: ExecutorService

    private var currentWorkerId: Long? = null
    private var isProcessing = false

    private lateinit var faceRecognition: FaceRecognitionHelper
    private var lastRecognitionTime = 0L
    private val recognitionDelay = 1000L // 1 segundo entre reconocimientos

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_attendance)

        // Inicializar base de datos
        database = AppDatabase.getDatabase(this)

        // Inicializar reconocimiento facial
        faceRecognition = FaceRecognitionHelper()

        // Inicializar ejecutor de cámara
        cameraExecutor = Executors.newSingleThreadExecutor()

        // Inicializar vistas
        initViews()

        // Configurar toolbar
        setupToolbar()

        // Configurar listeners
        setupListeners()

        // Iniciar cámara
        startCamera()
    }

    private fun initViews() {
        previewView = findViewById(R.id.previewView)
        toolbar = findViewById(R.id.toolbar)
        tvWorkerName = findViewById(R.id.tvWorkerName)
        tvWorkerId = findViewById(R.id.tvWorkerId)
        tvConfidence = findViewById(R.id.tvConfidence)
        tvLastRecord = findViewById(R.id.tvLastRecord)
        btnEntry = findViewById(R.id.btnEntry)
        btnExit = findViewById(R.id.btnExit)
        layoutSearching = findViewById(R.id.layoutSearching)
        cardInfo = findViewById(R.id.cardInfo)
    }

    private fun setupToolbar() {
        toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupListeners() {
        btnEntry.setOnClickListener {
            recordAttendance("ENTRY")
        }

        btnExit.setOnClickListener {
            recordAttendance("EXIT")
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            // Preview
            val preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

            // Image Analysis para detección en tiempo real
            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor) { imageProxy ->
                        val currentTime = System.currentTimeMillis()

                        // Solo procesar cada 1 segundo para no saturar
                        if (!isProcessing && (currentTime - lastRecognitionTime) > recognitionDelay) {
                            lastRecognitionTime = currentTime
                            processImageForRecognition(imageProxy)
                        } else {
                            imageProxy.close()
                        }
                    }
                }

            // Selector de cámara (frontal preferida)
            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    cameraSelector,
                    preview,
                    imageAnalysis
                )
            } catch (e: Exception) {
                Snackbar.make(previewView, "Error al iniciar cámara", Snackbar.LENGTH_SHORT).show()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun processImageForRecognition(imageProxy: ImageProxy) {
        lifecycleScope.launch {
            try {
                // Convertir ImageProxy a Bitmap
                val bitmap = imageProxyToBitmap(imageProxy)

                if (bitmap != null) {
                    // Detectar rostros
                    val faces = faceRecognition.detectFaces(bitmap)

                    if (faces.isNotEmpty()) {
                        // Tomar el primer rostro detectado
                        val face = faces[0]

                        // Generar embeddings del rostro actual
                        val currentEmbeddings = faceRecognition.generateEmbeddings(face, bitmap)

                        // Obtener todos los trabajadores registrados
                        val workers = database.workerDao().getActiveWorkersCount()

                        if (workers > 0) {
                            // Buscar coincidencia en la base de datos
                            val storedEmbeddings = mutableListOf<Pair<Long, FloatArray>>()

                            // Por ahora, obtener el primer trabajador como prueba
                            // TODO: Optimizar para comparar con todos
                            lifecycleScope.launch {
                                database.workerDao().getAllActiveWorkers().collect { workerList ->
                                    workerList.forEach { worker ->
                                        val embeddings = faceRecognition.jsonToEmbeddings(worker.faceEmbeddings)
                                        storedEmbeddings.add(Pair(worker.id, embeddings))
                                    }

                                    // Buscar la mejor coincidencia
                                    val match = faceRecognition.findBestMatch(
                                        currentEmbeddings,
                                        storedEmbeddings,
                                        threshold = 70f // 70% de similitud mínima
                                    )

                                    if (match != null) {
                                        val (workerId, similarity) = match
                                        val worker = workerList.find { it.id == workerId }

                                        if (worker != null) {
                                            runOnUiThread {
                                                displayWorkerInfo(
                                                    workerId = worker.id,
                                                    name = worker.name,
                                                    idNumber = worker.idNumber,
                                                    confidence = similarity
                                                )
                                            }
                                        }
                                    } else {
                                        runOnUiThread {
                                            layoutSearching.visibility = android.view.View.VISIBLE
                                            cardInfo.visibility = android.view.View.GONE
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // No se detectó rostro
                        runOnUiThread {
                            layoutSearching.visibility = android.view.View.VISIBLE
                            cardInfo.visibility = android.view.View.GONE
                        }
                    }
                }

            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                imageProxy.close()
            }
        }
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        val yBuffer = imageProxy.planes[0].buffer
        val uBuffer = imageProxy.planes[1].buffer
        val vBuffer = imageProxy.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)

        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, imageProxy.width, imageProxy.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, imageProxy.width, imageProxy.height), 100, out)
        val imageBytes = out.toByteArray()

        return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
    }

    private fun displayWorkerInfo(workerId: Long, name: String, idNumber: String, confidence: Float) {
        currentWorkerId = workerId

        tvWorkerName.text = name
        tvWorkerId.text = "ID: $idNumber"
        tvConfidence.text = "Confianza: ${String.format("%.1f", confidence)}%"

        // Obtener último registro
        lifecycleScope.launch {
            val records = database.attendanceDao().getRecordsByWorker(workerId)
            // Por ahora mostramos texto genérico
            tvLastRecord.text = "Listo para registrar"
        }

        cardInfo.alpha = 0f
        cardInfo.visibility = android.view.View.VISIBLE
        cardInfo.animate().alpha(1f).setDuration(300).start()
    }

    private fun recordAttendance(eventType: String) {
        if (currentWorkerId == null) {
            Snackbar.make(btnEntry, "No hay trabajador reconocido", Snackbar.LENGTH_SHORT).show()
            return
        }

        isProcessing = true

        val record = AttendanceRecord(
            workerId = currentWorkerId!!,
            workerName = tvWorkerName.text.toString(),
            eventType = eventType,
            confidenceScore = 95.5f, // Simulado
            isSynced = false
        )

        lifecycleScope.launch {
            try {
                database.attendanceDao().insertRecord(record)

                val eventText = if (eventType == "ENTRY") "Entrada" else "Salida"
                val currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

                tvLastRecord.text = "Último registro: $eventText a las $currentTime"

                Snackbar.make(
                    btnEntry,
                    "$eventText registrada exitosamente",
                    Snackbar.LENGTH_SHORT
                ).show()

                // Resetear después de 2 segundos
                btnEntry.postDelayed({
                    resetRecognition()
                }, 2000)

            } catch (e: Exception) {
                Snackbar.make(btnEntry, "Error al registrar: ${e.message}", Snackbar.LENGTH_LONG).show()
                isProcessing = false
            }
        }
    }

    private fun resetRecognition() {
        cardInfo.animate().alpha(0f).setDuration(300).withEndAction {
            cardInfo.visibility = android.view.View.GONE
            layoutSearching.visibility = android.view.View.VISIBLE
            currentWorkerId = null
            isProcessing = false
        }.start()
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        faceRecognition.close()
    }
}