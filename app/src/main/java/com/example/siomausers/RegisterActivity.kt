package com.example.siomausers

import android.os.Bundle
import android.widget.Button
import android.graphics.BitmapFactory
import com.example.siomausers.ml.FaceRecognitionHelper
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.siomausers.data.local.database.AppDatabase
import com.example.siomausers.data.local.entities.Worker
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Actividad para registrar nuevos trabajadores
 */
class RegisterActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var etWorkerName: TextInputEditText
    private lateinit var etWorkerId: TextInputEditText
    private lateinit var btnCapture: MaterialButton
    private lateinit var btnSave: MaterialButton
    private lateinit var tvInstructions: TextView
    private lateinit var tvCaptureCount: TextView
    private lateinit var toolbar: MaterialToolbar

    private lateinit var database: AppDatabase
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var faceRecognition: FaceRecognitionHelper
    private var imageCapture: ImageCapture? = null

    private var captureCount = 0
    private val maxCaptures = 3
    private val capturedImages = mutableListOf<String>()
    private val capturedEmbeddings = mutableListOf<FloatArray>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        // Inicializar base de datos
        database = AppDatabase.getDatabase(this)

        // Inicializar reconocimiento facial
        faceRecognition = FaceRecognitionHelper()

        // Inicializar ejecutor de cámara
        cameraExecutor = Executors.newSingleThreadExecutor()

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
        etWorkerName = findViewById(R.id.etWorkerName)
        etWorkerId = findViewById(R.id.etWorkerId)
        btnCapture = findViewById(R.id.btnCapture)
        btnSave = findViewById(R.id.btnSave)
        tvInstructions = findViewById(R.id.tvInstructions)
        tvCaptureCount = findViewById(R.id.tvCaptureCount)
        toolbar = findViewById(R.id.toolbar)
    }

    private fun setupToolbar() {
        toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupListeners() {
        btnCapture.setOnClickListener {
            capturePhoto()
        }

        btnSave.setOnClickListener {
            saveWorker()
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

            // ImageCapture
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            // Selector de cámara (frontal preferida)
            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    cameraSelector,
                    preview,
                    imageCapture
                )
            } catch (e: Exception) {
                Snackbar.make(previewView, "Error al iniciar cámara", Snackbar.LENGTH_SHORT).show()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun capturePhoto() {
        val imageCapture = imageCapture ?: return

        // Crear archivo para la imagen
        val photoFile = File(
            externalMediaDirs.firstOrNull(),
            SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US)
                .format(System.currentTimeMillis()) + ".jpg"
        )

        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    captureCount++
                    capturedImages.add(photoFile.absolutePath)

                    // Procesar la imagen para generar embeddings
                    lifecycleScope.launch {
                        try {
                            val bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)
                            val faces = faceRecognition.detectFaces(bitmap)

                            if (faces.isNotEmpty()) {
                                val face = faces[0]
                                val embeddings = faceRecognition.generateEmbeddings(face, bitmap)
                                capturedEmbeddings.add(embeddings)

                                tvCaptureCount.text = "$captureCount/$maxCaptures capturas realizadas ✓"

                                if (captureCount >= maxCaptures) {
                                    btnCapture.isEnabled = false
                                    btnSave.isEnabled = true
                                    tvInstructions.text = "✓ Capturas completadas. Completa los datos y guarda."
                                    tvInstructions.setBackgroundColor(getColor(android.R.color.holo_green_light))
                                } else {
                                    tvInstructions.text = "Captura ${captureCount + 1} de $maxCaptures - Rostro detectado ✓"
                                }

                                Snackbar.make(previewView, "✓ Rostro detectado ($captureCount/$maxCaptures)", Snackbar.LENGTH_SHORT).show()
                            } else {
                                captureCount--
                                capturedImages.removeAt(capturedImages.size - 1)
                                Snackbar.make(previewView, "⚠ No se detectó rostro. Intenta de nuevo", Snackbar.LENGTH_LONG).show()
                                tvInstructions.text = "⚠ Posiciona tu rostro dentro del marco"
                            }
                        } catch (e: Exception) {
                            captureCount--
                            capturedImages.removeAt(capturedImages.size - 1)
                            Snackbar.make(previewView, "Error al procesar imagen", Snackbar.LENGTH_SHORT).show()
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Snackbar.make(previewView, "Error al capturar foto", Snackbar.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun saveWorker() {
        val name = etWorkerName.text.toString().trim()
        val idNumber = etWorkerId.text.toString().trim()

        // Validaciones
        if (name.isEmpty()) {
            etWorkerName.error = "Ingresa el nombre"
            return
        }

        if (idNumber.isEmpty()) {
            etWorkerId.error = "Ingresa el ID"
            return
        }

        if (capturedEmbeddings.isEmpty()) {
            Snackbar.make(btnSave, "Debes capturar al menos una foto con rostro", Snackbar.LENGTH_SHORT).show()
            return
        }

        // Promediar los embeddings de las 3 capturas para mayor precisión
        val avgEmbeddings = FloatArray(capturedEmbeddings[0].size)
        for (i in avgEmbeddings.indices) {
            var sum = 0f
            capturedEmbeddings.forEach { embedding ->
                sum += embedding[i]
            }
            avgEmbeddings[i] = sum / capturedEmbeddings.size
        }

        val embeddingsJson = faceRecognition.embeddingsToJson(avgEmbeddings)

        val worker = Worker(
            name = name,
            idNumber = idNumber,
            faceEmbeddings = embeddingsJson,
            photoPath = capturedImages.firstOrNull()
        )

        lifecycleScope.launch {
            try {
                database.workerDao().insertWorker(worker)

                Snackbar.make(btnSave, "Trabajador registrado exitosamente", Snackbar.LENGTH_SHORT).show()

                // Volver a la pantalla principal después de 1 segundo
                btnSave.postDelayed({
                    finish()
                }, 1000)

            } catch (e: Exception) {
                Snackbar.make(btnSave, "Error al guardar: ${e.message}", Snackbar.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        faceRecognition.close()
    }
}