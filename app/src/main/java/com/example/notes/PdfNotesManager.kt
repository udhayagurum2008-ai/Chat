package com.example.notes

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.mesh.FileChunker
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PhotoPageDraft(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val rotationDegrees: Int = 0,
)

data class ImportedDocumentMeta(
    val id: String,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val subjectFolder: String,
    val localPath: String,
    val thumbnailPath: String?,
    val sizeBytes: Long,
    val pageCount: Int,
    val sha256Hex: String,
)

object PdfNotesManager {

    val DEFAULT_SUBJECTS = listOf(
        "DSA",
        "DBMS",
        "OS",
        "Networks",
        "Math",
        "Lab Manuals",
        "Exam Notices",
        "General",
    )

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val MAX_IMPORT_BYTES = 50L * 1024L * 1024L // 50 MB safety cap

    fun notesDir(context: Context): File =
        File(context.filesDir, "notes").apply { mkdirs() }

    fun thumbsDir(context: Context): File =
        File(context.filesDir, "notes_thumbs").apply { mkdirs() }

    fun sanitizeFileName(raw: String, fallbackExt: String = "pdf"): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .replace(Regex("\\.\\.+"), ".")
            .trim('.', ' ')
            .take(80)
        return when {
            cleaned.isBlank() -> "campus_note_${System.currentTimeMillis()}.$fallbackExt"
            '.' !in cleaned -> "$cleaned.$fallbackExt"
            else -> cleaned
        }
    }

    fun isPdfFile(fileName: String, mimeType: String?): Boolean {
        return mimeType.equals("application/pdf", ignoreCase = true) ||
            fileName.lowercase().endsWith(".pdf")
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
            else -> String.format("%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
        }
    }

    suspend fun importDocumentFromUri(
        context: Context,
        uri: Uri,
        subjectFolder: String = "General",
        customTitle: String? = null,
    ): ImportedDocumentMeta? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var queriedName = ""
            var queriedSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) queriedName = cursor.getString(nameIdx).orEmpty()
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) queriedSize = cursor.getLong(sizeIdx)
                    }
                }
            if (queriedSize > MAX_IMPORT_BYTES) return@runCatching null

            val detectedMime = resolver.getType(uri)
                ?: if (queriedName.lowercase().endsWith(".pdf")) "application/pdf" else "application/octet-stream"
            val fallbackExt = when {
                detectedMime.contains("pdf", ignoreCase = true) -> "pdf"
                detectedMime.contains("text", ignoreCase = true) -> "txt"
                detectedMime.contains("image", ignoreCase = true) -> "jpg"
                else -> "bin"
            }
            val safeName = sanitizeFileName(queriedName, fallbackExt)
            val noteId = "note_${UUID.randomUUID()}"
            val destFile = File(notesDir(context), "${noteId}_$safeName")

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_IMPORT_BYTES) {
                            destFile.delete()
                            return@runCatching null
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@runCatching null

            inspectSavedFile(
                context = context,
                noteId = noteId,
                file = destFile,
                displayFileName = safeName,
                mimeType = detectedMime,
                subjectFolder = subjectFolder.ifBlank { "General" },
                customTitle = customTitle,
            )
        }.getOrNull()
    }

    suspend fun saveIncomingBytesAsDocument(
        context: Context,
        fileId: String,
        rawFileName: String,
        mimeType: String,
        subjectFolder: String,
        bytes: ByteArray,
    ): ImportedDocumentMeta? = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(rawFileName, if (mimeType.contains("pdf")) "pdf" else "bin")
            val destFile = File(notesDir(context), "${fileId}_$safeName")
            destFile.writeBytes(bytes)
            inspectSavedFile(
                context = context,
                noteId = fileId,
                file = destFile,
                displayFileName = safeName,
                mimeType = mimeType.ifBlank { if (safeName.endsWith(".pdf", true)) "application/pdf" else "application/octet-stream" },
                subjectFolder = subjectFolder.ifBlank { "General" },
                customTitle = null,
            )
        }.getOrNull()
    }

    suspend fun inspectSavedFile(
        context: Context,
        noteId: String,
        file: File,
        displayFileName: String,
        mimeType: String,
        subjectFolder: String,
        customTitle: String? = null,
    ): ImportedDocumentMeta? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching {
            val bytes = file.readBytes()
            val sha256 = FileChunker.sha256Hex(bytes)
            val isPdf = isPdfFile(displayFileName, mimeType)
            var pageCount = 1
            var thumbPath: String? = null

            if (isPdf) {
                runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            pageCount = renderer.pageCount.coerceAtLeast(1)
                            if (renderer.pageCount > 0) {
                                thumbPath = renderPageThumbnail(context, renderer, noteId)
                            }
                        }
                    }
                }
            }

            val cleanTitle = customTitle?.trim()?.takeIf { it.isNotBlank() }
                ?: displayFileName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { displayFileName }

            ImportedDocumentMeta(
                id = noteId,
                title = cleanTitle,
                fileName = displayFileName,
                mimeType = mimeType,
                subjectFolder = subjectFolder.ifBlank { "General" },
                localPath = file.absolutePath,
                thumbnailPath = thumbPath,
                sizeBytes = file.length(),
                pageCount = pageCount,
                sha256Hex = sha256,
            )
        }.getOrNull()
    }

    suspend fun createPdfFromPhotos(
        context: Context,
        pages: List<PhotoPageDraft>,
        title: String,
        subjectFolder: String,
        enhanceWhiteboard: Boolean,
    ): ImportedDocumentMeta? = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext null
        runCatching {
            val pdf = PdfDocument()
            val safeBase = title.trim().ifBlank { "Whiteboard Notes" }
            val safeFileName = sanitizeFileName("$safeBase.pdf", "pdf")
            val noteId = "note_${UUID.randomUUID()}"
            val destFile = File(notesDir(context), "${noteId}_$safeFileName")

            val whiteboardPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                if (enhanceWhiteboard) {
                    val contrast = 1.32f
                    val brightness = -18f
                    colorFilter = ColorMatrixColorFilter(
                        ColorMatrix(
                            floatArrayOf(
                                contrast, 0f, 0f, 0f, brightness,
                                0f, contrast, 0f, 0f, brightness,
                                0f, 0f, contrast, 0f, brightness,
                                0f, 0f, 0f, 1f, 0f,
                            ),
                        ),
                    )
                }
            }

            var renderedPages = 0
            pages.forEachIndexed { idx, draft ->
                val rawBitmap = decodeScaledBitmap(context, draft.uri, maxDim = 1400) ?: return@forEachIndexed
                val rotated = if (draft.rotationDegrees % 360 != 0) {
                    val matrix = Matrix().apply { postRotate(draft.rotationDegrees.toFloat()) }
                    Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                        .also { if (it !== rawBitmap) rawBitmap.recycle() }
                } else {
                    rawBitmap
                }

                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, idx + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = 24f
                val availW = A4_WIDTH_PT - margin * 2f
                val availH = A4_HEIGHT_PT - margin * 2f - 18f
                val scale = minOf(availW / rotated.width.toFloat(), availH / rotated.height.toFloat())
                val drawW = rotated.width * scale
                val drawH = rotated.height * scale
                val left = (A4_WIDTH_PT - drawW) / 2f
                val top = margin + (availH - drawH) / 2f

                canvas.drawBitmap(
                    rotated,
                    Rect(0, 0, rotated.width, rotated.height),
                    RectF(left, top, left + drawW, top + drawH),
                    whiteboardPaint,
                )

                // Subtle footer with title + page number
                val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(140, 80, 90, 110)
                    textSize = 9f
                    typeface = Typeface.MONOSPACE
                }
                canvas.drawText(
                    "$safeBase  •  Page ${idx + 1} / ${pages.size}  •  Campus Mesh",
                    margin,
                    A4_HEIGHT_PT - 10f,
                    footerPaint,
                )
                pdf.finishPage(page)
                rotated.recycle()
                renderedPages++
            }

            if (renderedPages == 0) {
                pdf.close()
                return@runCatching null
            }

            FileOutputStream(destFile).use { out ->
                pdf.writeTo(out)
            }
            pdf.close()

            inspectSavedFile(
                context = context,
                noteId = noteId,
                file = destFile,
                displayFileName = safeFileName,
                mimeType = "application/pdf",
                subjectFolder = subjectFolder.ifBlank { "General" },
                customTitle = safeBase,
            )
        }.getOrNull()
    }

    /**
     * Generates a genuine multi-page study PDF via Android's PdfDocument so demo/sample
     * notes open seamlessly in the built-in PdfRenderer viewer on any device.
     */
    suspend fun generateSampleLecturePdf(
        context: Context,
        noteId: String,
        title: String,
        fileName: String,
        subjectFolder: String,
        accentColorInt: Int,
        pages: List<Pair<String, List<String>>>,
    ): ImportedDocumentMeta? = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFileName(fileName, "pdf")
            val destFile = File(notesDir(context), "${noteId}_$safeName")
            if (destFile.exists()) {
                return@runCatching inspectSavedFile(
                    context = context,
                    noteId = noteId,
                    file = destFile,
                    displayFileName = safeName,
                    mimeType = "application/pdf",
                    subjectFolder = subjectFolder,
                    customTitle = title,
                )
            }

            val pdf = PdfDocument()
            val headerBgPaint = Paint().apply { color = accentColorInt }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 255, 255, 255)
                textSize = 11f
                typeface = Typeface.MONOSPACE
            }
            val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 28, 45)
                textSize = 16f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(38, 48, 66)
                textSize = 12.5f
                typeface = Typeface.SANS_SERIF
            }
            val linePaint = Paint().apply {
                color = Color.rgb(224, 232, 242)
                strokeWidth = 1f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(110, 122, 142)
                textSize = 9.5f
                typeface = Typeface.MONOSPACE
            }

            pages.forEachIndexed { idx, (heading, bullets) ->
                val info = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, idx + 1).create()
                val page = pdf.startPage(info)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                // Top band
                canvas.drawRect(0f, 0f, A4_WIDTH_PT.toFloat(), 96f, headerBgPaint)
                canvas.drawText(title, 32f, 44f, titlePaint)
                canvas.drawText("SUBJECT: $subjectFolder  •  CAMPUS MESH OFFLINE STUDY NOTES", 32f, 70f, subPaint)

                // Subtle notebook grid rules
                var gridY = 136f
                while (gridY < A4_HEIGHT_PT - 52f) {
                    canvas.drawLine(32f, gridY, A4_WIDTH_PT - 32f, gridY, linePaint)
                    gridY += 28f
                }

                canvas.drawText(heading, 32f, 130f, headingPaint)

                var y = 164f
                bullets.forEach { bullet ->
                    val wrapped = wrapText(bullet, 68)
                    wrapped.forEachIndexed { lineIdx, textLine ->
                        val prefix = if (lineIdx == 0) "•  " else "    "
                        canvas.drawText("$prefix$textLine", 36f, y, bodyPaint)
                        y += 22f
                    }
                    y += 10f
                }

                canvas.drawLine(32f, A4_HEIGHT_PT - 38f, A4_WIDTH_PT - 32f, A4_HEIGHT_PT - 38f, linePaint)
                canvas.drawText(
                    "Page ${idx + 1} of ${pages.size}  •  Shared peer-to-peer with zero mobile data",
                    32f,
                    A4_HEIGHT_PT - 20f,
                    footerPaint,
                )
                pdf.finishPage(page)
            }

            FileOutputStream(destFile).use { pdf.writeTo(it) }
            pdf.close()

            inspectSavedFile(
                context = context,
                noteId = noteId,
                file = destFile,
                displayFileName = safeName,
                mimeType = "application/pdf",
                subjectFolder = subjectFolder,
                customTitle = title,
            )
        }.getOrNull()
    }

    suspend fun getPdfPageCount(filePath: String): Int = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext 0
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        }.getOrDefault(0)
    }

    suspend fun renderPdfPage(
        filePath: String,
        pageIndex: Int,
        targetWidthPx: Int = 1080,
        invertNightMode: Boolean = false,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext null
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex !in 0 until renderer.pageCount) return@runCatching null
                    renderer.openPage(pageIndex).use { page ->
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = targetWidthPx.coerceIn(240, 1800)
                        val h = (w * aspect).toInt().coerceIn(240, 2600)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        if (invertNightMode) {
                            val inverted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            val invCanvas = Canvas(inverted)
                            val invPaint = Paint().apply {
                                colorFilter = ColorMatrixColorFilter(
                                    ColorMatrix(
                                        floatArrayOf(
                                            -0.92f, 0f, 0f, 0f, 236f,
                                            0f, -0.92f, 0f, 0f, 240f,
                                            0f, 0f, -0.88f, 0f, 248f,
                                            0f, 0f, 0f, 1f, 0f,
                                        ),
                                    ),
                                )
                            }
                            invCanvas.drawBitmap(bmp, 0f, 0f, invPaint)
                            bmp.recycle()
                            inverted
                        } else {
                            bmp
                        }
                    }
                }
            }
        }.getOrNull()
    }

    fun openDocumentExternally(context: Context, filePath: String, mimeType: String): Boolean {
        val file = File(filePath)
        if (!file.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, file.name))
            true
        }.getOrDefault(false)
    }

    private fun renderPageThumbnail(context: Context, renderer: PdfRenderer, noteId: String): String? {
        return runCatching {
            renderer.openPage(0).use { page ->
                val thumbW = 280
                val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                val thumbH = (thumbW * aspect).toInt().coerceIn(220, 440)
                val bmp = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
                Canvas(bmp).drawColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val outFile = File(thumbsDir(context), "${noteId}_p0.png")
                FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                bmp.recycle()
                outFile.absolutePath
            }
        }.getOrNull()
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val srcW = opts.outWidth
        val srcH = opts.outHeight
        if (srcW <= 0 || srcH <= 0) return null
        var sample = 1
        while ((srcW / sample) > maxDim * 2 || (srcH / sample) > maxDim * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            if (current.length + word.length + 1 > maxChars && current.isNotEmpty()) {
                lines.add(current.toString())
                current = StringBuilder(word)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }
}
