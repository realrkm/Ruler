package com.ruler.ar.ui.tools

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.TrigCalculator
import com.ruler.ar.domain.model.LevelReading
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerOrangeGlow
import com.ruler.ar.ui.theme.RulerTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun BubbleLevelContent(
    levelReading: LevelReading,
    isHoldLocked: Boolean,
    onToggleHold: () -> Unit,
    onTareZero: () -> Unit,
    onResetTare: () -> Unit,
    modifier: Modifier = Modifier
) {
    var laserCameraMode by remember { mutableStateOf(false) }
    val adjPitch = levelReading.pitchDegrees - levelReading.tarePitchDegrees
    val adjRoll = levelReading.rollDegrees - levelReading.tareRollDegrees
    val isBalanced = abs(adjPitch) <= 1.0f && abs(adjRoll) <= 1.0f
    val accent = if (isBalanced || levelReading.isPlumb) RulerEmerald else RulerOrange

    Box(modifier = modifier.fillMaxSize()) {
        if (laserCameraMode) {
            SharedCameraPreviewBackground(modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Mode & Readout Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = RulerGlassSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "Roll %.1f°   •   Pitch %.1f°", adjRoll, adjPitch),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            isBalanced -> "PERFECTLY LEVEL (0°)"
                            levelReading.isPlumb -> "VERTICAL PLUMB (90°)"
                            else -> "Tilt device to center the spirit bubble"
                        },
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Center 2D Bullseye + Laser Crosshair Dial
            Canvas(modifier = Modifier.size(260.dp)) {
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                val maxR = size.minDimension * 0.46f

                drawCircle(RulerGlassSurface.copy(alpha = if (laserCameraMode) 0.45f else 0.9f), radius = maxR, center = c)
                drawCircle(accent, radius = maxR, center = c, style = Stroke(width = 4f))
                drawCircle(RulerGlassBorder, radius = maxR * 0.6f, center = c, style = Stroke(width = 2f))
                drawCircle(accent.copy(alpha = 0.8f), radius = 26f, center = c, style = Stroke(width = 2.5f))

                // Rotating horizon laser beam
                rotate(degrees = -adjRoll, pivot = c) {
                    drawLine(
                        color = accent,
                        start = Offset(c.x - maxR, c.y),
                        end = Offset(c.x + maxR, c.y),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                }

                val bx = c.x + (adjRoll.coerceIn(-45f, 45f) / 45f) * (maxR - 24f)
                val by = c.y + (adjPitch.coerceIn(-45f, 45f) / 45f) * (maxR - 24f)
                drawCircle(accent.copy(alpha = 0.35f), radius = 24f, center = Offset(bx, by))
                drawCircle(accent, radius = 16f, center = Offset(bx, by))
                drawCircle(Color.White, radius = 5f, center = Offset(bx, by))
            }

            // Bottom Controls: Laser Camera, Hold, Tare 0.0°, Reset
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = laserCameraMode,
                    onClick = { laserCameraMode = !laserCameraMode },
                    leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Laser Cam", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RulerCyan.copy(alpha = 0.25f),
                        selectedLabelColor = Color.White
                    )
                )
                OutlinedButton(onClick = onToggleHold, modifier = Modifier.weight(1f)) {
                    Icon(if (isHoldLocked) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null, tint = RulerAmber)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isHoldLocked) "Held" else "Hold", color = Color.White, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onTareZero, modifier = Modifier.weight(1f)) {
                    Text("Zero 0.0°", color = RulerEmerald, fontSize = 12.sp)
                }
                if (levelReading.tarePitchDegrees != 0f || levelReading.tareRollDegrees != 0f) {
                    OutlinedButton(onClick = onResetTare) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun ProtractorContent(modifier: Modifier = Modifier) {
    var useCameraOverlay by remember { mutableStateOf(true) }
    var arm1Deg by remember { mutableFloatStateOf(20f) }
    var arm2Deg by remember { mutableFloatStateOf(110f) }

    val sweepDeg = abs(arm2Deg - arm1Deg)
    val supplementaryDeg = 180f - sweepDeg

    Box(modifier = modifier.fillMaxSize()) {
        if (useCameraOverlay) {
            SharedCameraPreviewBackground(modifier = Modifier.fillMaxSize())
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val origin = Offset(size.width * 0.5f, size.height * 0.72f)
                        val dx = change.position.x - origin.x
                        val dy = origin.y - change.position.y
                        val rawDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            .coerceIn(0f, 180f)
                        if (abs(rawDeg - arm1Deg) < abs(rawDeg - arm2Deg)) {
                            arm1Deg = rawDeg
                        } else {
                            arm2Deg = rawDeg
                        }
                    }
                }
        ) {
            val origin = Offset(size.width * 0.5f, size.height * 0.72f)
            val radius = size.minDimension * 0.44f

            // Protractor Semi-Circle Dial
            drawArc(
                color = RulerObsidian.copy(alpha = 0.65f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(origin.x - radius, origin.y - radius),
                size = Size(radius * 2f, radius * 2f)
            )
            drawArc(
                color = RulerGlassBorder,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(origin.x - radius, origin.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 3f)
            )

            // Degree Ticks every 5° / 10°
            for (deg in 0..180 step 5) {
                val rad = deg * (PI / 180.0)
                val inner = if (deg % 10 == 0) radius - 26f else radius - 14f
                val pOut = Offset(origin.x + (cos(rad) * radius).toFloat(), origin.y - (sin(rad) * radius).toFloat())
                val pIn = Offset(origin.x + (cos(rad) * inner).toFloat(), origin.y - (sin(rad) * inner).toFloat())
                drawLine(
                    color = Color.White.copy(alpha = if (deg % 30 == 0) 0.9f else 0.45f),
                    start = pIn,
                    end = pOut,
                    strokeWidth = if (deg % 10 == 0) 2.4f else 1.2f
                )
            }

            // Shaded Measured Sector
            val minA = minOf(arm1Deg, arm2Deg)
            val maxA = maxOf(arm1Deg, arm2Deg)
            drawArc(
                color = RulerOrange.copy(alpha = 0.25f),
                startAngle = -maxA,
                sweepAngle = maxA - minA,
                useCenter = true,
                topLeft = Offset(origin.x - radius, origin.y - radius),
                size = Size(radius * 2f, radius * 2f)
            )

            // Draggable Rays
            listOf(arm1Deg, arm2Deg).forEach { deg ->
                val rad = deg * (PI / 180.0)
                val end = Offset(
                    origin.x + (cos(rad) * radius * 1.08f).toFloat(),
                    origin.y - (sin(rad) * radius * 1.08f).toFloat()
                )
                drawLine(RulerOrangeGlow, origin, end, strokeWidth = 14f, cap = StrokeCap.Round)
                drawLine(RulerOrange, origin, end, strokeWidth = 5f, cap = StrokeCap.Round)
                drawCircle(RulerOrange, radius = 14f, center = end)
                drawCircle(Color.White, radius = 5f, center = end)
            }

            drawCircle(RulerCyan, radius = 12f, center = origin)
        }

        // Top Readout Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RulerGlassSurface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, RulerOrange),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Column {
                    Text(ProUnitFormatter.formatAngle(sweepDeg), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("Complement: ${ProUnitFormatter.formatAngle(abs(supplementaryDeg))}", color = RulerTextSecondary, fontSize = 12.sp)
                }
                FilterChip(
                    selected = useCameraOverlay,
                    onClick = { useCameraOverlay = !useCameraOverlay },
                    label = { Text("Camera", fontSize = 12.sp) }
                )
            }
        }
    }
}

