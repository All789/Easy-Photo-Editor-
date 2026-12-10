package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.processing.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class CameraCaptureUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val flashMode: Int = ImageCapture.FLASH_MODE_OFF,
    val hasFlashUnit: Boolean = false,
    val hasMultipleCameras: Boolean = true,
    val isCameraReady: Boolean = false,
    val showGrid: Boolean = true,
    val capturedBitmap: Bitmap? = null,
    val isCapturing: Boolean = false,
    val errorMessage: String? = null
)

class CameraCaptureViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(CameraCaptureUiState())
    val uiState: StateFlow<CameraCaptureUiState> = _uiState.asStateFlow()

    fun resetSession() {
        _uiState.update {
            CameraCaptureUiState(
                showGrid = it.showGrid
            )
        }
    }

    fun setLensFacing(lensFacing: Int) {
        _uiState.update { it.copy(lensFacing = lensFacing, isCameraReady = false, errorMessage = null) }
    }

    fun setCameraCapabilities(
        isReady: Boolean,
        hasFlashUnit: Boolean,
        hasMultipleCameras: Boolean
    ) {
        _uiState.update { state ->
            val adjustedFlash = if (!hasFlashUnit) ImageCapture.FLASH_MODE_OFF else state.flashMode
            state.copy(
                isCameraReady = isReady,
                hasFlashUnit = hasFlashUnit,
                hasMultipleCameras = hasMultipleCameras,
                flashMode = adjustedFlash,
                errorMessage = if (isReady) null else state.errorMessage
            )
        }
    }

    fun toggleLensFacing() {
        _uiState.update { state ->
            if (!state.hasMultipleCameras || state.isCapturing) return@update state
            val next = if (state.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            state.copy(lensFacing = next, isCameraReady = false, errorMessage = null)
        }
    }

    fun cycleFlashMode() {
        _uiState.update { state ->
            if (!state.hasFlashUnit) return@update state
            val next = when (state.flashMode) {
                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                else -> ImageCapture.FLASH_MODE_OFF
            }
            state.copy(flashMode = next)
        }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun setCapturing(capturing: Boolean) {
        _uiState.update { it.copy(isCapturing = capturing, errorMessage = if (capturing) null else it.errorMessage) }
    }

    fun onPhotoCaptured(bitmap: Bitmap) {
        _uiState.update { it.copy(capturedBitmap = bitmap, isCapturing = false, errorMessage = null) }
    }

    fun retakePhoto() {
        _uiState.update { it.copy(capturedBitmap = null, isCapturing = false, errorMessage = null) }
    }

    fun setError(message: String?) {
        _uiState.update { it.copy(errorMessage = message, isCapturing = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun createTempCaptureFile(context: Context): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        // Clean stale temporary captures older than 1 hour
        val cutoff = System.currentTimeMillis() - 3_600_000L
        dir.listFiles()?.forEach { old ->
            if (old.lastModified() < cutoff) {
                runCatching { old.delete() }
            }
        }
        return File(dir, "capture_${System.currentTimeMillis()}.jpg")
    }

    fun createFileProviderUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun processSavedCaptureFile(
        context: Context,
        file: File,
        maxDimension: Int = 2048
    ) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    if (!file.exists() || file.length() <= 0L) {
                        null
                    } else {
                        val fileUri = Uri.fromFile(file)
                        ImageProcessor.decodeSampledBitmap(context, fileUri, maxDimension)
                            ?: ImageProcessor.decodeSampledBitmap(context, fileUri, 1280)
                    }
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { file.delete() }
                }
            }
            if (bitmap != null && !bitmap.isRecycled) {
                onPhotoCaptured(bitmap)
            } else {
                setError("Could not process captured photo. Please try again.")
            }
        }
    }

    fun processSavedCaptureUri(
        context: Context,
        uri: Uri,
        tempFile: File? = null,
        maxDimension: Int = 2048
    ) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    ImageProcessor.decodeSampledBitmap(context, uri, maxDimension)
                        ?: ImageProcessor.decodeSampledBitmap(context, uri, 1280)
                } catch (_: Throwable) {
                    null
                } finally {
                    if (tempFile != null) {
                        runCatching { tempFile.delete() }
                    }
                }
            }
            if (bitmap != null && !bitmap.isRecycled) {
                onPhotoCaptured(bitmap)
            } else {
                setError("Could not load photo from system camera. Please try again.")
            }
        }
    }

    fun processCapturedImageProxy(
        image: ImageProxy,
        isFrontCamera: Boolean,
        maxDimension: Int = 2048
    ) {
        val rotationDegrees = image.imageInfo.rotationDegrees
        val format = image.format
        val width = image.width
        val height = image.height
        val rawBytes: ByteArray? = try {
            extractJpegBytesFromImageProxy(image, format, width, height)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { image.close() }
        }

        if (rawBytes == null || rawBytes.isEmpty()) {
            setError("Camera returned an unreadable image format.")
            return
        }

        viewModelScope.launch {
            val processed = withContext(Dispatchers.IO) {
                decodeAndOrientBytes(
                    bytes = rawBytes,
                    isFrontCamera = isFrontCamera,
                    rotationDegrees = rotationDegrees,
                    maxDimension = maxDimension
                )
            }
            if (processed != null && !processed.isRecycled) {
                onPhotoCaptured(processed)
            } else {
                setError("Failed to decode captured photo. Please try again.")
            }
        }
    }

    private fun extractJpegBytesFromImageProxy(
        image: ImageProxy,
        format: Int,
        width: Int,
        height: Int
    ): ByteArray? {
        if (format == ImageFormat.JPEG && image.planes.isNotEmpty()) {
            val buffer = image.planes[0].buffer
            buffer.rewind()
            return ByteArray(buffer.remaining()).also { buffer.get(it) }
        }
        if (format == ImageFormat.YUV_420_888 && image.planes.size >= 3) {
            val yBuffer = image.planes[0].buffer
            val uBuffer = image.planes[1].buffer
            val vBuffer = image.planes[2].buffer
            yBuffer.rewind()
            uBuffer.rewind()
            vBuffer.rewind()
            val ySize = yBuffer.remaining()
            val uSize = uBuffer.remaining()
            val vSize = vBuffer.remaining()
            val nv21 = ByteArray(ySize + uSize + vSize)
            yBuffer.get(nv21, 0, ySize)
            vBuffer.get(nv21, ySize, vSize)
            uBuffer.get(nv21, ySize + vSize, uSize)
            val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
            val out = ByteArrayOutputStream()
            yuvImage.compressToJpeg(Rect(0, 0, width, height), 92, out)
            return out.toByteArray()
        }
        return null
    }

    fun decodeAndOrientBytes(
        bytes: ByteArray,
        isFrontCamera: Boolean,
        rotationDegrees: Int,
        maxDimension: Int = 2048
    ): Bitmap? {
        if (bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) return null

            var inSampleSize = 1
            while (origW / inSampleSize > maxDimension * 2 || origH / inSampleSize > maxDimension * 2) {
                inSampleSize *= 2
            }

            var raw: Bitmap? = null
            var sample = inSampleSize
            for (attempt in 0 until 3) {
                try {
                    val opts = BitmapFactory.Options().apply {
                        this.inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (raw != null) break
                } catch (_: OutOfMemoryError) {
                    sample *= 2
                }
            }
            val decoded = raw ?: return null
            val transformed = processCapturedBitmap(decoded, isFrontCamera, rotationDegrees)
            if (transformed !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }
            if (max(transformed.width, transformed.height) > maxDimension) {
                val scale = maxDimension.toFloat() / max(transformed.width, transformed.height)
                val targetW = (transformed.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (transformed.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = ImageProcessor.scaleBitmapHighQuality(transformed, targetW, targetH)
                if (scaled !== transformed && !transformed.isRecycled) {
                    transformed.recycle()
                }
                scaled
            } else {
                transformed
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun processCapturedBitmap(raw: Bitmap, isFrontCamera: Boolean, rotationDegrees: Int): Bitmap {
        val matrix = Matrix()
        if (rotationDegrees != 0) {
            matrix.postRotate(rotationDegrees.toFloat())
        }
        if (isFrontCamera) {
            matrix.postScale(-1f, 1f)
        }
        return if (rotationDegrees != 0 || isFrontCamera) {
            try {
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            } catch (_: Throwable) {
                raw
            }
        } else {
            raw
        }
    }
}
