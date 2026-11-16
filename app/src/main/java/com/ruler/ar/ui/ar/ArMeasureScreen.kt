package com.ruler.ar.ui.ar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.TrackingState
import com.ruler.ar.ui.fallback.FallbackMeasureScreen
import com.ruler.ar.domain.format.UnitFormatter
import com.ruler.ar.domain.math.GeometryCalculator
import com.ruler.ar.domain.model.MeasurementMode
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SnapMode
import com.ruler.ar.domain.model.TrackingQuality
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassElevated
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerOrangeGlow
import com.ruler.ar.ui.theme.RulerRed
import com.ruler.ar.ui.theme.RulerTextPrimary
import com.ruler.ar.ui.theme.RulerTextSecondary
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Quaternion
import dev.romainguy.kotlin.math.cross
import dev.romainguy.kotlin.math.dot
import dev.romainguy.kotlin.math.normalize
import io.github.sceneview.ar.ARScene
import io.github.sceneview.node.CylinderNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.SphereNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun ArMeasureScreen(
    onOpenHistory: () -> Unit,
    viewModel: ArMeasureViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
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

    // Haptic pulse when snapping activates
    var previousSnap by remember { mutableStateOf(SnapMode.NONE) }
    LaunchedEffect(uiState.activeSnapIndicator) {
        if (uiState.activeSnapIndicator != SnapMode.NONE && previousSnap == SnapMode.NONE) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        previousSnap = uiState.activeSnapIndicator
    }

    if (!hasCameraPermission) {
        PermissionGate(onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) })
        return
    }

    var arSupported by remember { mutableStateOf(true) }
    var useFallbackMode by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        var availability = ArCoreApk.getInstance().checkAvailability(context)
        if (availability.isTransient) {
            kotlinx.coroutines.delay(250)
            availability = ArCoreApk.getInstance().checkAvailability(context)
        }
        val supported = availability.isSupported
        arSupported = supported
        if (!supported) {
            useFallbackMode = true
        }
    }

    if (useFallbackMode) {
        FallbackMeasureScreen(
            unitSystem = uiState.unitSystem,
            levelReading = uiState.levelReading,
            arAvailableForRetry = arSupported,
            onToggleUnit = viewModel::toggleUnitSystem,
            onOpenHistory = onOpenHistory,
            onRetryAr = { useFallbackMode = false },
            onSaveFallback = viewModel::saveFallbackSession
        )
        return
    }

    var viewportWidth by remember { mutableIntStateOf(1) }
    var viewportHeight by remember { mutableIntStateOf(1) }
    var latestFrame by remember { mutableStateOf<Frame?>(null) }

    // Save Dialog state
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveDialogName by remember { mutableStateOf("") }
    var pendingSnapshotPath by remember { mutableStateOf<String?>(null) }

    // SceneView 2.2.1 Engine & MaterialLoader
    val engine = rememberEngine()
    val materialLoader = rememberMaterialLoader(engine)

    val anchorMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = RulerAmber,
            metallic = 0.2f,
            roughness = 0.35f,
            reflectance = 0.5f
        )
    }
    val draggingMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = RulerEmerald,
            metallic = 0.2f,
            roughness = 0.3f,
            reflectance = 0.6f
        )
    }
    val beamMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = RulerOrange,
            metallic = 0.1f,
            roughness = 0.35f,
            reflectance = 0.5f
        )
    }
    val reticleMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = RulerCyan,
            metallic = 0.1f,
            roughness = 0.3f,
            reflectance = 0.5f
        )
    }
    val snapReticleMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = RulerEmerald,
            metallic = 0.1f,
            roughness = 0.3f,
            reflectance = 0.6f
        )
    }

    // Persistent 3D reticle disc node updated in-place
    val reticleNode = remember(engine, reticleMaterial) {
        CylinderNode(
            engine = engine,
            radius = 0.018f,
            height = 0.002f,
            materialInstance = reticleMaterial
        ).apply {
            isVisible = false
        }
    }

    val reticleWorldPoint = uiState.reticleWorldPoint
    val isLevelMode = uiState.mode == MeasurementMode.LEVEL
    val isSnapped = uiState.activeSnapIndicator != SnapMode.NONE
    LaunchedEffect(reticleWorldPoint, isLevelMode, isSnapped) {
        if (reticleWorldPoint != null && !isLevelMode) {
            reticleNode.position = Float3(reticleWorldPoint.x, reticleWorldPoint.y, reticleWorldPoint.z)
            reticleNode.materialInstance = if (isSnapped) snapReticleMaterial else reticleMaterial
            reticleNode.isVisible = true
        } else {
            reticleNode.isVisible = false
        }
    }

    // 3D SphereNodes for placed anchors + CylinderNodes for measurement beams
    val measurementNodes = remember(uiState.placedPoints, uiState.mode, engine, materialLoader) {
        val nodes = mutableListOf<Node>()
        val pts = uiState.placedPoints

        pts.forEach { pt ->
            val sphere = SphereNode(
                engine = engine,
                radius = 0.012f,
                materialInstance = anchorMaterial
            ).apply {
                name = pt.id
                position = Float3(pt.x, pt.y, pt.z)
            }
            nodes.add(sphere)
        }

        if (pts.size >= 2) {
            for (i in 0 until pts.size - 1) {
                createBeamCylinderNode(
                    engine = engine,
                    a = pts[i],
                    b = pts[i + 1],
                    material = beamMaterial
                )?.let(nodes::add)
            }
            if (uiState.mode == MeasurementMode.AREA && pts.size >= 3) {
                createBeamCylinderNode(
                    engine = engine,
                    a = pts.last(),
                    b = pts.first(),
                    material = beamMaterial
                )?.let(nodes::add)
            }
        }
        nodes
    }

    // Update dragged anchor highlight without rebuilding all nodes
    LaunchedEffect(uiState.draggingPointId, measurementNodes) {
        measurementNodes.filterIsInstance<SphereNode>().forEach { sphere ->
            sphere.materialInstance = if (sphere.name == uiState.draggingPointId) {
                draggingMaterial
            } else {
                anchorMaterial
            }
        }
    }

    val childNodes = remember(measurementNodes, reticleNode) {
        measurementNodes + reticleNode
    }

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
            engine = engine,
            materialLoader = materialLoader,
            planeRenderer = true,
            childNodes = childNodes,
            sessionConfiguration = { session, config ->
                config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
                if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                    config.depthMode = Config.DepthMode.AUTOMATIC
                }
                config.focusMode = Config.FocusMode.AUTO
            },
            onSessionFailed = { exception ->
                viewModel.onArSessionFailed(
                    exception.localizedMessage ?: "ARCore session failed to start."
                )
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
            onStartDrag = { id ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.startDraggingPoint(id)
            },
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

        // Top HUD Bar + AR Error Banner
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopHudBar(
                uiState = uiState,
                onToggleUnit = viewModel::toggleUnitSystem,
                onCycleSnap = viewModel::cycleSnapMode,
                onOpenHistory = onOpenHistory
            )

            uiState.arErrorMessage?.let { errorMsg ->
                Spacer(modifier = Modifier.height(8.dp))
                ArErrorBanner(
                    message = errorMsg,
                    onDismiss = viewModel::dismissArError,
                    onSwitchToFallback = { useFallbackMode = true }
                )
            }
        }

        // Bottom Controls & Mode Selector
        BottomControlDeck(
            uiState = uiState,
            onSelectMode = viewModel::selectMode,
            onAddPoint = {
                if (uiState.reticleWorldPoint != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                viewModel.addPointAtReticle()
            },
            onUndo = viewModel::undoLastPoint,
            onClear = viewModel::clearPoints,
            onSave = {
                if (uiState.placedPoints.isEmpty() && uiState.mode != MeasurementMode.LEVEL) {
                    viewModel.saveCurrentSession()
                } else {
                    val timestamp = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())
                    saveDialogName = "${uiState.mode.label} $timestamp"
                    captureWindowSnapshot(
                        context = context,
                        width = viewportWidth,
                        height = viewportHeight,
                        scope = coroutineScope
                    ) { path ->
                        pendingSnapshotPath = path
                        showSaveDialog = true
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 116.dp)
        )
    }

    if (showSaveDialog) {
        SaveMeasurementDialog(
            name = saveDialogName,
            onNameChange = { saveDialogName = it },
            onDismiss = {
                pendingSnapshotPath?.let { runCatching { File(it).delete() } }
                pendingSnapshotPath = null
                showSaveDialog = false
            },
            onConfirm = {
                viewModel.saveCurrentSession(
                    customName = saveDialogName,
                    snapshotPath = pendingSnapshotPath
                )
                pendingSnapshotPath = null
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun SaveMeasurementDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RulerGlassSurface,
        titleContentColor = RulerTextPrimary,
        textContentColor = RulerTextSecondary,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Save Measurement",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column {
                Text(
                    text = "Name this measurement to save it with an annotated AR snapshot.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RulerTextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    singleLine = true,
                    label = { Text("Measurement Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RulerCyan,
                        unfocusedBorderColor = RulerGlassBorder,
                        focusedLabelColor = RulerCyan,
                        unfocusedLabelColor = RulerTextSecondary,
                        focusedTextColor = RulerTextPrimary,
                        unfocusedTextColor = RulerTextPrimary,
                        cursorColor = RulerCyan
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RulerEmerald,
                    contentColor = RulerObsidian
                )
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RulerTextSecondary)
            }
        }
    )
}

@Composable
private fun ArErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    onSwitchToFallback: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RulerGlassSurface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, RulerRed.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "AR Error",
                tint = RulerRed,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                color = RulerTextPrimary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onSwitchToFallback) {
                Text("Camera+IMU", color = RulerCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss AR Error",
                    tint = RulerTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionGate(onRequestPermission: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RulerObsidian),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = RulerGlassSurface,
            border = BorderStroke(1.dp, RulerGlassBorder),
            modifier = Modifier.padding(24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "Camera Permission Required",
                    style = MaterialTheme.typography.headlineSmall,
                    color = RulerTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Ruler AR uses your camera and ARCore depth sensors to measure surfaces and align levels.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RulerTextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RulerCyan,
                        contentColor = RulerObsidian
                    )
                ) {
                    Text("Grant Camera Access", fontWeight = FontWeight.SemiBold)
                }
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
                    color = RulerGlassSurface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, RulerGlassBorder)
                ) {
                    IconButton(onClick = onOpenHistory, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Saved Measurements",
                            tint = RulerTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Primary Measurement Headline Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = RulerGlassSurface.copy(alpha = 0.82f),
            border = BorderStroke(1.dp, RulerGlassBorder)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
            ) {
                Text(
                    text = uiState.primaryHeadline,
                    color = RulerTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (uiState.activeSnapIndicator != SnapMode.NONE) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Snapped: ${uiState.activeSnapIndicator.label}",
                        color = RulerEmerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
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
        color = RulerGlassSurface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, RulerGlassBorder),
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
            Text(text = text, color = RulerTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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

            // Segments between placed points (vivid orange measurement line)
            for (i in 0 until projected.size - 1) {
                val a = projected[i]
                val b = projected[i + 1]
                drawLine(
                    color = RulerOrangeGlow,
                    start = Offset(a.screenX, a.screenY),
                    end = Offset(b.screenX, b.screenY),
                    strokeWidth = 16f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = RulerOrange,
                    start = Offset(a.screenX, a.screenY),
                    end = Offset(b.screenX, b.screenY),
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
                )
            }
            if (uiState.mode == MeasurementMode.AREA && projected.size >= 3) {
                drawLine(
                    color = RulerOrange,
                    start = Offset(projected.last().screenX, projected.last().screenY),
                    end = Offset(projected.first().screenX, projected.first().screenY),
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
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
    var labelSize by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = RulerGlassSurface.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, RulerGlassBorder),
            modifier = Modifier
                .onSizeChanged { labelSize = it }
                .offset {
                    IntOffset(
                        x = (x - labelSize.width / 2f).roundToInt(),
                        y = (y - labelSize.height / 2f).roundToInt()
                    )
                }
        ) {
            Text(
                text = text,
                color = RulerTextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
    val smoothRoll by animateFloatAsState(
        targetValue = rollDegrees,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "levelRoll"
    )
    val smoothPitch by animateFloatAsState(
        targetValue = pitchDegrees,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "levelPitch"
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(236.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension / 2f

            // Subtle glass backdrop ring
            drawCircle(
                color = RulerObsidian.copy(alpha = 0.35f),
                radius = outerRadius,
                center = center
            )

            // Outer precision ring
            drawCircle(
                color = activeColor.copy(alpha = 0.88f),
                radius = outerRadius,
                center = center,
                style = Stroke(width = 4f)
            )

            // Degree tick marks every 15°, longer cardinal ticks at 0/90/180/270°
            for (deg in 0 until 360 step 15) {
                val isCardinal = deg % 90 == 0
                val isMajor = deg % 45 == 0
                val tickLength = when {
                    isCardinal -> 18f
                    isMajor -> 12f
                    else -> 7f
                }
                val rad = deg * (PI / 180.0)
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val startR = outerRadius - tickLength
                val endR = outerRadius - 2f
                drawLine(
                    color = if (isCardinal) RulerCyan.copy(alpha = 0.9f) else RulerTextSecondary.copy(alpha = 0.55f),
                    start = Offset(center.x + startR * cosA, center.y + startR * sinA),
                    end = Offset(center.x + endR * cosA, center.y + endR * sinA),
                    strokeWidth = if (isCardinal) 3.5f else 2f,
                    cap = StrokeCap.Round
                )
            }

            // Center target crosshair ring
            drawCircle(
                color = RulerGlassBorder,
                radius = 22f,
                center = center,
                style = Stroke(width = 2.5f)
            )

            // Animated horizon bar
            rotate(degrees = -smoothRoll, pivot = center) {
                drawLine(
                    color = activeColor,
                    start = Offset(24f, center.y),
                    end = Offset(size.width - 24f, center.y),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }

            // Animated pitch bubble
            val offsetY = (smoothPitch.coerceIn(-45f, 45f) / 45f) * (size.minDimension / 3f)
            drawCircle(
                color = activeColor,
                radius = 13f,
                center = Offset(center.x, center.y + offsetY)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = 5f,
                center = Offset(center.x, center.y + offsetY)
            )
        }

        // Level / Plumb Status Badge + Plane Slope Readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 285.dp)
        ) {
            val statusLabel = when {
                isLevel -> "LEVEL"
                isPlumb -> "PLUMB"
                else -> "ALIGNING"
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RulerGlassSurface.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, activeColor.copy(alpha = 0.7f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(activeColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusLabel,
                        color = activeColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            if (planeSlopeDegrees != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RulerGlassSurface.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, RulerGlassBorder)
                ) {
                    val slopeText = if (abs(planeSlopeDegrees) < 1.5f) {
                        "Surface: Level (${String.format(Locale.US, "%.1f°", planeSlopeDegrees)})"
                    } else if (abs(planeSlopeDegrees - 90f) < 1.5f) {
                        "Wall: Plumb (${String.format(Locale.US, "%.1f°", planeSlopeDegrees)})"
                    } else {
                        "Plane Slope: ${String.format(Locale.US, "%.1f°", planeSlopeDegrees)}"
                    }
                    Text(
                        text = slopeText,
                        color = RulerTextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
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
                    label = {
                        Text(
                            text = mode.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = RulerGlassBorder,
                        selectedBorderColor = RulerCyan
                    ),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = RulerGlassSurface.copy(alpha = 0.78f),
                        labelColor = RulerTextPrimary,
                        selectedContainerColor = RulerCyan,
                        selectedLabelColor = RulerObsidian
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Glassmorphic Action Deck
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = RulerGlassSurface.copy(alpha = 0.82f),
            border = BorderStroke(1.dp, RulerGlassBorder),
            modifier = Modifier.padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = RulerGlassElevated.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, RulerGlassBorder)
                ) {
                    IconButton(onClick = onUndo, enabled = uiState.placedPoints.isNotEmpty()) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo",
                            tint = if (uiState.placedPoints.isNotEmpty()) RulerTextPrimary else RulerTextSecondary.copy(alpha = 0.4f)
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = RulerGlassElevated.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, RulerGlassBorder)
                ) {
                    IconButton(onClick = onClear, enabled = uiState.placedPoints.isNotEmpty()) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Clear",
                            tint = if (uiState.placedPoints.isNotEmpty()) RulerTextPrimary else RulerTextSecondary.copy(alpha = 0.4f)
                        )
                    }
                }

                if (uiState.mode != MeasurementMode.LEVEL) {
                    FloatingActionButton(
                        onClick = onAddPoint,
                        containerColor = if (uiState.reticleWorldPoint != null) RulerCyan else RulerGlassElevated,
                        contentColor = if (uiState.reticleWorldPoint != null) RulerObsidian else RulerTextSecondary,
                        shape = CircleShape
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Point", modifier = Modifier.size(28.dp))
                    }
                } else {
                    Button(
                        onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RulerEmerald,
                            contentColor = RulerObsidian
                        )
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save Level")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Log Reading", fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = RulerGlassElevated.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, RulerGlassBorder)
                ) {
                    IconButton(onClick = onSave) {
                        Icon(Icons.Default.Save, contentDescription = "Save Measurement", tint = RulerEmerald)
                    }
                }
            }
        }
    }
}

private fun createBeamCylinderNode(
    engine: com.google.android.filament.Engine,
    a: Point3D,
    b: Point3D,
    material: com.google.android.filament.MaterialInstance
): CylinderNode? {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val dz = b.z - a.z
    val length = sqrt(dx * dx + dy * dy + dz * dz)
    if (length < 0.0005f) return null

    val midpoint = Float3((a.x + b.x) / 2f, (a.y + b.y) / 2f, (a.z + b.z) / 2f)
    val dir = normalize(Float3(dx, dy, dz))
    val up = Float3(0f, 1f, 0f)
    val d = dot(up, dir)
    val orientation = when {
        d > 0.9999f -> Quaternion()
        d < -0.9999f -> Quaternion(1f, 0f, 0f, 0f)
        else -> {
            val axis = cross(up, dir)
            normalize(Quaternion(axis.x, axis.y, axis.z, 1f + d))
        }
    }

    return CylinderNode(
        engine = engine,
        radius = 0.004f,
        height = length,
        materialInstance = material
    ).apply {
        position = midpoint
        quaternion = orientation
    }
}

private fun captureWindowSnapshot(
    context: Context,
    width: Int,
    height: Int,
    scope: CoroutineScope,
    onCaptured: (String?) -> Unit
) {
    val window = context.findActivity()?.window
    if (window == null || width <= 0 || height <= 0) {
        onCaptured(null)
        return
    }

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        PixelCopy.request(
            window,
            bitmap,
            { copyResult ->
                if (copyResult == PixelCopy.SUCCESS) {
                    scope.launch(Dispatchers.IO) {
                        val path = runCatching {
                            val dir = File(context.filesDir, "snapshots").apply { mkdirs() }
                            val file = File(dir, "measure_${System.currentTimeMillis()}.png")
                            FileOutputStream(file).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
                            }
                            file.absolutePath
                        }.getOrNull()
                        bitmap.recycle()
                        withContext(Dispatchers.Main) {
                            onCaptured(path)
                        }
                    }
                } else {
                    bitmap.recycle()
                    onCaptured(null)
                }
            },
            Handler(Looper.getMainLooper())
        )
    } catch (_: IllegalArgumentException) {
        bitmap.recycle()
        onCaptured(null)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
