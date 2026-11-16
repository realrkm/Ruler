package com.ruler.ar.ui.ar

import android.Manifest
import android.content.pm.PackageManager
import android.opengl.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.TrackingState
import com.ruler.ar.domain.format.UnitFormatter
import com.ruler.ar.domain.math.GeometryCalculator
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SnapMode
import com.ruler.ar.domain.model.TrackingQuality
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerRed
import io.github.sceneview.ar.ARScene
import kotlin.math.abs
import kotlin.math.hypot

@Composable
fun ArMeasureScreen(
    onOpenHistory: () -> Unit,
    viewModel: ArMeasureViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (!hasCameraPermission) {
        PermissionGate(onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) })
        return
    }

    var viewportWidth by remember { mutableIntStateOf(1) }
    var viewportHeight by remember { mutableIntStateOf(1) }
    var latestFrame by remember { mutableStateOf<Frame?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                viewportWidth = size.width.coerceAtLeast(1)
                viewportHeight = size.height.coerceAtLeast(1)
            }
    ) {
        ARScene(
            modifier = Modifier.fillMaxSize(),
            sessionConfiguration = { session, config ->
                config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
                if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                    config.depthMode = Config.DepthMode.AUTOMATIC
                }
                config.focusMode = Config.FocusMode.AUTO
            },
            onSessionUpdated = { session, frame ->
                latestFrame = frame
                val depthSupported = session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
                val cameraState = frame.camera.trackingState
                val quality = when (cameraState) {
                    TrackingState.TRACKING -> if (depthSupported) TrackingQuality.DEPTH_SUPPORTED else TrackingQuality.PLANE_ONLY
                    TrackingState.PAUSED -> TrackingQuality.INITIALIZING
                    TrackingState.STOPPED -> TrackingQuality.UNAVAILABLE
                }

                var hitPoint: Point3D? = null
                var planeSlope: Float? = null

                if (cameraState == TrackingState.TRACKING) {
                    val cx = viewportWidth / 2f
                    val cy = viewportHeight / 2f
                    val hits = frame.hitTest(cx, cy)
                    val bestHit = hits.firstOrNull { hit ->
                        val trackable = hit.trackable
                        trackable is DepthPoint ||
                            (trackable is Plane && trackable.isPoseInPolygon(hit.hitPose)) ||
                            (trackable is Point && trackable.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL)
                    }
                    if (bestHit != null) {
                        val pose = bestHit.hitPose
                        hitPoint = Point3D(pose.tx(), pose.ty(), pose.tz())
                        val trackable = bestHit.trackable
                        if (trackable is Plane) {
                            val normal = FloatArray(3)
                            trackable.centerPose.getTransformedAxis(1, 1f, normal, 0)
                            planeSlope = GeometryCalculator.planeSlopeDegrees(normal[0], normal[1], normal[2])
                        }
                    }
                }

                val projected = projectPointsToScreen(
                    frame = frame,
                    points = uiState.placedPoints,
                    width = viewportWidth,
                    height = viewportHeight
                )
                viewModel.updateTracking(
                    quality = quality,
                    depthSupported = depthSupported,
                    reticlePoint = hitPoint,
                    planeSlopeDegrees = planeSlope,
                    projected = projected
                )
            }
        )

        // 2D Projected AR Overlay + Pin Dragging
        MeasurementOverlayCanvas(
            uiState = uiState,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            onStartDrag = { id -> viewModel.startDraggingPoint(id) },
            onDrag = { screenX, screenY ->
                val frame = latestFrame ?: return@MeasurementOverlayCanvas
                val hit = frame.hitTest(screenX, screenY).firstOrNull {
                    it.trackable is Plane || it.trackable is DepthPoint || it.trackable is Point
                }
                if (hit != null) {
                    val pose = hit.hitPose
                    viewModel.moveDraggingPoint(Point3D(pose.tx(), pose.ty(), pose.tz()))
                }
            },
            onStopDrag = { viewModel.stopDraggingPoint() }
        )

        // Dual AR Level Overlay when in LEVEL mode
        if (uiState.mode == MeasurementMode.LEVEL) {
            ArLevelOverlay(
                pitchDegrees = uiState.levelReading.pitchDegrees,
                rollDegrees = uiState.levelReading.rollDegrees,
                planeSlopeDegrees = uiState.levelReading.planeSlopeDegrees,
                isLevel = uiState.levelReading.isLevel,
                isPlumb = uiState.levelReading.isPlumb
            )
        }

        // Top HUD Bar
        TopHudBar(
            uiState = uiState,
            onToggleUnit = viewModel::toggleUnitSystem,
            onCycleSnap = viewModel::cycleSnapMode,
            onOpenHistory = onOpenHistory,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )

        // Bottom Controls & Mode Selector
        BottomControlDeck(
            uiState = uiState,
            onSelectMode = viewModel::selectMode,
            onAddPoint = viewModel::addPointAtReticle,
            onUndo = viewModel::undoLastPoint,
            onClear = viewModel::clearPoints,
            onSave = { viewModel.saveCurrentSession() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 110.dp)
        )
    }
}

