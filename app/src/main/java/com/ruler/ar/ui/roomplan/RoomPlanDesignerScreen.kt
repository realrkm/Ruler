package com.ruler.ar.ui.roomplan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.domain.model.WallOpening
import com.ruler.ar.domain.model.WallOpeningType
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerRed
import com.ruler.ar.ui.theme.RulerSlateDark
import com.ruler.ar.ui.theme.RulerSlateSurface
import com.ruler.ar.ui.theme.RulerTextPrimary
import com.ruler.ar.ui.theme.RulerTextSecondary
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class RoomPreviewTab(val label: String) {
    BLUEPRINT_2D("2D CAD Blueprint"),
    ISOMETRIC_3D("3D Isometric Orbit")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomPlanDesignerScreen(
    roomPlan: SceneItem.RoomPlan,
    settings: UserSettings,
    onUpdateRoomPlan: (openings: List<WallOpening>, ceilingHeightMeters: Float) -> Unit,
    onBack: () -> Unit
) {
    var activeTab by remember { mutableStateOf(RoomPreviewTab.BLUEPRINT_2D) }
    var ceilingHeight by remember(roomPlan.ceilingHeightMeters) {
        mutableFloatStateOf(roomPlan.ceilingHeightMeters.coerceIn(1.2f, 6.0f))
    }
    var openings by remember(roomPlan.openings) { mutableStateOf(roomPlan.openings) }

    var addingOpeningType by remember { mutableStateOf<WallOpeningType?>(null) }
    var selectedWallIndex by remember { mutableIntStateOf(0) }
    var openingWidthInput by remember { mutableStateOf("0.85") }
    var openingHeightInput by remember { mutableStateOf("2.05") }
    var openingOffsetInput by remember { mutableStateOf("0.50") }

    val metrics = remember(roomPlan.floorCorners, ceilingHeight, openings) {
        SpatialGeometryEngine.roomPlanMetrics(roomPlan.floorCorners, ceilingHeight, openings)
    }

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
                        Text(roomPlan.label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Floor ${ProUnitFormatter.formatArea(metrics.floorAreaSqMeters, settings.lengthUnit)} • Net Walls ${ProUnitFormatter.formatArea(metrics.netWallAreaSqMeters, settings.lengthUnit)}",
                            fontSize = 12.sp,
                            color = RulerCyan
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. View Mode Switcher (2D CAD Blueprint vs 3D Isometric Orbit)
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RoomPreviewTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        FilterChip(
                            selected = selected,
                            onClick = { activeTab = tab },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (tab == RoomPreviewTab.BLUEPRINT_2D) Icons.Default.GridOn else Icons.Default.ViewInAr,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = RulerGlassSurface,
                                selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                                selectedLabelColor = Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = RulerGlassBorder,
                                selectedBorderColor = RulerOrange
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Interactive Viewport Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = RulerSlateDark,
                    border = BorderStroke(1.dp, RulerGlassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    when (activeTab) {
                        RoomPreviewTab.BLUEPRINT_2D -> Blueprint2DCanvas(
                            corners = roomPlan.floorCorners,
                            openings = openings,
                            settings = settings
                        )
                        RoomPreviewTab.ISOMETRIC_3D -> Isometric3DRoomCanvas(
                            corners = roomPlan.floorCorners,
                            ceilingHeight = ceilingHeight,
                            openings = openings
                        )
                    }
                }
            }

            // 3. Summary Metrics Grid
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RulerGlassSurface,
                    border = BorderStroke(1.dp, RulerGlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("Room Structural Summary", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricStatCell("Floor Area", ProUnitFormatter.formatArea(metrics.floorAreaSqMeters, settings.lengthUnit), RulerOrange)
                            MetricStatCell("Perimeter", ProUnitFormatter.formatLength(metrics.perimeterMeters, settings), RulerCyan)
                            MetricStatCell("Room Volume", ProUnitFormatter.formatVolume(metrics.volumeCubicMeters, settings.volumeUnit), RulerEmerald)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricStatCell("Gross Walls", ProUnitFormatter.formatArea(metrics.grossWallAreaSqMeters, settings.lengthUnit), RulerTextPrimary)
                            MetricStatCell("Doors/Windows", "-${ProUnitFormatter.formatArea(metrics.openingsAreaSqMeters, settings.lengthUnit)}", RulerAmber)
                            MetricStatCell("Net Paintable", ProUnitFormatter.formatArea(metrics.netWallAreaSqMeters, settings.lengthUnit), RulerEmerald)
                        }

                        // Fine-tune Ceiling Height Slider
                        Text(
                            text = "Ceiling Height: ${ProUnitFormatter.formatLength(ceilingHeight, settings)}",
                            color = RulerTextSecondary,
                            fontSize = 12.sp
                        )
                        Slider(
                            value = ceilingHeight,
                            onValueChange = { h ->
                                ceilingHeight = h
                                onUpdateRoomPlan(openings, h)
                            },
                            valueRange = 1.50f..5.00f,
                            colors = SliderDefaults.colors(
                                thumbColor = RulerOrange,
                                activeTrackColor = RulerOrange
                            )
                        )
                    }
                }
            }

            // 4. Doors & Windows Editor
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RulerGlassSurface,
                    border = BorderStroke(1.dp, RulerGlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Doors & Windows (${openings.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        addingOpeningType = WallOpeningType.DOOR
                                        openingWidthInput = "0.85"
                                        openingHeightInput = "2.05"
                                        openingOffsetInput = "0.40"
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.DoorFront, contentDescription = null, tint = RulerCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ Door", fontSize = 12.sp, color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = {
                                        addingOpeningType = WallOpeningType.WINDOW
                                        openingWidthInput = "1.20"
                                        openingHeightInput = "1.10"
                                        openingOffsetInput = "0.60"
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Window, contentDescription = null, tint = RulerAmber, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ Window", fontSize = 12.sp, color = Color.White)
                                }
                            }
                        }

                        if (openings.isEmpty()) {
                            Text(
                                "Add doors or windows on any wall to compute exact net paintable wall area and CAD symbols.",
                                color = RulerTextSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            openings.forEach { op ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RulerSlateSurface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Column {
                                            Text(
                                                "${op.type.label} on Wall W${op.wallIndex + 1}",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "${ProUnitFormatter.formatLength(op.widthMeters, settings)} × ${ProUnitFormatter.formatLength(op.heightMeters, settings)} (offset ${ProUnitFormatter.formatLength(op.offsetFromWallStartMeters, settings)})",
                                                color = RulerTextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val updated = openings.filterNot { it.id == op.id }
                                                openings = updated
                                                onUpdateRoomPlan(updated, ceilingHeight)
                                            }
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = RulerRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Wall-by-Wall Schedule
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RulerGlassSurface,
                    border = BorderStroke(1.dp, RulerGlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("Wall Schedule", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        metrics.walls.forEach { wall ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Wall W${wall.wallIndex + 1}",
                                    color = RulerOrange,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "Len ${ProUnitFormatter.formatLength(wall.lengthMeters, settings)}  •  Net ${ProUnitFormatter.formatArea(wall.netAreaSqMeters, settings.lengthUnit)}",
                                    color = Color.White,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Door / Window Modal
    if (addingOpeningType != null) {
        val type = addingOpeningType!!
        AlertDialog(
            onDismissRequest = { addingOpeningType = null },
            containerColor = RulerGlassSurface,
            title = { Text("Add ${type.label}", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Select Target Wall:", color = RulerTextSecondary, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(metrics.walls) { w ->
                            FilterChip(
                                selected = selectedWallIndex == w.wallIndex,
                                onClick = { selectedWallIndex = w.wallIndex },
                                label = { Text("W${w.wallIndex + 1} (${ProUnitFormatter.formatLength(w.lengthMeters, settings)})") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = openingWidthInput,
                        onValueChange = { openingWidthInput = it },
                        label = { Text("Width (meters)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = openingHeightInput,
                        onValueChange = { openingHeightInput = it },
                        label = { Text("Height (meters)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = openingOffsetInput,
                        onValueChange = { openingOffsetInput = it },
                        label = { Text("Offset from wall start (meters)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val w = openingWidthInput.toFloatOrNull()?.coerceIn(0.2f, 6.0f) ?: 0.85f
                        val h = openingHeightInput.toFloatOrNull()?.coerceIn(0.2f, ceilingHeight) ?: 2.0f
                        val off = openingOffsetInput.toFloatOrNull()?.coerceAtLeast(0f) ?: 0.3f
                        val newOp = WallOpening(
                            type = type,
                            wallIndex = selectedWallIndex.coerceIn(0, (roomPlan.floorCorners.size - 1).coerceAtLeast(0)),
                            offsetFromWallStartMeters = off,
                            widthMeters = w,
                            heightMeters = h,
                            sillHeightMeters = if (type == WallOpeningType.DOOR) 0f else 0.9f
                        )
                        val updated = openings + newOp
                        openings = updated
                        onUpdateRoomPlan(updated, ceilingHeight)
                        addingOpeningType = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Add ${type.label}")
                }
            },
            dismissButton = {
                TextButton(onClick = { addingOpeningType = null }) {
                    Text("Cancel", color = RulerTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MetricStatCell(label: String, value: String, accent: Color) {
    Column {
        Text(label, color = RulerTextSecondary, fontSize = 11.sp)
        Text(value, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Blueprint2DCanvas(
    corners: List<Point3D>,
    openings: List<WallOpening>,
    settings: UserSettings
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, panChange, zoomChange, _ ->
                    zoom = (zoom * zoomChange).coerceIn(0.6f, 4.0f)
                    pan += panChange
                }
            }
    ) {
        // Blueprint Grid
        val step = 36f
        var gx = 0f
        while (gx <= size.width) {
            drawLine(Color(0xFF1E293B), Offset(gx, 0f), Offset(gx, size.height), 1f)
            gx += step
        }
        var gy = 0f
        while (gy <= size.height) {
            drawLine(Color(0xFF1E293B), Offset(0f, gy), Offset(size.width, gy), 1f)
            gy += step
        }

        if (corners.size < 2) return@Canvas

        val minX = corners.minOf { it.x }
        val maxX = corners.maxOf { it.x }
        val minZ = corners.minOf { it.z }
        val maxZ = corners.maxOf { it.z }
        val spanX = (maxX - minX).coerceAtLeast(0.2f)
        val spanZ = (maxZ - minZ).coerceAtLeast(0.2f)

        val pad = 56.dp.toPx()
        val baseScale = minOf((size.width - pad * 2f) / spanX, (size.height - pad * 2f) / spanZ)
        val scale = baseScale * zoom
        val originX = (size.width - spanX * scale) * 0.5f + pan.x
        val originY = (size.height - spanZ * scale) * 0.5f + pan.y

        fun toBp(p: Point3D): Offset = Offset(
            x = originX + (p.x - minX) * scale,
            y = originY + (p.z - minZ) * scale
        )

        val screenPts = corners.map(::toBp)

        // Floor fill
        if (screenPts.size >= 3) {
            val floorPath = Path().apply {
                moveTo(screenPts[0].x, screenPts[0].y)
                for (i in 1 until screenPts.size) lineTo(screenPts[i].x, screenPts[i].y)
                close()
            }
            drawPath(floorPath, color = RulerOrange.copy(alpha = 0.14f))
        }

        val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 26f
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }

        // Walls + Door/Window architectural CAD symbols
        for (i in corners.indices) {
            val a3 = corners[i]
            val b3 = corners[(i + 1) % corners.size]
            val a = screenPts[i]
            val b = screenPts[(i + 1) % screenPts.size]

            drawLine(RulerOrange, a, b, strokeWidth = 7f, cap = StrokeCap.Round)

            val wallLen = SpatialGeometryEngine.distance(a3, b3).coerceAtLeast(0.05f)
            val wallOpenings = openings.filter { it.wallIndex == i }
            for (op in wallOpenings) {
                val t0 = (op.offsetFromWallStartMeters / wallLen).coerceIn(0f, 1f)
                val t1 = ((op.offsetFromWallStartMeters + op.widthMeters) / wallLen).coerceIn(0f, 1f)
                val p0 = Offset(a.x + (b.x - a.x) * t0, a.y + (b.y - a.y) * t0)
                val p1 = Offset(a.x + (b.x - a.x) * t1, a.y + (b.y - a.y) * t1)
                val symColor = if (op.type == WallOpeningType.DOOR) RulerCyan else RulerAmber

                // Mask wall behind opening and draw architectural symbol
                drawLine(RulerSlateDark, p0, p1, strokeWidth = 9f)
                drawLine(symColor, p0, p1, strokeWidth = if (op.type == WallOpeningType.WINDOW) 4f else 2.5f)
                if (op.type == WallOpeningType.DOOR) {
                    val radius = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                    if (radius > 6f) {
                        val startAngleDeg = Math.toDegrees(atan2((p1.y - p0.y).toDouble(), (p1.x - p0.x).toDouble())).toFloat()
                        drawArc(
                            color = RulerCyan,
                            startAngle = startAngleDeg - 90f,
                            sweepAngle = 90f,
                            useCenter = true,
                            topLeft = Offset(p0.x - radius, p0.y - radius),
                            size = Size(radius * 2f, radius * 2f),
                            style = Stroke(width = 2.2f)
                        )
                    }
                }
            }

            val mid = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
            val text = "W${i + 1} ${ProUnitFormatter.formatLength(wallLen, settings)}"
            drawContext.canvas.nativeCanvas.drawText(text, mid.x, mid.y - 12f, labelPaint)
        }

        screenPts.forEach { pt ->
            drawCircle(RulerAmber, radius = 7f, center = pt)
            drawCircle(Color.White, radius = 3f, center = pt)
        }
    }
}

@Composable
private fun Isometric3DRoomCanvas(
    corners: List<Point3D>,
    ceilingHeight: Float,
    openings: List<WallOpening>
) {
    var yawDeg by remember { mutableFloatStateOf(38f) }
    var pitchDeg by remember { mutableFloatStateOf(28f) }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    yawDeg = (yawDeg + drag.x * 0.45f) % 360f
                    pitchDeg = (pitchDeg + drag.y * 0.30f).coerceIn(8f, 75f)
                }
            }
    ) {
        if (corners.size < 3) return@Canvas

        val cx = corners.sumOf { it.x.toDouble() }.toFloat() / corners.size
        val cz = corners.sumOf { it.z.toDouble() }.toFloat() / corners.size
        val baseY = corners.minOf { it.y }
        val maxSpan = maxOf(
            corners.maxOf { it.x } - corners.minOf { it.x },
            corners.maxOf { it.z } - corners.minOf { it.z },
            ceilingHeight
        ).coerceAtLeast(0.5f)

        val scale = (size.minDimension * 0.58f) / maxSpan
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val pitchRad = Math.toRadians(pitchDeg.toDouble())
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()

        fun projIso(p: Point3D): Offset {
            val rx = p.x - cx
            val ry = (p.y - baseY) - ceilingHeight * 0.45f
            val rz = p.z - cz

            val x1 = rx * cosY - rz * sinY
            val z1 = rx * sinY + rz * cosY
            val y2 = ry * cosP - z1 * sinP

            return Offset(
                x = size.width * 0.5f + x1 * scale,
                y = size.height * 0.52f - y2 * scale
            )
        }

        val floor2D = corners.map(::projIso)
        val ceilCorners = corners.map { it.copy(y = it.y + ceilingHeight) }
        val ceil2D = ceilCorners.map(::projIso)

        // Shaded floor
        val floorPath = Path().apply {
            moveTo(floor2D[0].x, floor2D[0].y)
            for (i in 1 until floor2D.size) lineTo(floor2D[i].x, floor2D[i].y)
            close()
        }
        drawPath(floorPath, color = RulerCyan.copy(alpha = 0.12f))

        // Translucent walls + 3D openings
        for (i in corners.indices) {
            val next = (i + 1) % corners.size
            val wallPath = Path().apply {
                moveTo(floor2D[i].x, floor2D[i].y)
                lineTo(floor2D[next].x, floor2D[next].y)
                lineTo(ceil2D[next].x, ceil2D[next].y)
                lineTo(ceil2D[i].x, ceil2D[i].y)
                close()
            }
            drawPath(wallPath, color = RulerOrange.copy(alpha = 0.14f))
            drawLine(RulerOrange, floor2D[i], floor2D[next], 5f, cap = StrokeCap.Round)
            drawLine(RulerOrange.copy(alpha = 0.8f), ceil2D[i], ceil2D[next], 3.5f, cap = StrokeCap.Round)
            drawLine(RulerOrange.copy(alpha = 0.8f), floor2D[i], ceil2D[i], 3.5f, cap = StrokeCap.Round)

            // Draw 3D openings on this wall
            val ws = corners[i]
            val we = corners[next]
            val wLen = SpatialGeometryEngine.distance(ws, we).coerceAtLeast(0.05f)
            val ux = (we.x - ws.x) / wLen
            val uy = (we.y - ws.y) / wLen
            val uz = (we.z - ws.z) / wLen

            for (op in openings.filter { it.wallIndex == i }) {
                val s0 = op.offsetFromWallStartMeters.coerceIn(0f, wLen)
                val s1 = (op.offsetFromWallStartMeters + op.widthMeters).coerceIn(0f, wLen)
                val y0 = op.sillHeightMeters
                val y1 = op.sillHeightMeters + op.heightMeters

                val q0 = projIso(Point3D(ws.x + ux * s0, ws.y + uy * s0 + y0, ws.z + uz * s0))
                val q1 = projIso(Point3D(ws.x + ux * s1, ws.y + uy * s1 + y0, ws.z + uz * s1))
                val q2 = projIso(Point3D(ws.x + ux * s1, ws.y + uy * s1 + y1, ws.z + uz * s1))
                val q3 = projIso(Point3D(ws.x + ux * s0, ws.y + uy * s0 + y1, ws.z + uz * s0))

                val opColor = if (op.type == WallOpeningType.DOOR) RulerCyan else RulerAmber
                val opPath = Path().apply {
                    moveTo(q0.x, q0.y); lineTo(q1.x, q1.y); lineTo(q2.x, q2.y); lineTo(q3.x, q3.y); close()
                }
                drawPath(opPath, color = opColor.copy(alpha = 0.25f))
                drawPath(opPath, color = opColor, style = Stroke(width = 3f))
            }
        }
    }
}