@Composable
fun ImuTrigRangefinderContent(
    settings: UserSettings,
    levelReading: LevelReading,
    onEyeHeightChanged: (Float) -> Unit,
    onSaveScene: (String, SceneSourceType, List<SceneItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    var lockedGroundDist by remember { mutableStateOf<Float?>(null) }
    var lockedHeight by remember { mutableStateOf<Float?>(null) }
    var lineStart by remember { mutableStateOf<Offset?>(null) }
    var lineEnd by remember { mutableStateOf<Offset?>(null) }

    val depressionDeg = -levelReading.cameraElevationDegrees
    val liveGroundDist = TrigCalculator.groundDistanceFromDepression(settings.cameraEyeHeightMeters, depressionDeg)
    val liveTopHeight = lockedGroundDist?.let { d ->
        TrigCalculator.heightFromElevation(d, settings.cameraEyeHeightMeters, levelReading.cameraElevationDegrees)
    }

    Box(modifier = modifier.fillMaxSize()) {
        SharedCameraPreviewBackground(modifier = Modifier.fillMaxSize())

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { s ->
                            lineStart = s
                            lineEnd = s
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            lineEnd = change.position
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                drawCircle(RulerCyan, radius = 24f, center = c, style = Stroke(3f))
                drawLine(RulerCyan, Offset(c.x - 34f, c.y), Offset(c.x + 34f, c.y), 2.5f)
                drawLine(RulerCyan, Offset(c.x, c.y - 34f), Offset(c.x, c.y + 34f), 2.5f)

                val s = lineStart
                val e = lineEnd
                if (s != null && e != null) {
                    drawLine(RulerOrangeGlow, s, e, 16f, cap = StrokeCap.Round)
                    drawLine(RulerOrange, s, e, 6f, cap = StrokeCap.Round)
                    drawCircle(RulerOrange, radius = 12f, center = s)
                    drawCircle(RulerOrange, radius = 12f, center = e)
                }
            }

            val s = lineStart
            val e = lineEnd
            if (s != null && e != null) {
                val badgeVal = lockedHeight ?: liveTopHeight ?: lockedGroundDist ?: liveGroundDist
                if (badgeVal != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RulerGlassSurface,
                        border = BorderStroke(1.dp, RulerOrange),
                        modifier = Modifier.offset {
                            IntOffset(((s.x + e.x) * 0.5f - 50f).roundToInt(), ((s.y + e.y) * 0.5f - 32f).roundToInt())
                        }
                    ) {
                        Text(
                            text = ProUnitFormatter.formatLength(badgeVal, settings),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Bottom IMU Trig Controls Card
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = RulerGlassSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, RulerGlassBorder),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                val distDisplay = lockedGroundDist ?: liveGroundDist
                val heightDisplay = lockedHeight ?: liveTopHeight
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Floor Distance", color = RulerTextSecondary, fontSize = 11.sp)
                        Text(
                            text = distDisplay?.let { ProUnitFormatter.formatLength(it, settings) } ?: "Aim at floor base",
                            color = RulerCyan,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Object Height", color = RulerTextSecondary, fontSize = 11.sp)
                        Text(
                            text = heightDisplay?.let { ProUnitFormatter.formatLength(it, settings) } ?: "--",
                            color = RulerOrange,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    "Camera Eye Height: ${ProUnitFormatter.formatLength(settings.cameraEyeHeightMeters, settings)}",
                    color = RulerTextSecondary,
                    fontSize = 12.sp
                )
                Slider(
                    value = settings.cameraEyeHeightMeters,
                    onValueChange = onEyeHeightChanged,
                    valueRange = 0.50f..2.10f,
                    colors = SliderDefaults.colors(thumbColor = RulerOrange, activeTrackColor = RulerOrange)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (lockedGroundDist == null) {
                                lockedGroundDist = liveGroundDist
                            } else if (lockedHeight == null) {
                                lockedHeight = liveTopHeight
                            } else {
                                lockedGroundDist = null
                                lockedHeight = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RulerOrange),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            when {
                                lockedGroundDist == null -> "1. Lock Floor Base"
                                lockedHeight == null -> "2. Lock Top Height"
                                else -> "Reset Trig Lock"
                            }
                        )
                    }

                    val dSave = lockedGroundDist ?: liveGroundDist
                    if (dSave != null) {
                        OutlinedButton(
                            onClick = {
                                val hSave = lockedHeight ?: liveTopHeight
                                val items = buildList {
                                    add(
                                        SceneItem.Line(
                                            label = "Trig Floor Distance",
                                            start = Point3D(0f, 0f, 0f),
                                            end = Point3D(0f, 0f, -dSave)
                                        )
                                    )
                                    if (hSave != null) {
                                        add(
                                            SceneItem.Height(
                                                label = "Trig Object Height",
                                                basePoint = Point3D(0f, 0f, -dSave),
                                                topPoint = Point3D(0f, hSave, -dSave)
                                            )
                                        )
                                    }
                                }
                                val title = "Trig Measure ${SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())}"
                                onSaveScene(title, SceneSourceType.IMU_TRIG, items)
                            }
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, tint = RulerEmerald)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SharedCameraPreviewBackground(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPerm = it
    }

    if (!hasPerm) {
        Box(
            modifier = modifier.background(RulerObsidian),
            contentAlignment = Alignment.Center
        ) {
            OutlinedButton(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                Text("Enable Camera Background", color = RulerCyan)
            }
        }
        return
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}