@Composable
private fun PermissionGate(onRequestPermission: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = "Camera Permission Required",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Ruler AR uses your camera and ARCore depth sensors to measure surfaces and align levels.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onRequestPermission) {
                Text("Grant Camera Access")
            }
        }
    }
}

@Composable
private fun TopHudBar(
    uiState: ArMeasureUiState,
    onToggleUnit: () -> Unit,
    onCycleSnap: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tracking quality pill
            val badgeColor = when (uiState.trackingQuality) {
                TrackingQuality.DEPTH_SUPPORTED, TrackingQuality.GOOD -> RulerEmerald
                TrackingQuality.PLANE_ONLY -> RulerCyan
                TrackingQuality.INITIALIZING -> RulerAmber
                TrackingQuality.UNAVAILABLE -> RulerRed
            }
            HudPill(
                text = uiState.trackingQuality.label,
                dotColor = badgeColor
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                HudPill(
                    text = uiState.unitSystem.shortLabel,
                    onClick = onToggleUnit
                )
                HudPill(
                    text = uiState.snapMode.label,
                    onClick = onCycleSnap
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f)
                ) {
                    IconButton(onClick = onOpenHistory, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Saved Measurements",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Primary Measurement Headline Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.Black.copy(alpha = 0.68f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = uiState.primaryHeadline,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (uiState.activeSnapIndicator != SnapMode.NONE) {
                    Text(
                        text = "Snapped: ${uiState.activeSnapIndicator.label}",
                        color = RulerEmerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun HudPill(
    text: String,
    dotColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Black.copy(alpha = 0.62f),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(text = text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun MeasurementOverlayCanvas(
    uiState: ArMeasureUiState,
    viewportWidth: Int,
    viewportHeight: Int,
    onStartDrag: (String) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onStopDrag: () -> Unit
) {
    val cx = viewportWidth / 2f
    val cy = viewportHeight / 2f
    val projected = uiState.projectedPoints

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(projected) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val nearest = projected.minByOrNull {
                            hypot(it.screenX - offset.x, it.screenY - offset.y)
                        }
                        if (nearest != null && hypot(nearest.screenX - offset.x, nearest.screenY - offset.y) < 72f) {
                            onStartDrag(nearest.id)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        onDrag(change.position.x, change.position.y)
                    },
                    onDragEnd = { onStopDrag() },
                    onDragCancel = { onStopDrag() }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Area polygon fill
            if (uiState.mode == MeasurementMode.AREA && projected.size >= 3) {
                val path = Path().apply {
                    moveTo(projected[0].screenX, projected[0].screenY)
                    for (i in 1 until projected.size) {
                        lineTo(projected[i].screenX, projected[i].screenY)
                    }
                    close()
                }
                drawPath(path = path, color = RulerCyan.copy(alpha = 0.22f))
            }

            // Segments between placed points
            for (i in 0 until projected.size - 1) {
                val a = projected[i]
                val b = projected[i + 1]
                drawLine(
                    color = RulerCyan,
                    start = Offset(a.screenX, a.screenY),
                    end = Offset(b.screenX, b.screenY),
                    strokeWidth = 6f
                )
            }
            if (uiState.mode == MeasurementMode.AREA && projected.size >= 3) {
                drawLine(
                    color = RulerCyan,
                    start = Offset(projected.last().screenX, projected.last().screenY),
                    end = Offset(projected.first().screenX, projected.first().screenY),
                    strokeWidth = 6f
                )
            }

            // Dashed live preview line from last point to center reticle
            if (uiState.mode != MeasurementMode.LEVEL && projected.isNotEmpty() && uiState.reticleWorldPoint != null) {
                val last = projected.last()
                drawLine(
                    color = RulerAmber,
                    start = Offset(last.screenX, last.screenY),
                    end = Offset(cx, cy),
                    strokeWidth = 4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                )
            }

            // Placed point pins
            projected.forEach { pt ->
                val isDragging = pt.id == uiState.draggingPointId
                drawCircle(
                    color = if (isDragging) RulerEmerald else RulerAmber,
                    radius = if (isDragging) 18f else 13f,
                    center = Offset(pt.screenX, pt.screenY)
                )
                drawCircle(
                    color = Color.White,
                    radius = if (isDragging) 9f else 6f,
                    center = Offset(pt.screenX, pt.screenY)
                )
            }

            // Center reticle crosshair (when not in LEVEL mode)
            if (uiState.mode != MeasurementMode.LEVEL) {
                val reticleColor = when {
                    uiState.reticleWorldPoint == null -> Color.White.copy(alpha = 0.45f)
                    uiState.activeSnapIndicator != SnapMode.NONE -> RulerEmerald
                    else -> RulerCyan
                }
                drawCircle(
                    color = reticleColor,
                    radius = 22f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3f)
                )
                drawCircle(
                    color = reticleColor,
                    radius = 5f,
                    center = Offset(cx, cy)
                )
            }
        }

        // Floating distance badges on segments
        if (projected.size >= 2) {
            uiState.segments.forEachIndexed { index, seg ->
                if (index < projected.size - 1 || (uiState.mode == MeasurementMode.AREA && index == projected.size - 1)) {
                    val p1 = projected[index]
                    val p2 = projected[(index + 1) % projected.size]
                    val midX = (p1.screenX + p2.screenX) / 2f
                    val midY = (p1.screenY + p2.screenY) / 2f
                    SegmentLabel(
                        text = UnitFormatter.formatLength(seg.lengthMeters, uiState.unitSystem),
                        x = midX,
                        y = midY
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentLabel(text: String, x: Float, y: Float) {
    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.72f),
            modifier = Modifier.padding(
                start = (x / 3f).coerceAtLeast(0f).dp,
                top = (y / 3f).coerceAtLeast(0f).dp
            )
        ) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ArLevelOverlay(
    pitchDegrees: Float,
    rollDegrees: Float,
    planeSlopeDegrees: Float?,
    isLevel: Boolean,
    isPlumb: Boolean
) {
    val activeColor = if (isLevel || isPlumb) RulerEmerald else RulerAmber
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(220.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = activeColor.copy(alpha = 0.85f),
                radius = size.minDimension / 2f,
                style = Stroke(width = 4f)
            )
            rotate(degrees = -rollDegrees, pivot = center) {
                drawLine(
                    color = activeColor,
                    start = Offset(16f, center.y),
                    end = Offset(size.width - 16f, center.y),
                    strokeWidth = 5f
                )
            }
            // Bubble offset by pitch
            val offsetY = (pitchDegrees.coerceIn(-45f, 45f) / 45f) * (size.minDimension / 3f)
            drawCircle(
                color = activeColor,
                radius = 14f,
                center = Offset(center.x, center.y + offsetY)
            )
        }

        if (planeSlopeDegrees != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 260.dp)
            ) {
                val slopeText = if (abs(planeSlopeDegrees) < 1.5f) {
                    "Surface: Level (${String.format(java.util.Locale.US, "%.1f°", planeSlopeDegrees)})"
                } else if (abs(planeSlopeDegrees - 90f) < 1.5f) {
                    "Wall: Plumb (${String.format(java.util.Locale.US, "%.1f°", planeSlopeDegrees)})"
                } else {
                    "Plane Slope: ${String.format(java.util.Locale.US, "%.1f°", planeSlopeDegrees)}"
                }
                Text(
                    text = slopeText,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomControlDeck(
    uiState: ArMeasureUiState,
    onSelectMode: (MeasurementMode) -> Unit,
    onAddPoint: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Mode chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            items(MeasurementMode.entries) { mode ->
                val selected = mode == uiState.mode
                FilterChip(
                    selected = selected,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        labelColor = Color.White,
                        selectedContainerColor = RulerCyan,
                        selectedLabelColor = Color.Black
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Action Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                IconButton(onClick = onUndo, enabled = uiState.placedPoints.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = Color.White)
                }
            }

            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                IconButton(onClick = onClear, enabled = uiState.placedPoints.isNotEmpty()) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Clear", tint = Color.White)
                }
            }

            if (uiState.mode != MeasurementMode.LEVEL) {
                FloatingActionButton(
                    onClick = onAddPoint,
                    containerColor = if (uiState.reticleWorldPoint != null) RulerCyan else Color.Gray,
                    contentColor = Color.Black,
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Point", modifier = Modifier.size(28.dp))
                }
            } else {
                Button(
                    onClick = onSave,
                    colors = ButtonDefaults.buttonColors(containerColor = RulerEmerald, contentColor = Color.Black)
                ) {
                    Icon(Icons.Default.Save, contentDescription = "Save Level")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Reading")
                }
            }

            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                IconButton(onClick = onSave) {
                    Icon(Icons.Default.Save, contentDescription = "Save Measurement", tint = RulerEmerald)
                }
            }
        }
    }
}

private fun projectPointsToScreen(
    frame: Frame,
    points: List<Point3D>,
    width: Int,
    height: Int
): List<ProjectedPoint> {
    if (points.isEmpty() || frame.camera.trackingState != TrackingState.TRACKING) return emptyList()

    val viewMatrix = FloatArray(16)
    val projMatrix = FloatArray(16)
    val vpMatrix = FloatArray(16)
    frame.camera.getViewMatrix(viewMatrix, 0)
    frame.camera.getProjectionMatrix(projMatrix, 0, 0.1f, 100f)
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    val worldVec = FloatArray(4)
    val clipVec = FloatArray(4)
    val result = mutableListOf<ProjectedPoint>()

    for (pt in points) {
        worldVec[0] = pt.x
        worldVec[1] = pt.y
        worldVec[2] = pt.z
        worldVec[3] = 1f
        Matrix.multiplyMV(clipVec, 0, vpMatrix, 0, worldVec, 0)
        val w = clipVec[3]
        if (w > 0.001f) {
            val ndcX = clipVec[0] / w
            val ndcY = clipVec[1] / w
            val screenX = (ndcX + 1f) * 0.5f * width
            val screenY = (1f - ndcY) * 0.5f * height
            result.add(ProjectedPoint(id = pt.id, screenX = screenX, screenY = screenY, worldPoint = pt))
        }
    }
    return result
}
