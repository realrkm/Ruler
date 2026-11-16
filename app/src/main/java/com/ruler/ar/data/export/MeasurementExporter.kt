package com.ruler.ar.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import com.ruler.ar.domain.format.UnitFormatter
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.MeasurementSession
import com.ruler.ar.domain.model.UnitSystem
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class ExportFormat(val extension: String, val mimeType: String) {
    PNG("png", "image/png"),
    PDF("pdf", "application/pdf"),
    JSON("json", "application/json")
}

@Singleton
class MeasurementExporter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val exportDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    fun export(
        session: MeasurementSession,
        format: ExportFormat,
        unitSystem: UnitSystem
    ): File {
        val safeName = session.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "measurement" }
        val file = File(exportDir, "${safeName}_${session.id.take(6)}.${format.extension}")
        when (format) {
            ExportFormat.JSON -> writeJson(file, session, unitSystem)
            ExportFormat.PNG -> writePng(file, session, unitSystem)
            ExportFormat.PDF -> writePdf(file, session, unitSystem)
        }
        return file
    }

    private fun writeJson(file: File, session: MeasurementSession, unitSystem: UnitSystem) {
        val root = JSONObject().apply {
            put("id", session.id)
            put("name", session.name)
            put("mode", session.mode.name)
            put("unitSystem", unitSystem.name)
            put("createdAtMillis", session.createdAtMillis)
            put("totalLengthMeters", session.totalLengthMeters)
            put("areaSqMeters", session.areaSqMeters)
            put("heightMeters", session.heightMeters)
            put("rectWidthMeters", session.rectWidthMeters)
            put("rectHeightMeters", session.rectHeightMeters)
            put(
                "points",
                JSONArray().apply {
                    session.points.forEach { p ->
                        put(
                            JSONObject().apply {
                                put("id", p.id)
                                put("x", p.x)
                                put("y", p.y)
                                put("z", p.z)
                            }
                        )
                    }
                }
            )
            put(
                "segments",
                JSONArray().apply {
                    session.segments.forEach { s ->
                        put(
                            JSONObject().apply {
                                put("lengthMeters", s.lengthMeters)
                                put("formatted", UnitFormatter.formatLength(s.lengthMeters, unitSystem))
                            }
                        )
                    }
                }
            )
        }
        file.writeText(root.toString(2))
    }

    private fun writePng(file: File, session: MeasurementSession, unitSystem: UnitSystem) {
        val width = 1200
        val height = 1200
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawFloorplan(canvas, width, height, session, unitSystem)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
    }

    private fun writePdf(file: File, session: MeasurementSession, unitSystem: UnitSystem) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(1080, 1440, 1).create()
        val page = doc.startPage(pageInfo)
        drawFloorplan(page.canvas, 1080, 1440, session, unitSystem)
        doc.finishPage(page)
        FileOutputStream(file).use { out ->
            doc.writeTo(out)
        }
        doc.close()
    }

    private fun drawFloorplan(
        canvas: Canvas,
        width: Int,
        height: Int,
        session: MeasurementSession,
        unitSystem: UnitSystem
    ) {
        canvas.drawColor(Color.parseColor("#0F172A"))

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            strokeWidth = 2f
        }
        val step = 60
        for (x in 0..width step step) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height.toFloat(), gridPaint)
        for (y in 0..height step step) canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), gridPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 28f
        }
        val dateText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(session.createdAtMillis))
        canvas.drawText(session.name, 60f, 80f, titlePaint)
        canvas.drawText("${session.mode.label} • $dateText", 60f, 125f, subPaint)

        val summary = buildSummaryLine(session, unitSystem)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 34f
            isFakeBoldText = true
        }
        canvas.drawText(summary, 60f, 180f, accentPaint)

        // Draw 2D top-down (XZ) projection of points
        if (session.points.isNotEmpty()) {
            val minX = session.points.minOf { it.x }
            val maxX = session.points.maxOf { it.x }
            val minZ = session.points.minOf { it.z }
            val maxZ = session.points.maxOf { it.z }
            val spanX = (maxX - minX).coerceAtLeast(0.1f)
            val spanZ = (maxZ - minZ).coerceAtLeast(0.1f)

            val pad = 140f
            val drawW = width - pad * 2
            val drawH = height - 300f - pad
            val scale = minOf(drawW / spanX, drawH / spanZ)

            val offsetX = pad + (drawW - spanX * scale) / 2f
            val offsetY = 240f + (drawH - spanZ * scale) / 2f

            fun toScreen(x: Float, z: Float): Pair<Float, Float> {
                return (offsetX + (x - minX) * scale) to (offsetY + (z - minZ) * scale)
            }

            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#38BDF8")
                strokeWidth = 6f
                style = Paint.Style.STROKE
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2238BDF8")
                style = Paint.Style.FILL
            }
            val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F59E0B")
                style = Paint.Style.FILL
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 26f
                isFakeBoldText = true
            }

            val screenPts = session.points.map { toScreen(it.x, it.z) }
            if (session.mode == MeasurementMode.AREA && screenPts.size >= 3) {
                val path = Path().apply {
                    moveTo(screenPts[0].first, screenPts[0].second)
                    for (i in 1 until screenPts.size) lineTo(screenPts[i].first, screenPts[i].second)
                    close()
                }
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, linePaint)
            }

            session.segments.forEachIndexed { idx, seg ->
                val p1 = toScreen(seg.start.x, seg.start.z)
                val p2 = toScreen(seg.end.x, seg.end.z)
                canvas.drawLine(p1.first, p1.second, p2.first, p2.second, linePaint)
                val mx = (p1.first + p2.first) / 2f
                val my = (p1.second + p2.second) / 2f
                canvas.drawText(
                    UnitFormatter.formatLength(seg.lengthMeters, unitSystem),
                    mx + 10f,
                    my - 10f,
                    labelPaint
                )
            }

            screenPts.forEachIndexed { index, (sx, sy) ->
                canvas.drawCircle(sx, sy, 12f, pointPaint)
                canvas.drawText("P${index + 1}", sx + 16f, sy + 8f, subPaint)
            }
        }
    }

    private fun buildSummaryLine(session: MeasurementSession, unitSystem: UnitSystem): String {
        return when (session.mode) {
            MeasurementMode.TAPE ->
                "Total: ${UnitFormatter.formatLength(session.totalLengthMeters, unitSystem)}"
            MeasurementMode.AREA ->
                "Area: ${UnitFormatter.formatArea(session.areaSqMeters, unitSystem)} | Perimeter: ${
                    UnitFormatter.formatLength(session.totalLengthMeters, unitSystem)
                }"
            MeasurementMode.HEIGHT ->
                "Height: ${UnitFormatter.formatLength(session.heightMeters, unitSystem)}"
            MeasurementMode.RECTANGLE ->
                "${UnitFormatter.formatLength(session.rectWidthMeters, unitSystem)} × ${
                    UnitFormatter.formatLength(session.rectHeightMeters, unitSystem)
                }"
            MeasurementMode.LEVEL -> "AR Level Snapshot"
        }
    }
}
