package com.example.siomausers.ml

import com.google.mlkit.vision.face.FaceLandmark
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sqrt






/**
 * Helper para reconocimiento facial usando ML Kit + embeddings simples
 * Versión funcional para hackathon
 */
class FaceRecognitionHelper {

    // Configurar detector de rostros de ML Kit
    private val faceDetectorOptions = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
        .setMinFaceSize(0.15f)
        .build()

    private val detector = FaceDetection.getClient(faceDetectorOptions)

    /**
     * Detecta rostros en una imagen
     * @return Lista de rostros detectados
     */
    suspend fun detectFaces(bitmap: Bitmap): List<Face> = withContext(Dispatchers.IO) {
        val image = InputImage.fromBitmap(bitmap, 0)
        return@withContext try {
            Tasks.await(detector.process(image))
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Genera embeddings simplificados de un rostro
     * Usa características geométricas del rostro
     */
    fun generateEmbeddings(face: Face, bitmap: Bitmap): FloatArray {
        val embeddings = FloatArray(64) // 64 dimensiones (simplificado)

        // Características del rostro detectado
        val boundingBox = face.boundingBox
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)
        val mouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)

        // Índice para llenar el array
        var idx = 0

        // 1. Características del bounding box (4 valores normalizados)
        embeddings[idx++] = boundingBox.left.toFloat() / bitmap.width
        embeddings[idx++] = boundingBox.top.toFloat() / bitmap.height
        embeddings[idx++] = boundingBox.width().toFloat() / bitmap.width
        embeddings[idx++] = boundingBox.height().toFloat() / bitmap.height

        // 2. Características de los ojos (si existen)
        if (leftEye != null && rightEye != null) {
            val eyeDistance = distance(leftEye.position, rightEye.position)
            embeddings[idx++] = eyeDistance / bitmap.width
            embeddings[idx++] = leftEye.position.x / bitmap.width
            embeddings[idx++] = leftEye.position.y / bitmap.height
            embeddings[idx++] = rightEye.position.x / bitmap.width
            embeddings[idx++] = rightEye.position.y / bitmap.height
        } else {
            idx += 5
        }

        // 3. Características de la nariz (si existe)
        if (nose != null) {
            embeddings[idx++] = nose.position.x / bitmap.width
            embeddings[idx++] = nose.position.y / bitmap.height
        } else {
            idx += 2
        }

        // 4. Características de la boca (si existe)
        if (mouth != null) {
            embeddings[idx++] = mouth.position.x / bitmap.width
            embeddings[idx++] = mouth.position.y / bitmap.height
        } else {
            idx += 2
        }

        // 5. Ángulos del rostro
        embeddings[idx++] = normalizeAngle(face.headEulerAngleX)
        embeddings[idx++] = normalizeAngle(face.headEulerAngleY)
        embeddings[idx++] = normalizeAngle(face.headEulerAngleZ)

        // 6. Probabilidades de sonrisa y ojos abiertos
        if (face.smilingProbability != null) {
            embeddings[idx++] = face.smilingProbability!!
        } else {
            idx++
        }

        if (face.leftEyeOpenProbability != null) {
            embeddings[idx++] = face.leftEyeOpenProbability!!
        } else {
            idx++
        }

        if (face.rightEyeOpenProbability != null) {
            embeddings[idx++] = face.rightEyeOpenProbability!!
        } else {
            idx++
        }

        // 7. Llenar el resto con valores derivados del píxel promedio de la región facial
        val faceRegion = extractFaceRegion(bitmap, boundingBox)
        val pixelFeatures = extractPixelFeatures(faceRegion)
        for (i in pixelFeatures.indices) {
            if (idx < embeddings.size) {
                embeddings[idx++] = pixelFeatures[i]
            }
        }

        return embeddings
    }

    /**
     * Extrae características de píxeles de la región facial
     */
    private fun extractPixelFeatures(bitmap: Bitmap): FloatArray {
        val features = FloatArray(44) // Completar los embeddings restantes

        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        // Promedios de canales RGB
        var r = 0f
        var g = 0f
        var b = 0f

        pixels.forEach { pixel ->
            r += ((pixel shr 16) and 0xFF)
            g += ((pixel shr 8) and 0xFF)
            b += (pixel and 0xFF)
        }

        val count = pixels.size.toFloat()
        features[0] = r / count / 255f
        features[1] = g / count / 255f
        features[2] = b / count / 255f

        // Rellenar el resto con variaciones normalizadas
        for (i in 3 until features.size) {
            features[i] = ((r + g + b) / (count * 3 * 255f)) + (i * 0.001f)
        }

        return features
    }

    /**
     * Extrae la región del rostro del bitmap completo
     */
    private fun extractFaceRegion(bitmap: Bitmap, boundingBox: Rect): Bitmap {
        val x = maxOf(0, boundingBox.left)
        val y = maxOf(0, boundingBox.top)
        val width = minOf(boundingBox.width(), bitmap.width - x)
        val height = minOf(boundingBox.height(), bitmap.height - y)

        return if (width > 0 && height > 0) {
            Bitmap.createBitmap(bitmap, x, y, width, height)
        } else {
            bitmap
        }
    }

    /**
     * Calcula distancia euclidiana entre dos puntos
     */
    private fun distance(p1: android.graphics.PointF, p2: android.graphics.PointF): Float {
        val dx = p1.x - p2.x
        val dy = p1.y - p2.y
        return sqrt(dx * dx + dy * dy)
    }

    /**
     * Normaliza un ángulo a rango 0-1
     */
    private fun normalizeAngle(angle: Float): Float {
        return (angle + 180f) / 360f
    }

    /**
     * Compara dos vectores de embeddings usando distancia euclidiana
     * @return Similitud entre 0 y 100 (100 = idéntico)
     */
    fun calculateSimilarity(embedding1: FloatArray, embedding2: FloatArray): Float {
        if (embedding1.size != embedding2.size) return 0f

        // Calcular distancia euclidiana
        var sum = 0f
        for (i in embedding1.indices) {
            val diff = embedding1[i] - embedding2[i]
            sum += diff * diff
        }
        val distance = sqrt(sum)

        // Convertir distancia a similitud (0-100)
        // Distancia típica está entre 0 y ~3
        // Mapear: distancia 0 = 100%, distancia 3+ = 0%
        val similarity = maxOf(0f, 100f - (distance * 33.33f))

        return similarity
    }

    /**
     * Encuentra el trabajador más similar
     */
    fun findBestMatch(
        currentEmbedding: FloatArray,
        storedEmbeddings: List<Pair<Long, FloatArray>>,
        threshold: Float = 75f
    ): Pair<Long, Float>? {
        var bestMatch: Pair<Long, Float>? = null
        var highestSimilarity = threshold

        storedEmbeddings.forEach { (workerId, embedding) ->
            val similarity = calculateSimilarity(currentEmbedding, embedding)
            if (similarity > highestSimilarity) {
                highestSimilarity = similarity
                bestMatch = Pair(workerId, similarity)
            }
        }

        return bestMatch
    }

    /**
     * Convierte embeddings a JSON string
     */
    fun embeddingsToJson(embeddings: FloatArray): String {
        return embeddings.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ","
        )
    }

    /**
     * Convierte JSON string a embeddings
     */
    fun jsonToEmbeddings(json: String): FloatArray {
        return json
            .removeSurrounding("[", "]")
            .split(",")
            .map { it.trim().toFloatOrNull() ?: 0f }
            .toFloatArray()
    }

    fun close() {
        detector.close()
    }
}