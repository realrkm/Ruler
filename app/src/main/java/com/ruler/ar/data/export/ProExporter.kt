package com.ruler.ar.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.ruler.ar.domain.export.DxfCadGenerator
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SavedScene
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.serialization.SceneJsonCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class ProExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF Blueprint", "pdf", "application/pdf"),
    PNG("Annotated PNG", "png", "image/png"),
    DXF("AutoCAD DXF", "dxf", "application/dxf"),
    CSV("CSV Schedule", "csv", "text/csv"),
    JSON("JSON Archive", "json", "application/json")
}

@Singleton
class ProExporter @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val exportDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    fun exportScene(
        scene: SavedScene,
        format: ProExportFormat,
        settings: UserSettings
    ): File {
        val safeTitle = scene.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "ruler_scene" }
        val outFile = File(exportDir, "${safeTitle}_${scene.id.take(6)}.${format.extension}")
        when (format) {
            ProExportFormat.DXF -> outFile.writeText(DxfCadGenerator.generateDxf(scene, settings))
            ProExportFormat.CSV -> outFile.writeText(DxfCadGenerator.generateCsv(scene, settings))
            ProExportFormat.JSON -> outFile.writeText(SceneJsonCodec.encodeItems(scene.items, pretty = true))
            ProExportFormat.PNG -> writeBlueprintPng(outFile, scene, settings)
            ProExportFormat.PDF -> writeTechnicalPdf(outFile, scene, settings)
        }
        return outFile
    }

    private fun writeBlueprintPng(file: File, scene: SavedScene, settings: UserSettings) {
        val width = 1400
        val height = 1600
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderTechnicalSheet(canvas, width, height, scene, settings)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
    }

    private fun writeTechnicalPdf(file: File, scene: SavedScene, settings: UserSettings) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(1240, 1754, 1).create()
        val page = doc.startPage(pageInfo)
        renderTechnicalSheet(page.canvas, 1240, 1754, scene, settings)
        doc.finishPage(page)
        FileOutputStream(file).use { out ->
            doc.writeTo(out)
        }
        doc.close()
    }

    private fun renderTechnicalSheet(
        canvas: Canvas,
        width: Int,
        height: Int,
        scene: SavedScene,
        settings: UserSettings
    ) {
        canvas.drawColor(Color.parseColor("#0B1120"))

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            strokeWidth = 2f
        }
        for (x in 0..width step 60) canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height.toFloat(), gridPaint)
        for (y in 0..height step 60) canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), gridPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 26f
        }
        val orangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF6D00")
            textSize = 30f
            isFakeBoldText = true
        }

        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(scene.createdAtMillis))
        canvas.drawText(scene.title, 64f, 84f, titlePaint)
        canvas.drawText("${scene.sourceType.label} • $dateStr • Units: ${settings.lengthUnit.label}", 64f, 126f, subPaint)
        if (scene.notes.isNotBlank()) {
            canvas.drawText("Notes: ${scene.notes}", 64f, 166f, subPaint)
        }

        // Draw 2D CAD Projection Box
        val cadRect = RectF(64f, 200f, width - 64f, 980f)
        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#162033")
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(cadRect, 24f, 24f, panelPaint)
        canvas.drawRoundRect(cadRect, 24f, 24f, borderPaint)

        val allPts = scene.items.flatMap { it.anchorPoints() }
        if (allPts.isNotEmpty()) {
            val useXY = scene.sourceType.name == "PHOTO_RULER"
            val xs = allPts.map { it.x }
            val ys = allPts.map { if (useXY) it.y else it.z }
            val minX = xs.minOrNull() ?: 0f
            val maxX = xs.maxOrNull() ?: 1f
            val minY = ys.minOrNull() ?: 0f
            val maxY = ys.maxOrNull() ?: 1f
            val spanX = (maxX - minX).coerceAtLeast(0.1f)
            val spanY = (maxY - minY).coerceAtLeast(0.1f)

            val pad = 80f
            val availW = cadRect.width() - pad * 2f
            val availH = cadRect.height() - pad * 2f
            val scale = minOf(availW / spanX, availH / spanY)
            val ox = cadRect.left + pad + (availW - spanX * scale) * 0.5f
            val oy = cadRect.top + pad + (availH - spanY * scale) * 0.5f

            fun mapPt(p: Point3D): Pair<Float, Float> {
                val py = if (useXY) p.y else p.z
                return (ox + (p.x - minX) * scale) to (oy + (py - minY) * scale)
            }

            val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FF6D00")
                strokeWidth = 6f
                style = Paint.Style.STROKE
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2BFF6D00")
                style = Paint.Style.FILL
            }
            val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F59E0B")
                style = Paint.Style.FILL
            }
            val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 24f
                isFakeBoldText = true
            }

            for (item in scene.items) {
                val pts = item.anchorPoints()
                if (pts.size >= 3 && (item is SceneItem.PolygonArea || item is SceneItem.Rectangle || item is SceneItem.RoomPlan || item is SceneItem.BoxVolume || item is SceneItem.ExtrudedPolygonVolume)) {
                    val path = Path()
                    val first = mapPt(pts[0])
                    path.moveTo(first.first, first.second)
                    for (i in 1 until pts.size) {
                        val sp = mapPt(pts[i])
                        path.lineTo(sp.first, sp.second)
                    }
                    path.close()
                    canvas.drawPath(path, fillPaint)
                    canvas.drawPath(path, beamPaint)
                } else if (pts.size >= 2) {
                    for (i in 0 until pts.size - 1) {
                        val a = mapPt(pts[i])
                        val b = mapPt(pts[i + 1])
                        canvas.drawLine(a.first, a.second, b.first, b.second, beamPaint)
                    }
                }
                pts.forEach { p ->
                    val (sx, sy) = mapPt(p)
                    canvas.drawCircle(sx, sy, 9f, pinPaint)
                }
                if (pts.isNotEmpty()) {
                    val mid = mapPt(pts.first())
                    canvas.drawText(
                        "${item.label}: ${ProUnitFormatter.summarizeItem(item, settings)}",
                        mid.first + 12f,
                        mid.second - 12f,
                        dimPaint
                    )
                }
            }
        }

        // Optional AR Snapshot Thumbnail in Top-Right of CAD Box
        scene.snapshotPath?.let { path ->
            val snapFile = File(path)
            if (snapFile.exists()) {
                runCatching {
                    val thumb = BitmapFactory.decodeFile(path)
                    if (thumb != null) {
                        val dst = RectF(cadRect.right - 340f, cadRect.top + 24f, cadRect.right - 24f, cadRect.top + 264f)
                        canvas.drawBitmap(thumb, null, dst, null)
                        canvas.drawRect(dst, borderPaint)
                        thumb.recycle()
                    }
                }
            }
        }

        // Itemized Measurement Schedule Table
        var rowY = 1045f
        canvas.drawText("Measurement Schedule (${scene.items.size} items)", 64f, rowY, orangePaint)
        rowY += 46f

        scene.items.take(14).forEachIndexed { idx, item ->
            canvas.drawText(
                "${idx + 1}. ${item.label}  —  ${ProUnitFormatter.summarizeItem(item, settings)}",
                76f,
                rowY,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 26f
                }
            )
            rowY += 40f
        }
    }
}
