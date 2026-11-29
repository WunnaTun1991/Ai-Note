package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.NoteEntity
import java.io.File
import java.io.FileOutputStream

enum class ExportFormat(val extension: String, val mimeType: String) {
    TXT("txt", "text/plain"),
    PDF("pdf", "application/pdf"),
    CSV("csv", "text/csv")
}

object NoteExporter {

    fun exportAndShare(
        context: Context,
        notes: List<NoteEntity>,
        format: ExportFormat,
        fileBaseName: String
    ): Result<Uri> {
        return runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = fileBaseName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "ai_note_export" }
            val outFile = File(exportDir, "$safeName.${format.extension}")
            FileOutputStream(outFile).use { fos ->
                when (format) {
                    ExportFormat.TXT -> fos.write(buildTxtContent(notes).toByteArray(Charsets.UTF_8))
                    ExportFormat.CSV -> fos.write(buildCsvContent(notes).toByteArray(Charsets.UTF_8))
                    ExportFormat.PDF -> writePdf(context, notes, fos)
                }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, safeName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, "Export ${format.extension.uppercase()}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            uri
        }
    }

    fun writeToUri(
        context: Context,
        uri: Uri,
        notes: List<NoteEntity>,
        format: ExportFormat
    ): Result<Unit> {
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                when (format) {
                    ExportFormat.TXT -> out.write(buildTxtContent(notes).toByteArray(Charsets.UTF_8))
                    ExportFormat.CSV -> out.write(buildCsvContent(notes).toByteArray(Charsets.UTF_8))
                    ExportFormat.PDF -> writePdf(context, notes, out)
                }
            } ?: error("Unable to open destination file stream")
        }
    }

    fun sharePlainText(context: Context, title: String, content: String) {
        val text = if (title.isNotBlank()) "$title\n\n$content" else content
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, title.ifBlank { "AI Note" }).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun buildTxtContent(notes: List<NoteEntity>): String {
        return buildString {
            notes.forEachIndexed { idx, note ->
                if (idx > 0) append("\n\n========================================\n\n")
                append(note.title.ifBlank { "Untitled Note" }).append("\n")
                append("Category: ${note.category} | Updated: ${AppLocale.formatDateTime(note.updatedAtMillis)}\n")
                if (note.calculatedTotal != null) {
                    append("Calculated Total: ${note.calculatedTotal}\n")
                }
                append("----------------------------------------\n")
                append(note.content)
            }
        }
    }

    fun buildCsvContent(notes: List<NoteEntity>): String {
        fun esc(v: String): String = "\"${v.replace("\"", "\"\"")}\""
        return buildString {
            // UTF-8 BOM for proper Myanmar Unicode display in Excel/Sheets
            append('\uFEFF')
            append("id,title,category,calculatedTotal,pinned,favorite,createdAt,updatedAt,content\n")
            notes.forEach { n ->
                append(
                    listOf(
                        esc(n.id),
                        esc(n.title),
                        esc(n.category),
                        esc(n.calculatedTotal?.toString() ?: ""),
                        n.pinned.toString(),
                        n.favorite.toString(),
                        esc(AppLocale.formatDateTime(n.createdAtMillis)),
                        esc(AppLocale.formatDateTime(n.updatedAtMillis)),
                        esc(n.content)
                    ).joinToString(",")
                ).append("\n")
            }
        }
    }

    private fun writePdf(
        context: Context,
        notes: List<NoteEntity>,
        outputStream: java.io.OutputStream
    ) {
        val document = PdfDocument()
        val typeface = ResourcesCompat.getFont(context, R.font.noto_sans_myanmar)
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44
        val contentWidth = pageWidth - margin * 2

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F504A")
            textSize = 18f
            isFakeBoldText = true
            this.typeface = typeface
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 10.5f
            this.typeface = typeface
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 12.5f
            this.typeface = typeface
        }

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var y = margin.toFloat()

        fun nextPage() {
            document.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            y = margin.toFloat()
        }

        fun drawStaticText(text: String, paint: TextPaint) {
            if (text.isEmpty()) return
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.15f)
                .build()
            for (lineIdx in 0 until layout.lineCount) {
                val lineHeight = (layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)).toFloat()
                if (y + lineHeight > pageHeight - margin) {
                    nextPage()
                }
                val start = layout.getLineStart(lineIdx)
                val end = layout.getLineEnd(lineIdx)
                val lineStr = text.substring(start, end).trimEnd('\n')
                canvas.drawText(lineStr, margin.toFloat(), y - layout.getLineAscent(lineIdx), paint)
                y += lineHeight
            }
        }

        notes.forEachIndexed { idx, note ->
            if (idx > 0) {
                y += 18f
                if (y > pageHeight - margin - 60) nextPage()
            }
            drawStaticText(note.title.ifBlank { "Untitled Note" }, titlePaint)
            y += 4f
            val totalStr = note.calculatedTotal?.let { " | Total: $it" } ?: ""
            drawStaticText("${note.category} • ${AppLocale.formatDateTime(note.updatedAtMillis)}$totalStr", metaPaint)
            y += 8f
            drawStaticText(note.content, bodyPaint)
            y += 12f
        }

        document.finishPage(page)
        document.writeTo(outputStream)
        document.close()
    }
}
