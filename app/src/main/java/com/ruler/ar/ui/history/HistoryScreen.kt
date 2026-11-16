package com.ruler.ar.ui.history

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruler.ar.data.export.ExportFormat
import com.ruler.ar.domain.format.UnitFormatter
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.MeasurementSession
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.UnitSystem
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassHighlight
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerSlateDark
import com.ruler.ar.ui.theme.RulerSlateSurface
import com.ruler.ar.ui.theme.RulerTextMuted
import com.ruler.ar.ui.theme.RulerTextPrimary
import com.ruler.ar.ui.theme.RulerTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    var unitSystem by remember { mutableStateOf(UnitSystem.METRIC) }

    Scaffold(
        containerColor = RulerObsidian,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = RulerObsidian,
                    titleContentColor = RulerTextPrimary,
                    navigationIconContentColor = RulerTextPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = "Saved Measurements",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (sessions.isNotEmpty()) {
                            Text(
                                text = "${sessions.size} ${if (sessions.size == 1) "session" else "sessions"} recorded",
                                style = MaterialTheme.typography.labelSmall,
                                color = RulerTextSecondary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    UnitTogglePill(
                        unitSystem = unitSystem,
                        onToggle = {
                            unitSystem = if (unitSystem == UnitSystem.METRIC) {
                                UnitSystem.IMPERIAL
                            } else {
                                UnitSystem.METRIC
                            }
                        },
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        }
    ) { padding ->
        if (sessions.isEmpty()) {
            EmptyHistoryState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(sessions, key = { it.id }) { session ->
                    SessionCard(
                        session = session,
                        unitSystem = unitSystem,
                        onExport = { format -> viewModel.exportAndShare(session, format, unitSystem) },
                        onDelete = { viewModel.deleteSession(session.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitTogglePill(
    unitSystem: UnitSystem,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onToggle,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = RulerGlassSurface,
        border = BorderStroke(1.dp, RulerCyan.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.SwapHoriz,
                contentDescription = "Switch Unit System",
                tint = RulerCyan,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = unitSystem.shortLabel,
                style = MaterialTheme.typography.labelMedium,
                color = RulerTextPrimary
            )
        }
    }
}

@Composable
private fun SessionCard(
    session: MeasurementSession,
    unitSystem: UnitSystem,
    onExport: (ExportFormat) -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(session.createdAtMillis) {
        SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US).format(Date(session.createdAtMillis))
    }
    val modeStyle = remember(session.mode) { modeStyleFor(session.mode) }
    val snapshotBitmap by rememberSnapshotBitmap(session.snapshotPath)

    val cardShape = RoundedCornerShape(20.dp)
    val cardGradient = Brush.verticalGradient(
        colors = listOf(RulerGlassSurface, RulerSlateDark)
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(RulerGlassHighlight, RulerGlassBorder)
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 1.dp, brush = borderBrush, shape = cardShape),
        shape = cardShape,
        color = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .background(cardGradient)
                .padding(16.dp)
        ) {
            // Top Row: Mode Pill + Title + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ModeBadgePill(
                            label = session.mode.label,
                            icon = modeStyle.icon,
                            accentColor = modeStyle.accent
                        )
                        if (session.points.isNotEmpty()) {
                            Text(
                                text = "${session.points.size} pts",
                                style = MaterialTheme.typography.labelSmall,
                                color = RulerTextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = session.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = RulerTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.bodySmall,
                        color = RulerTextSecondary
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete measurement",
                        tint = RulerTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Primary Telemetry Readout
            Text(
                text = formatSessionSummary(session, unitSystem),
                style = MaterialTheme.typography.titleLarge,
                color = modeStyle.accent,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Live 2D Floorplan / Shape Mini-Preview + Optional Snapshot Thumbnail
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FloorplanMiniPreview(
                    session = session,
                    accentColor = modeStyle.accent,
                    modifier = Modifier
                        .weight(1f)
                        .height(112.dp)
                )

                if (snapshotBitmap != null) {
                    SnapshotThumbnail(
                        bitmap = snapshotBitmap!!,
                        modifier = Modifier
                            .width(112.dp)
                            .height(112.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Export Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportActionButton(
                    label = "PNG",
                    icon = Icons.Default.Image,
                    onClick = { onExport(ExportFormat.PNG) },
                    modifier = Modifier.weight(1f)
                )
                ExportActionButton(
                    label = "PDF",
                    icon = Icons.Default.PictureAsPdf,
                    onClick = { onExport(ExportFormat.PDF) },
                    modifier = Modifier.weight(1f)
                )
                ExportActionButton(
                    label = "JSON",
                    icon = Icons.Default.DataObject,
                    onClick = { onExport(ExportFormat.JSON) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ModeBadgePill(
    label: String,
    icon: ImageVector,
    accentColor: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun FloorplanMiniPreview(
    session: MeasurementSession,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val previewShape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .clip(previewShape)
            .background(RulerObsidian)
            .border(1.dp, RulerSlateSurface, previewShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawBlueprintGrid()

            val allPoints = buildList {
                addAll(session.points)
                if (isEmpty()) {
                    session.segments.forEach { seg ->
                        add(seg.start)
                        add(seg.end)
                    }
                }
            }

            if (allPoints.isEmpty()) {
                drawLevelReticlePlaceholder(accentColor)
                return@Canvas
            }

            val project = selectProjection(session.mode, allPoints)
            val projectedPoints = allPoints.map(project)
            val projectedSegments = if (session.segments.isNotEmpty()) {
                session.segments.map { project(it.start) to project(it.end) }
            } else if (projectedPoints.size >= 2) {
                buildList {
                    for (i in 0 until projectedPoints.lastIndex) {
                        add(projectedPoints[i] to projectedPoints[i + 1])
                    }
                    if ((session.mode == MeasurementMode.AREA || session.mode == MeasurementMode.RECTANGLE) &&
                        projectedPoints.size >= 3
                    ) {
                        add(projectedPoints.last() to projectedPoints.first())
                    }
                }
            } else {
                emptyList()
            }

            val allProjected = projectedPoints + projectedSegments.flatMap { listOf(it.first, it.second) }
            val minX = allProjected.minOf { it.x }
            val maxX = allProjected.maxOf { it.x }
            val minY = allProjected.minOf { it.y }
            val maxY = allProjected.maxOf { it.y }

            val paddingPx = 14.dp.toPx()
            val usableW = (size.width - paddingPx * 2f).coerceAtLeast(1f)
            val usableH = (size.height - paddingPx * 2f).coerceAtLeast(1f)
            val spanX = (maxX - minX).coerceAtLeast(0.001f)
            val spanY = (maxY - minY).coerceAtLeast(0.001f)
            val scale = minOf(usableW / spanX, usableH / spanY)

            val contentW = spanX * scale
            val contentH = spanY * scale
            val offsetX = paddingPx + (usableW - contentW) / 2f
            val offsetY = paddingPx + (usableH - contentH) / 2f

            fun mapOffset(p: Offset): Offset {
                val x = if (maxX - minX < 0.0005f) size.width / 2f else offsetX + (p.x - minX) * scale
                val y = if (maxY - minY < 0.0005f) size.height / 2f else offsetY + (p.y - minY) * scale
                return Offset(x, y)
            }

            // Fill closed shape for Area / Rectangle
            if ((session.mode == MeasurementMode.AREA || session.mode == MeasurementMode.RECTANGLE) &&
                projectedPoints.size >= 3
            ) {
                val polyPath = Path().apply {
                    val first = mapOffset(projectedPoints.first())
                    moveTo(first.x, first.y)
                    for (i in 1 until projectedPoints.size) {
                        val pt = mapOffset(projectedPoints[i])
                        lineTo(pt.x, pt.y)
                    }
                    close()
                }
                drawPath(path = polyPath, color = accentColor.copy(alpha = 0.16f))
            }

            // Draw segments with soft glow + crisp core
            projectedSegments.forEach { (start, end) ->
                val p1 = mapOffset(start)
                val p2 = mapOffset(end)
                drawLine(
                    color = accentColor.copy(alpha = 0.28f),
                    start = p1,
                    end = p2,
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Draw vertex nodes
            projectedPoints.forEach { pt ->
                val center = mapOffset(pt)
                drawCircle(
                    color = accentColor.copy(alpha = 0.30f),
                    radius = 5.5.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = accentColor,
                    radius = 3.2.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = Color.White,
                    radius = 1.3.dp.toPx(),
                    center = center
                )
            }
        }

        // Subtle corner tag
        Text(
            text = if (session.mode == MeasurementMode.HEIGHT) "ELEVATION" else "2D PLAN",
            style = MaterialTheme.typography.labelSmall,
            color = RulerTextMuted.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SnapshotThumbnail(
    bitmap: ImageBitmap,
    modifier: Modifier = Modifier
) {
    val thumbShape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .clip(thumbShape)
            .border(1.dp, RulerSlateSurface, thumbShape)
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = "AR measurement snapshot",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = RulerObsidian.copy(alpha = 0.75f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
        ) {
            Text(
                text = "AR",
                style = MaterialTheme.typography.labelSmall,
                color = RulerCyan,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ExportActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RulerSlateSurface),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = RulerObsidian.copy(alpha = 0.55f),
            contentColor = RulerTextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RulerCyan,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun EmptyHistoryState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(150.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Concentric radar rings
                drawCircle(
                    color = RulerCyan.copy(alpha = 0.12f),
                    radius = size.minDimension * 0.46f,
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawCircle(
                    color = RulerCyan.copy(alpha = 0.20f),
                    radius = size.minDimension * 0.33f,
                    style = Stroke(width = 1.2.dp.toPx())
                )

                // 3D Isometric Cube
                val dx = 28.dp.toPx()
                val dy = 16.dp.toPx()
                val top = Offset(cx, cy - 34.dp.toPx())
                val upperR = Offset(cx + dx, top.y + dy)
                val upperL = Offset(cx - dx, top.y + dy)
                val centerFront = Offset(cx, top.y + dy * 2f)
                val lowerR = Offset(cx + dx, centerFront.y + dy)
                val lowerL = Offset(cx - dx, centerFront.y + dy)
                val bottom = Offset(cx, centerFront.y + dy * 2f)

                val topFace = Path().apply {
                    moveTo(top.x, top.y)
                    lineTo(upperR.x, upperR.y)
                    lineTo(centerFront.x, centerFront.y)
                    lineTo(upperL.x, upperL.y)
                    close()
                }
                val leftFace = Path().apply {
                    moveTo(upperL.x, upperL.y)
                    lineTo(centerFront.x, centerFront.y)
                    lineTo(bottom.x, bottom.y)
                    lineTo(lowerL.x, lowerL.y)
                    close()
                }
                val rightFace = Path().apply {
                    moveTo(centerFront.x, centerFront.y)
                    lineTo(upperR.x, upperR.y)
                    lineTo(lowerR.x, lowerR.y)
                    lineTo(bottom.x, bottom.y)
                    close()
                }

                drawPath(topFace, color = RulerCyan.copy(alpha = 0.22f))
                drawPath(leftFace, color = RulerGlassSurface)
                drawPath(rightFace, color = RulerSlateDark)

                val edgeStroke = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                drawPath(topFace, color = RulerCyan, style = edgeStroke)
                drawPath(leftFace, color = RulerCyan.copy(alpha = 0.8f), style = edgeStroke)
                drawPath(rightFace, color = RulerCyan.copy(alpha = 0.6f), style = edgeStroke)

                // Center emerald anchor node
                drawCircle(
                    color = RulerEmerald.copy(alpha = 0.35f),
                    radius = 7.dp.toPx(),
                    center = centerFront
                )
                drawCircle(
                    color = RulerEmerald,
                    radius = 3.5.dp.toPx(),
                    center = centerFront
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "No Saved Measurements",
            style = MaterialTheme.typography.titleLarge,
            color = RulerTextPrimary
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Point your camera at a surface, tap to place 3D anchor points, and save your measurements to view floorplans and export reports here.",
            style = MaterialTheme.typography.bodyMedium,
            color = RulerTextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun rememberSnapshotBitmap(snapshotPath: String?): androidx.compose.runtime.State<ImageBitmap?> {
    return produceState<ImageBitmap?>(initialValue = null, key1 = snapshotPath) {
        value = if (snapshotPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val file = File(snapshotPath)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                } else {
                    null
                }
            }
        }
    }
}

private data class ModeVisualStyle(
    val icon: ImageVector,
    val accent: Color
)

private fun modeStyleFor(mode: MeasurementMode): ModeVisualStyle = when (mode) {
    MeasurementMode.TAPE -> ModeVisualStyle(Icons.Default.Straighten, RulerCyan)
    MeasurementMode.AREA -> ModeVisualStyle(Icons.Default.SquareFoot, RulerEmerald)
    MeasurementMode.HEIGHT -> ModeVisualStyle(Icons.Default.Height, RulerAmber)
    MeasurementMode.RECTANGLE -> ModeVisualStyle(Icons.Default.CropSquare, RulerCyan)
    MeasurementMode.LEVEL -> ModeVisualStyle(Icons.Default.Explore, RulerEmerald)
}

private fun formatSessionSummary(session: MeasurementSession, unitSystem: UnitSystem): String {
    return when (session.mode) {
        MeasurementMode.TAPE -> UnitFormatter.formatLength(session.totalLengthMeters, unitSystem)
        MeasurementMode.AREA -> "${UnitFormatter.formatArea(session.areaSqMeters, unitSystem)} • ${
            UnitFormatter.formatLength(session.totalLengthMeters, unitSystem)
        }"
        MeasurementMode.HEIGHT -> UnitFormatter.formatLength(session.heightMeters, unitSystem)
        MeasurementMode.RECTANGLE -> "${UnitFormatter.formatLength(session.rectWidthMeters, unitSystem)} × ${
            UnitFormatter.formatLength(session.rectHeightMeters, unitSystem)
        }"
        MeasurementMode.LEVEL -> "AR Level Log"
    }
}

private fun selectProjection(mode: MeasurementMode, points: List<Point3D>): (Point3D) -> Offset {
    val spanX = points.maxOf { it.x } - points.minOf { it.x }
    val spanY = points.maxOf { it.y } - points.minOf { it.y }
    val spanZ = points.maxOf { it.z } - points.minOf { it.z }

    if (mode == MeasurementMode.HEIGHT || spanY > max(spanX, spanZ) * 1.5f) {
        return if (spanX >= spanZ) {
            { p -> Offset(p.x, -p.y) }
        } else {
            { p -> Offset(p.z, -p.y) }
        }
    }
    return { p -> Offset(p.x, p.z) }
}

private fun DrawScope.drawBlueprintGrid() {
    val step = 18.dp.toPx()
    val gridColor = Color(0x1438BDF8)
    var x = step
    while (x < size.width) {
        drawLine(gridColor, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(gridColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

private fun DrawScope.drawLevelReticlePlaceholder(accentColor: Color) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = size.minDimension * 0.28f
    drawCircle(
        color = accentColor.copy(alpha = 0.25f),
        radius = radius,
        center = center,
        style = Stroke(width = 1.5.dp.toPx())
    )
    drawLine(
        color = accentColor.copy(alpha = 0.35f),
        start = Offset(center.x - radius * 1.4f, center.y),
        end = Offset(center.x + radius * 1.4f, center.y),
        strokeWidth = 1.2.dp.toPx()
    )
    drawLine(
        color = accentColor.copy(alpha = 0.35f),
        start = Offset(center.x, center.y - radius * 1.4f),
        end = Offset(center.x, center.y + radius * 1.4f),
        strokeWidth = 1.2.dp.toPx()
    )
    drawCircle(
        color = accentColor,
        radius = 3.dp.toPx(),
        center = center
    )
}
