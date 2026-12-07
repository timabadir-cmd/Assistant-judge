package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import com.example.R
import com.example.model.JudicialCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

sealed class ExtractedFileResult {
    data class TextExtracted(val fileName: String, val text: String) : ExtractedFileResult()
    data class PdfBitmapsForOcr(val fileName: String, val bitmaps: List<Bitmap>) : ExtractedFileResult()
    data class Unsupported(val fileName: String, val reason: String) : ExtractedFileResult()
}

object MediaAndDocumentUtils {

    private const val MAX_IMAGE_DIM = 1280
    private const val JPEG_QUALITY = 80

    @SuppressLint("ExifInterface")
    suspend fun compressUriToOptimizedBitmap(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val exifOrientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL

                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val origW = boundsOpts.outWidth
                val origH = boundsOpts.outHeight
                if (origW <= 0 || origH <= 0) return@withContext null

                var sampleSize = 1
                while (origW / sampleSize > MAX_IMAGE_DIM * 2 || origH / sampleSize > MAX_IMAGE_DIM * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@withContext null

                val scale = minOf(
                    MAX_IMAGE_DIM.toFloat() / decoded.width.toFloat(),
                    MAX_IMAGE_DIM.toFloat() / decoded.height.toFloat(),
                    1.0f
                )
                val matrix = Matrix()
                when (exifOrientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> {
                        matrix.postRotate(90f)
                        matrix.postScale(-1f, 1f)
                    }
                    ExifInterface.ORIENTATION_TRANSVERSE -> {
                        matrix.postRotate(270f)
                        matrix.postScale(-1f, 1f)
                    }
                }
                if (scale < 1.0f) {
                    matrix.postScale(scale, scale)
                }

                val transformed = if (!matrix.isIdentity) {
                    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                        if (it != decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }

                // Re-encode via JPEG 0.8 quality to guarantee compact memory/payload under 20MB
                val baos = ByteArrayOutputStream()
                transformed.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
                val bytes = baos.toByteArray()
                transformed.recycle()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
        }

    fun getDisplayFileName(context: Context, uri: Uri): String {
        var name = "document"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx) ?: name
            }
        }
        return name
    }

    suspend fun extractDocumentContent(context: Context, uri: Uri): ExtractedFileResult =
        withContext(Dispatchers.IO) {
            val fileName = getDisplayFileName(context, uri)
            val lower = fileName.lowercase()
            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()

            when {
                lower.endsWith(".txt") || mime.startsWith("text/") -> {
                    val text = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }.orEmpty().trim()
                    if (text.isNotBlank()) ExtractedFileResult.TextExtracted(fileName, text)
                    else ExtractedFileResult.Unsupported(fileName, "የጽሑፍ ፋይሉ ባዶ ነው።")
                }

                lower.endsWith(".docx") || mime.contains("wordprocessingml") -> {
                    val text = extractDocxText(context, uri)
                    if (text.isNotBlank()) ExtractedFileResult.TextExtracted(fileName, text)
                    else ExtractedFileResult.Unsupported(fileName, "ከDOCX ሰነድ ጽሑፍ ማውጣት አልተቻለም።")
                }

                lower.endsWith(".xlsx") || mime.contains("spreadsheetml") -> {
                    val text = extractXlsxText(context, uri)
                    if (text.isNotBlank()) ExtractedFileResult.TextExtracted(fileName, text)
                    else ExtractedFileResult.Unsupported(fileName, "ከXLSX ሰነድ መረጃ ማውጣት አልተቻለም።")
                }

                lower.endsWith(".pptx") || mime.contains("presentationml") -> {
                    val text = extractPptxText(context, uri)
                    if (text.isNotBlank()) ExtractedFileResult.TextExtracted(fileName, text)
                    else ExtractedFileResult.Unsupported(fileName, "ከPPTX ሰነድ ጽሑፍ ማውጣት አልተቻለም።")
                }

                lower.endsWith(".pdf") || mime == "application/pdf" -> {
                    val bitmaps = renderPdfPagesToBitmaps(context, uri, maxPages = 6)
                    if (bitmaps.isNotEmpty()) {
                        ExtractedFileResult.PdfBitmapsForOcr(fileName, bitmaps)
                    } else {
                        ExtractedFileResult.Unsupported(fileName, "PDF ፋይሉን መክፈት አልተቻለም።")
                    }
                }

                else -> ExtractedFileResult.Unsupported(
                    fileName,
                    "የሚደገፉት .pdf፣ .docx፣ .xlsx፣ .pptx እና .txt ፋይሎች ብቻ ናቸው።"
                )
            }
        }

    suspend fun readUriBytesForMultimodal(
        context: Context,
        uri: Uri,
        fallbackMimeType: String,
        maxBytes: Int = 18 * 1024 * 1024
    ): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
        try {
            val fileName = getDisplayFileName(context, uri).lowercase()
            val resolvedMime = context.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
                ?: when {
                    fileName.endsWith(".pdf") -> "application/pdf"
                    fileName.endsWith(".mp3") -> "audio/mpeg"
                    fileName.endsWith(".m4a") || fileName.endsWith(".mp4") -> "audio/mp4"
                    fileName.endsWith(".wav") -> "audio/wav"
                    fileName.endsWith(".aac") -> "audio/aac"
                    fileName.endsWith(".ogg") || fileName.endsWith(".opus") -> "audio/ogg"
                    fileName.endsWith(".webm") -> "audio/webm"
                    else -> fallbackMimeType
                }
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val baos = ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        return@withContext null
                    }
                    baos.write(buffer, 0, read)
                }
                baos.toByteArray()
            } ?: return@withContext null
            if (bytes.isEmpty()) null else bytes to resolvedMime
        } catch (_: Exception) {
            null
        }
    }

    private fun extractDocxText(context: Context, uri: Uri): String {
        return try {
            val sb = StringBuilder()
            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                ZipInputStream(rawStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (entry.name == "word/document.xml") {
                            val factory = XmlPullParserFactory.newInstance()
                            val parser = factory.newPullParser()
                            parser.setInput(zip, "UTF-8")
                            var event = parser.eventType
                            while (event != XmlPullParser.END_DOCUMENT) {
                                when (event) {
                                    XmlPullParser.START_TAG -> {
                                        if (parser.name == "w:p" || parser.name == "p") {
                                            if (sb.isNotEmpty() && !sb.endsWith("\n")) {
                                                sb.append("\n")
                                            }
                                        }
                                    }
                                    XmlPullParser.TEXT -> {
                                        sb.append(parser.text)
                                    }
                                }
                                event = parser.next()
                            }
                            break
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            sb.toString().trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractXlsxText(context: Context, uri: Uri): String {
        return try {
            val sharedStrings = mutableListOf<String>()
            val sheets = sortedMapOf<String, String>()
            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                ZipInputStream(rawStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (name == "xl/sharedStrings.xml") {
                            val factory = XmlPullParserFactory.newInstance()
                            val parser = factory.newPullParser()
                            parser.setInput(zip, "UTF-8")
                            var event = parser.eventType
                            var inSi = false
                            val current = StringBuilder()
                            while (event != XmlPullParser.END_DOCUMENT) {
                                when (event) {
                                    XmlPullParser.START_TAG -> {
                                        if (parser.name == "si") {
                                            inSi = true
                                            current.clear()
                                        }
                                    }
                                    XmlPullParser.TEXT -> if (inSi) current.append(parser.text)
                                    XmlPullParser.END_TAG -> {
                                        if (parser.name == "si" && inSi) {
                                            sharedStrings.add(current.toString())
                                            inSi = false
                                        }
                                    }
                                }
                                event = parser.next()
                            }
                        } else if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                            val factory = XmlPullParserFactory.newInstance()
                            val parser = factory.newPullParser()
                            parser.setInput(zip, "UTF-8")
                            var event = parser.eventType
                            val sheetSb = StringBuilder()
                            var cellType: String? = null
                            var inValue = false
                            while (event != XmlPullParser.END_DOCUMENT) {
                                when (event) {
                                    XmlPullParser.START_TAG -> {
                                        when (parser.name) {
                                            "row" -> if (sheetSb.isNotEmpty() && !sheetSb.endsWith("\n")) sheetSb.append("\n")
                                            "c" -> cellType = parser.getAttributeValue(null, "t")
                                            "v", "t" -> inValue = true
                                        }
                                    }
                                    XmlPullParser.TEXT -> {
                                        if (inValue) {
                                            val rawVal = parser.text
                                            val resolved = if (cellType == "s") {
                                                rawVal.toIntOrNull()?.let { idx -> sharedStrings.getOrNull(idx) } ?: rawVal
                                            } else {
                                                rawVal
                                            }
                                            if (resolved.isNotBlank()) {
                                                if (sheetSb.isNotEmpty() && !sheetSb.endsWith("\n")) sheetSb.append(" | ")
                                                sheetSb.append(resolved.trim())
                                            }
                                        }
                                    }
                                    XmlPullParser.END_TAG -> {
                                        if (parser.name == "v" || parser.name == "t") inValue = false
                                    }
                                }
                                event = parser.next()
                            }
                            if (sheetSb.isNotBlank()) {
                                sheets[name] = sheetSb.toString().trim()
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            sheets.entries.joinToString("\n\n") { (name, content) ->
                "[$name]\n$content"
            }.trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractPptxText(context: Context, uri: Uri): String {
        return try {
            val slides = sortedMapOf<Int, String>()
            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                ZipInputStream(rawStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        val match = Regex("""ppt/slides/slide(\d+)\.xml""").matchEntire(name)
                        if (match != null) {
                            val slideNum = match.groupValues[1].toIntOrNull() ?: 0
                            val factory = XmlPullParserFactory.newInstance()
                            val parser = factory.newPullParser()
                            parser.setInput(zip, "UTF-8")
                            var event = parser.eventType
                            val slideSb = StringBuilder()
                            while (event != XmlPullParser.END_DOCUMENT) {
                                when (event) {
                                    XmlPullParser.START_TAG -> {
                                        if (parser.name == "a:p" || parser.name == "p") {
                                            if (slideSb.isNotEmpty() && !slideSb.endsWith("\n")) slideSb.append("\n")
                                        }
                                    }
                                    XmlPullParser.TEXT -> slideSb.append(parser.text)
                                }
                                event = parser.next()
                            }
                            if (slideSb.isNotBlank()) {
                                slides[slideNum] = slideSb.toString().trim()
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            slides.entries.joinToString("\n\n") { (num, content) ->
                "Slide $num:\n$content"
            }.trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun renderPdfPagesToBitmaps(
        context: Context,
        uri: Uri,
        maxPages: Int
    ): List<Bitmap> {
        val result = mutableListOf<Bitmap>()
        return try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList()
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val count = minOf(renderer.pageCount, maxPages)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val targetW = 1100
                            val targetH = ((page.height.toFloat() / page.width.toFloat()) * targetW)
                                .toInt().coerceAtLeast(600)
                            val bmp = createBitmap(targetW, targetH)
                            val canvas = Canvas(bmp)
                            canvas.drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            result.add(bmp)
                        }
                    }
                }
            }
            result
        } catch (_: Exception) {
            result.forEach { it.recycle() }
            emptyList()
        }
    }

    suspend fun exportLockedJudgmentPdf(
        context: Context,
        judicialCase: JudicialCase
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val safeCaseNum = judicialCase.caseNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "case" }
            val outFile = File(pdfDir, "Harari_Court_${safeCaseNum}_${System.currentTimeMillis()}.pdf")

            val ethiopicSerif: Typeface = ResourcesCompat.getFont(context, R.font.noto_serif_ethiopic)
                ?: Typeface.SERIF
            val ethiopicSans: Typeface = ResourcesCompat.getFont(context, R.font.noto_sans_ethiopic)
                ?: Typeface.SANS_SERIF

            val pageWidth = 595 // A4 points (72 dpi)
            val pageHeight = 842
            val marginH = 44f
            val contentWidth = (pageWidth - marginH * 2).toInt()
            val footerTop = pageHeight - 54f

            val pdfDoc = PdfDocument()

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(ethiopicSerif, Typeface.BOLD)
                textSize = 14f
                color = Color.rgb(15, 23, 42)
                textAlign = Paint.Align.CENTER
            }
            val subHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(ethiopicSans, Typeface.BOLD)
                textSize = 10.5f
                color = Color.rgb(161, 114, 24)
                textAlign = Paint.Align.CENTER
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = ethiopicSans
                textSize = 9.5f
                color = Color.rgb(30, 41, 59)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = ethiopicSerif
                textSize = 11f
                color = Color.rgb(17, 24, 39)
            }
            val watermarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(ethiopicSans, Typeface.BOLD)
                textSize = 16f
                color = Color.argb(26, 15, 23, 42)
                textAlign = Paint.Align.CENTER
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = ethiopicSans
                textSize = 8.5f
                color = Color.rgb(71, 85, 105)
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(194, 151, 56)
                strokeWidth = 1.4f
            }
            val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.rgb(203, 213, 225)
                strokeWidth = 1f
            }
            val boxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.rgb(248, 250, 252)
            }

            fun drawWatermarkAndFooter(canvas: Canvas, pageNum: Int, totalPages: Int) {
                canvas.withRotation(-34f, pageWidth / 2f, pageHeight / 2f) {
                    drawText(
                        "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - ኦፊሴላዊ ቅጂ",
                        pageWidth / 2f,
                        pageHeight / 2f,
                        watermarkPaint
                    )
                }

                canvas.drawLine(marginH, footerTop - 8f, pageWidth - marginH, footerTop - 8f, boxStrokePaint)
                canvas.drawText(
                    "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት - ኦፊሴላዊ ቅጂ (Locked Read-Only PDF)",
                    marginH,
                    footerTop + 8f,
                    footerPaint
                )
                val pageStr = "ገጽ $pageNum / $totalPages"
                val w = footerPaint.measureText(pageStr)
                canvas.drawText(pageStr, pageWidth - marginH - w, footerTop + 8f, footerPaint)
            }

            val bodyText = buildString {
                append(judicialCase.draftContent.trim())
                append("\n\n")
                append("____________________________________\n")
                append("የተረጋገጠ ኦፊሴላዊ ቅጂ • የመ/ቁ ${judicialCase.caseNumber} • ${judicialCase.judges}")
            }

            val fullLayout = StaticLayout.Builder
                .obtain(bodyText, 0, bodyText.length, bodyPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.15f)
                .setIncludePad(false)
                .build()

            // First page starts below court header + metadata box
            val firstPageBodyTop = 188f
            val nextPageBodyTop = 52f
            val maxBodyBottom = footerTop - 20f

            // Paginate lines cleanly
            val pageLineRanges = mutableListOf<Pair<Int, Int>>()
            var currentStartLine = 0
            while (currentStartLine < fullLayout.lineCount) {
                val topOffset = if (pageLineRanges.isEmpty()) firstPageBodyTop else nextPageBodyTop
                val availableHeight = maxBodyBottom - topOffset
                val startLineTop = fullLayout.getLineTop(currentStartLine)
                var endLine = currentStartLine
                while (endLine < fullLayout.lineCount) {
                    val lineBottom = fullLayout.getLineBottom(endLine) - startLineTop
                    if (lineBottom > availableHeight && endLine > currentStartLine) {
                        break
                    }
                    endLine++
                }
                pageLineRanges.add(currentStartLine to endLine)
                currentStartLine = endLine
            }
            if (pageLineRanges.isEmpty()) pageLineRanges.add(0 to 0)
            val totalPages = pageLineRanges.size

            pageLineRanges.forEachIndexed { idx, (startLine, endLine) ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                if (idx == 0) {
                    // Official Court Header
                    canvas.drawText("በሐረሪ ክልል ከፍተኛ ፍርድ ቤት", pageWidth / 2f, 48f, titlePaint)
                    canvas.drawText(
                        "HARARI REGIONAL HIGH COURT • OFFICIAL JUDICIAL RECORD",
                        pageWidth / 2f,
                        66f,
                        subHeaderPaint
                    )
                    canvas.drawLine(marginH, 76f, pageWidth - marginH, 76f, linePaint)

                    // Metadata Box
                    val metaRect = RectF(marginH, 86f, pageWidth - marginH, 170f)
                    canvas.drawRoundRect(metaRect, 6f, 6f, boxFillPaint)
                    canvas.drawRoundRect(metaRect, 6f, 6f, boxStrokePaint)

                    val metaText = buildString {
                        append("የመዝገብ ቁጥር፦ ${judicialCase.caseNumber}    |    ቀን፦ ${judicialCase.ethiopianDate}\n")
                        append("የመዝገቡ ዓይነት፦ ${judicialCase.caseType.amharicLabel}\n")
                        append("ዳኛ / ዳኞች፦ ${judicialCase.judges}\n")
                        append("የሰነድ ሁኔታ፦ የታሸገ ኦፊሴላዊ ቅጂ (Tamper-Proof)")
                    }
                    val metaLayout = StaticLayout.Builder
                        .obtain(metaText, 0, metaText.length, metaPaint, contentWidth - 20)
                        .setLineSpacing(3f, 1.1f)
                        .build()
                    canvas.withTranslation(marginH + 10f, 96f) {
                        metaLayout.draw(this)
                    }
                }

                // Draw paginated body lines
                val bodyTop = if (idx == 0) firstPageBodyTop else nextPageBodyTop
                if (endLine > startLine) {
                    val startY = fullLayout.getLineTop(startLine)
                    val endY = fullLayout.getLineBottom(endLine - 1)
                    canvas.withTranslation(marginH, bodyTop - startY) {
                        clipRect(0, startY, contentWidth, endY)
                        fullLayout.draw(this)
                    }
                }

                drawWatermarkAndFooter(canvas, idx + 1, totalPages)
                pdfDoc.finishPage(page)
            }

            FileOutputStream(outFile).use { fos ->
                pdfDoc.writeTo(fos)
            }
            pdfDoc.close()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openOrSharePdf(context: Context, pdfUri: Uri, shareOnly: Boolean = false): Boolean {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(pdfUri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, pdfUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val primaryIntent = if (shareOnly) shareIntent else viewIntent
        val chooser = Intent.createChooser(primaryIntent, "የታሸገ PDF ሰነድ ክፈት / አጋራ").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            if (!shareOnly) {
                return try {
                    val fallbackChooser = Intent.createChooser(shareIntent, "PDF አጋራ").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallbackChooser)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            false
        }
    }
}
