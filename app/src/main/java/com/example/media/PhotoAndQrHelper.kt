package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PreparedPhoto(
    val localPath: String,
    val base64ForMesh: String,
    val byteSize: Int,
)

object PhotoAndQrHelper {

    /**
     * Creates a private FileProvider content URI in cacheDir/camera/ for in-app camera capture.
     */
    fun createCameraCaptureUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return uri to file
    }

    /**
     * Copies and compresses a picked or captured photo into internal app storage,
     * keeping the mesh payload under ~140 KB so it travels cleanly inside E2EE BLE envelopes.
     */
    suspend fun preparePhotoForMessaging(context: Context, sourceUri: Uri): PreparedPhoto? =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    ?: return@withContext null
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size, boundsOpts)
                val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
                var sampleSize = 1
                while (maxDim / sampleSize > 1080) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size, decodeOpts)
                    ?: return@withContext null

                val scaled = scaleDownBitmap(decoded, maxEdge = 960)
                if (scaled !== decoded) decoded.recycle()

                // Adaptive JPEG compression to fit cleanly within E2EE BLE mesh budget (~140 KB raw)
                var quality = 76
                var jpegBytes: ByteArray
                do {
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    jpegBytes = baos.toByteArray()
                    quality -= 12
                } while (jpegBytes.size > 140_000 && quality >= 32)
                scaled.recycle()

                val dir = File(context.filesDir, "media").apply { mkdirs() }
                val dest = File(dir, "photo_${System.currentTimeMillis()}.jpg")
                dest.writeBytes(jpegBytes)

                val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                PreparedPhoto(
                    localPath = dest.absolutePath,
                    base64ForMesh = b64,
                    byteSize = jpegBytes.size,
                )
            }.getOrNull()
        }

    suspend fun saveIncomingMediaBase64(
        context: Context,
        base64: String,
        folder: String,
        extension: String,
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null
            val dir = File(context.filesDir, folder).apply { mkdirs() }
            val dest = File(dir, "in_${System.currentTimeMillis()}.$extension")
            dest.writeBytes(bytes)
            dest.absolutePath
        }.getOrNull()
    }

    suspend fun readFileAsBase64(filePath: String, maxBytes: Int = 160_000): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.exists() || file.length() <= 0L || file.length() > maxBytes) return@withContext null
                Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            }.getOrNull()
        }

    /**
     * Launches Google Code Scanner (zero camera permission needed!) to scan a Campus Mesh profile QR.
     */
    fun launchGoogleQrScanner(
        context: Context,
        onScanned: (String) -> Unit,
        onUnavailableOrError: (String) -> Unit,
    ) {
        runCatching {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build()
            val scanner = GmsBarcodeScanning.getClient(context, options)
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue
                    if (!raw.isNullOrBlank()) {
                        onScanned(raw)
                    }
                }
                .addOnFailureListener { err ->
                    onUnavailableOrError(err.message ?: "Scanner unavailable")
                }
        }.onFailure { err ->
            onUnavailableOrError(err.message ?: "Scanner unavailable")
        }
    }

    private fun scaleDownBitmap(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = maxOf(w, h)
        if (longest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }
}
