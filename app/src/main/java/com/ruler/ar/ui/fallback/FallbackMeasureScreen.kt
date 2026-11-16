package com.ruler.ar.ui.fallback

import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ruler.ar.domain.format.UnitFormatter
import com.ruler.ar.domain.math.TrigCalculator
import com.ruler.ar.domain.model.LevelReading
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.UnitSystem
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerOrangeGlow
import com.ruler.ar.ui.theme.RulerTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class FallbackMode(val label: String) {
    TRIG_HEIGHT("Trig Dist/Height"),
    REF_2D("2D Reference"),
    SPIRIT_LEVEL("Camera Level")
}

private enum class ReferencePreset(val label: String, val meters: Float) {
    CREDIT_CARD("Credit Card (85.6mm)", 0.0856f),
    A4_SHORT("A4 Width (210mm)", 0.210f),
    A4_LONG("A4 Height (297mm)", 0.297f),
    ONE_METER("1m Reference", 1.0f)
}

@Composable
fun FallbackMeasureScreen(
    unitSystem: UnitSystem,
    levelReading: LevelReading,
    arAvailableForRetry: Boolean,
    onToggleUnit: () -> Unit,
    onOpenHistory: () -> Unit,
    onRetryAr: () -> Unit,
    onSaveFallback: (
        name: String,
        mode: MeasurementMode,
        points: List<Point3D>,
        totalLengthMeters: Float,
        areaSqMeters: Float,
        heightMeters: Float
    ) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var fallbackMode by remember { mutableStateOf(FallbackMode.TRIG_HEIGHT) }

    // Trig mode state
    var cameraHeightMeters by remember { mutableFloatStateOf(1.45f) }
    var lockedDistanceMeters by remember { mutableStateOf<Float?>(null) }
    var lockedHeightMeters by remember { mutableStateOf<Float?>(null) }
    var trigLineStart by remember { mutableStateOf<Offset?>(null) }
    var trigLineEnd by remember { mutableStateOf<Offset?>(null) }

    // 2D Reference mode state
    var selectedPreset by remember { mutableStateOf(ReferencePreset.CREDIT_CARD) }
    val refPoints = remember { mutableStateListOf<Offset>() }
    val measurePoints = remember { mutableStateListOf<Offset>() }

    val metersPerPixel = remember(refPoints.size, selectedPreset) {
        if (refPoints.size == 2) {
            TrigCalculator.metersPerPixelFromReference(
                knownMeters = selectedPreset.meters,
                x1 = refPoints[0].x,
                y1 = refPoints[0].y,
                x2 = refPoints[1].x,
                y2 = refPoints[1].y
            )
        } else null
    }

    val depressionDeg = -levelReading.cameraElevationDegrees
    val liveGroundDist = TrigCalculator.groundDistanceFromDepression(cameraHeightMeters, depressionDeg)
    val liveHeight = lockedDistanceMeters?.let { dist ->
        TrigCalculator.heightFromElevation(dist, cameraHeightMeters, levelReading.cameraElevationDegrees)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Live CameraX Preview (works on all Android phones without ARCore)
        CameraXPreview(modifier = Modifier.fillMaxSize())

        // Interactive 2D Overlay
        when (fallbackMode) {
            FallbackMode.TRIG_HEIGHT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    trigLineStart = start
                                    trigLineEnd = start
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    trigLineEnd = change.position
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(RulerCyan, radius = 24f, center = c, style = Stroke(3f))
                        drawLine(RulerCyan, Offset(c.x - 32f, c.y), Offset(c.x + 32f, c.y), 2.5f)
                        drawLine(RulerCyan, Offset(c.x, c.y - 32f), Offset(c.x, c.y + 32f), 2.5f)

                        val start = trigLineStart
                        val end = trigLineEnd
                        if (start != null && end != null) {
                            drawLine(
                                color = RulerOrangeGlow,
                                start = start,
                                end = end,
                                strokeWidth = 18f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = RulerOrange,
                                start = start,
                                end = end,
                                strokeWidth = 8f,
                                cap = StrokeCap.Round
                            )
                            drawCircle(RulerOrange, radius = 14f, center = start)
                            drawCircle(Color.White, radius = 6f, center = start)
                            drawCircle(RulerOrange, radius = 14f, center = end)
                            drawCircle(Color.White, radius = 6f, center = end)
                        }
                    }

                    val start = trigLineStart
                    val end = trigLineEnd
                    if (start != null && end != null) {
                        val midX = (start.x + end.x) / 2f
                        val midY = (start.y + end.y) / 2f
                        val label = buildString {
                            val d = lockedDistanceMeters ?: liveGroundDist
                            val h = lockedHeightMeters ?: liveHeight
                            if (h != null) append("H: ${UnitFormatter.formatLength(h, unitSystem)}")
                            else if (d != null) append("Dist: ${UnitFormatter.formatLength(d, unitSystem)}")
                            else append("Drawn Line")
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RulerGlassSurface,
                            border = BorderStroke(1.dp, RulerOrange),
                            modifier = Modifier.offset {
                                IntOffset((midX - 60f).roundToInt(), (midY - 36f).roundToInt())
                            }
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            FallbackMode.REF_2D -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(metersPerPixel, refPoints.size) {
                                detectTapGestures { offset ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (refPoints.size < 2) {
                                        refPoints.add(offset)
                                    } else {
                                        measurePoints.add(offset)
                                    }
                                }
                            }
                            .pointerInput(metersPerPixel, refPoints.size) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (refPoints.size < 2) {
                                            refPoints.clear()
                                            refPoints.add(start)
                                            refPoints.add(start)
                                        } else {
                                            measurePoints.add(start)
                                            measurePoints.add(start)
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if (refPoints.size == 2 && measurePoints.isEmpty()) {
                                            refPoints[1] = change.position
                                        } else if (measurePoints.isNotEmpty()) {
                                            measurePoints[measurePoints.lastIndex] = change.position
                                        }
                                    }
                                )
                            }
                    ) {
                        if (refPoints.size == 2) {
                            drawLine(RulerAmber, refPoints[0], refPoints[1], strokeWidth = 5f, cap = StrokeCap.Round)
                        }
                        refPoints.forEach { pt ->
                            drawCircle(RulerAmber, radius = 12f, center = pt)
                        }

                        for (i in 0 until measurePoints.size - 1) {
                            drawLine(
                                color = RulerOrangeGlow,
                                start = measurePoints[i],
                                end = measurePoints[i + 1],
                                strokeWidth = 18f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = RulerOrange,
                                start = measurePoints[i],
                                end = measurePoints[i + 1],
                                strokeWidth = 8f,
                                cap = StrokeCap.Round
                            )
                        }
                        measurePoints.forEach { pt ->
                            drawCircle(RulerOrange, radius = 13f, center = pt)
                            drawCircle(Color.White, radius = 5f, center = pt)
                        }
                    }

                    val mpp = metersPerPixel
                    if (mpp != null && measurePoints.size >= 2) {
                        for (i in 0 until measurePoints.size - 1) {
                            val p1 = measurePoints[i]
                            val p2 = measurePoints[i + 1]
                            val dist = TrigCalculator.distance2DMeters(p1.x, p1.y, p2.x, p2.y, mpp)
                            val midX = (p1.x + p2.x) / 2f
                            val midY = (p1.y + p2.y) / 2f
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RulerGlassSurface,
                                border = BorderStroke(1.dp, RulerOrange),
                                modifier = Modifier.offset {
                                    IntOffset((midX - 45f).roundToInt(), (midY - 30f).roundToInt())
                                }
                            ) {
                                Text(
                                    text = UnitFormatter.formatLength(dist, unitSystem),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            FallbackMode.SPIRIT_LEVEL -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val activeColor = if (levelReading.isLevel || levelReading.isPlumb) RulerEmerald else RulerAmber
                    Canvas(modifier = Modifier.size(220.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(activeColor.copy(alpha = 0.85f), radius = size.minDimension / 2f, style = Stroke(4f))
                        rotate(degrees = -levelReading.rollDegrees, pivot = c) {
                            drawLine(activeColor, Offset(20f, c.y), Offset(size.width - 20f, c.y), 5f, cap = StrokeCap.Round)
                        }
                        val offsetY = (levelReading.pitchDegrees.coerceIn(-45f, 45f) / 45f) * (size.minDimension / 3f)
                        drawCircle(activeColor, radius = 13f, center = Offset(c.x, c.y + offsetY))
                    }
                }
            }
        }

        // Top HUD Bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = RulerGlassSurface,
                    modifier = Modifier.border(1.dp, RulerGlassBorder, RoundedCornerShape(20.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(RulerAmber)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Camera + IMU Mode", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (arAvailableForRetry) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = RulerGlassSurface,
                            modifier = Modifier
                                .border(1.dp, RulerCyan.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                .clickable(onClick = onRetryAr)
                        ) {
                            Text(
                                "Try AR",
                                color = RulerCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = RulerGlassSurface,
                        modifier = Modifier
                            .border(1.dp, RulerGlassBorder, RoundedCornerShape(20.dp))
                            .clickable(onClick = onToggleUnit)
                    ) {
                        Text(
                            unitSystem.shortLabel,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = RulerGlassSurface,
                        modifier = Modifier.border(1.dp, RulerGlassBorder, CircleShape)
                    ) {
                        IconButton(onClick = onOpenHistory, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.History, contentDescription = "History", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Headline Readout Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = RulerGlassSurface,
                modifier = Modifier.border(1.dp, RulerGlassBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    val headline = when (fallbackMode) {
                        FallbackMode.TRIG_HEIGHT -> {
                            val dStr = (lockedDistanceMeters ?: liveGroundDist)?.let {
                                UnitFormatter.formatLength(it, unitSystem)
                            } ?: "Aim down at floor"
                            val hStr = (lockedHeightMeters ?: liveHeight)?.let {
                                "  •  H: ${UnitFormatter.formatLength(it, unitSystem)}"
                            } ?: ""
                            "Dist: $dStr$hStr"
                        }
                        FallbackMode.REF_2D -> {
                            when {
                                refPoints.size < 2 -> "Tap 2 ends of ${selectedPreset.label}"
                                measurePoints.size < 2 -> "Calibrated! Tap 2+ points to measure"
                                else -> {
                                    val mpp = metersPerPixel ?: 0f
                                    var total = 0f
                                    for (i in 0 until measurePoints.size - 1) {
                                        total += TrigCalculator.distance2DMeters(
                                            measurePoints[i].x,
                                            measurePoints[i].y,
                                            measurePoints[i + 1].x,
                                            measurePoints[i + 1].y,
                                            mpp
                                        )
                                    }
                                    val area = if (measurePoints.size >= 3) {
                                        TrigCalculator.polygonArea2DSqMeters(
                                            measurePoints.map { it.x to it.y },
                                            mpp
                                        )
                                    } else 0f
                                    if (area > 0f) {
                                        "${UnitFormatter.formatLength(total, unitSystem)}  •  ${UnitFormatter.formatArea(area, unitSystem)}"
                                    } else {
                                        UnitFormatter.formatLength(total, unitSystem)
                                    }
                                }
                            }
                        }
                        FallbackMode.SPIRIT_LEVEL -> {
                            String.format(
                                Locale.US,
                                "Roll %.1f°  •  Pitch %.1f°",
                                levelReading.rollDegrees,
                                levelReading.pitchDegrees
                            )
                        }
                    }
                    Text(headline, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (fallbackMode == FallbackMode.TRIG_HEIGHT) {
                        Text(
                            String.format(Locale.US, "Aim angle: %.1f°  •  Cam height: %s", levelReading.cameraElevationDegrees, UnitFormatter.formatLength(cameraHeightMeters, unitSystem)),
                            color = RulerTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Bottom Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (fallbackMode == FallbackMode.TRIG_HEIGHT) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = RulerGlassSurface,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .border(1.dp, RulerGlassBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            "Camera Height: ${UnitFormatter.formatLength(cameraHeightMeters, unitSystem)}",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Slider(
                            value = cameraHeightMeters,
                            onValueChange = { cameraHeightMeters = it },
                            valueRange = 0.5f..2.2f,
                            colors = SliderDefaults.colors(thumbColor = RulerCyan, activeTrackColor = RulerCyan)
                        )
                    }
                }
            } else if (fallbackMode == FallbackMode.REF_2D) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    items(ReferencePreset.entries) { preset ->
                        FilterChip(
                            selected = preset == selectedPreset,
                            onClick = { selectedPreset = preset },
                            label = { Text(preset.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = RulerGlassSurface,
                                labelColor = Color.White,
                                selectedContainerColor = RulerAmber,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                items(FallbackMode.entries) { mode ->
                    FilterChip(
                        selected = mode == fallbackMode,
                        onClick = { fallbackMode = mode },
                        label = { Text(mode.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RulerGlassSurface,
                            labelColor = Color.White,
                            selectedContainerColor = RulerCyan,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (fallbackMode) {
                    FallbackMode.TRIG_HEIGHT -> {
                        Button(
                            onClick = {
                                lockedDistanceMeters = liveGroundDist
                                lockedHeightMeters = null
                            },
                            enabled = liveGroundDist != null,
                            colors = ButtonDefaults.buttonColors(containerColor = RulerCyan, contentColor = Color.Black)
                        ) {
                            Text("Mark Base")
                        }
                        Button(
                            onClick = { lockedHeightMeters = liveHeight },
                            enabled = lockedDistanceMeters != null && liveHeight != null,
                            colors = ButtonDefaults.buttonColors(containerColor = RulerEmerald, contentColor = Color.Black)
                        ) {
                            Text("Mark Top")
                        }
                        IconButton(onClick = {
                            val d = lockedDistanceMeters ?: 0f
                            val h = lockedHeightMeters ?: 0f
                            if (d > 0f || h > 0f) {
                                val ts = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())
                                onSaveFallback(
                                    "Trig $ts",
                                    MeasurementMode.HEIGHT,
                                    listOf(Point3D(0f, 0f, 0f), Point3D(d, h, 0f)),
                                    d,
                                    0f,
                                    h
                                )
                            }
                        }) {
                            Icon(Icons.Default.Save, contentDescription = "Save", tint = RulerEmerald)
                        }
                    }

                    FallbackMode.REF_2D -> {
                        IconButton(onClick = {
                            if (measurePoints.isNotEmpty()) measurePoints.removeAt(measurePoints.lastIndex)
                            else if (refPoints.isNotEmpty()) refPoints.removeAt(refPoints.lastIndex)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = Color.White)
                        }
                        IconButton(onClick = {
                            refPoints.clear()
                            measurePoints.clear()
                        }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Clear", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                val mpp = metersPerPixel ?: return@IconButton
                                if (measurePoints.size >= 2) {
                                    val pts3d = measurePoints.map { Point3D(it.x * mpp, 0f, it.y * mpp) }
                                    var total = 0f
                                    for (i in 0 until measurePoints.size - 1) {
                                        total += TrigCalculator.distance2DMeters(
                                            measurePoints[i].x,
                                            measurePoints[i].y,
                                            measurePoints[i + 1].x,
                                            measurePoints[i + 1].y,
                                            mpp
                                        )
                                    }
                                    val area = if (measurePoints.size >= 3) {
                                        TrigCalculator.polygonArea2DSqMeters(measurePoints.map { it.x to it.y }, mpp)
                                    } else 0f
                                    val ts = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())
                                    onSaveFallback(
                                        "2D Ref $ts",
                                        if (area > 0f) MeasurementMode.AREA else MeasurementMode.TAPE,
                                        pts3d,
                                        total,
                                        area,
                                        0f
                                    )
                                }
                            },
                            enabled = metersPerPixel != null && measurePoints.size >= 2
                        ) {
                            Icon(Icons.Default.Save, contentDescription = "Save", tint = RulerEmerald)
                        }
                    }

                    FallbackMode.SPIRIT_LEVEL -> {
                        Button(
                            onClick = {
                                val ts = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())
                                onSaveFallback("Level $ts", MeasurementMode.LEVEL, emptyList(), 0f, 0f, 0f)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RulerEmerald, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Log Level")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraXPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            val provider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            }
        }
        cameraProviderFuture.addListener(listener, executor)
        onDispose {
            runCatching { cameraProviderFuture.get().unbindAll() }
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}
