package com.ruler.ar.ui.ar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Hexagon
import androidx.compose.material.icons.filled.PanoramaFishEye
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShareLocation
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.ruler.ar.domain.model.ArTool
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SnapType
import com.ruler.ar.domain.model.TrackingQuality
import com.ruler.ar.domain.model.UtilityTool
import com.ruler.ar.domain.model.Vector3D
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerSlateSurface
import com.ruler.ar.ui.theme.RulerSummaryViolet
import com.ruler.ar.ui.theme.RulerTapeYellow
import com.ruler.ar.ui.theme.RulerTextSecondary
import com.ruler.ar.ui.theme.RulerWallScanBlue
import io.github.sceneview.ar.ARScene
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ArStudioScreen(
    viewModel: ArStudioViewModel,
    onOpenProjects: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUtilityTool: (UtilityTool) -> Unit,
    onOpenRoomPlannerSheet: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatus()
        }
    }

    var prevSnap by remember { mutableStateOf(SnapType.NONE) }
    LaunchedEffect(uiState.activeSnapType) {
        if (uiState.settings.hapticsEnabled && uiState.activeSnapType != SnapType.NONE && prevSnap == SnapType.NONE) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        prevSnap = uiState.activeSnapType
    }

    // Route non-ARCore devices seamlessly into Zero-Tap Camera Auto-Object Mode!
    LaunchedEffect(Unit) {
        var avail = ArCoreApk.getInstance().checkAvailability(context)
        if (avail.isTransient) {
            delay(250)
            avail = ArCoreApk.getInstance().checkAvailability(context)
        }
        if (!avail.isSupported) {
            onOpenUtilityTool(UtilityTool.AUTO_CAMERA_OBJECT)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            onGrantCamera = { permLauncher.launch(Manifest.permission.CAMERA) },
            onUseScreenRuler = { onOpenUtilityTool(UtilityTool.ON_SCREEN_RULER) }
        )
        return
    }

    var viewportWidth by remember { mutableIntStateOf(1) }
    var viewportHeight by remember { mutableIntStateOf(1) }
    var latestFrame by remember { mutableStateOf<Frame?>(null) }
    var latestSession by remember { mutableStateOf<Session?>(null) }
    var projector by remember { mutableStateOf<WorldScreenProjector?>(null) }

    var showVisualToolGrid by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveTitle by remember { mutableStateOf("") }
    var saveNotes by remember { mutableStateOf("") }
    var capturedSnapshotPath by remember { mutableStateOf<String?>(null) }

    val engine = rememberEngine()
    val materialLoader = rememberMaterialLoader(engine)
    val palette = remember(materialLoader) { ArMaterialPalette(materialLoader) }
    val (reticleRoot, reticleDisc) = remember(engine, palette) {
        ArScene3DRenderer.createReticleAssembly(engine, palette)
    }

    LaunchedEffect(
        uiState.reticleWorldPoint,
        uiState.reticleQuaternion,
        uiState.activeSnapType,
        uiState.draftPhase
    ) {
        val visiblePoint = if (uiState.draftPhase == DraftPhase.EXTRUDING_HEIGHT) null else uiState.reticleWorldPoint
        ArScene3DRenderer.updateReticleTransform(
            reticleRoot = reticleRoot,
            outerDisc = reticleDisc,
            point = visiblePoint,
            quat = uiState.reticleQuaternion,
            isSnapped = uiState.activeSnapType != SnapType.NONE,
            palette = palette
        )
    }

    val scene3DNodes = remember(
        uiState.sceneItems,
        uiState.liveAutoObject,
        uiState.selectedItemId,
        uiState.activeTool,
        uiState.draftPoints,
        uiState.draftPhase,
        uiState.liveExtrudedHeightMeters,
        uiState.settings.beamColor
    ) {
        ArScene3DRenderer.buildSceneNodes(
            engine = engine,
            palette = palette,
            items = uiState.sceneItems,
            liveAutoItem = uiState.liveAutoObject?.previewItem,
            selectedItemId = uiState.selectedItemId,
            activeTool = uiState.activeTool,
            draftPoints = uiState.draftPoints,
            draftPhase = uiState.draftPhase,
            draftPlaneNormal = uiState.draftPlaneNormal,
            liveExtrudedHeight = uiState.liveExtrudedHeightMeters,
            activeBeamHex = uiState.settings.beamColor.hex
        )
    }

    val allChildNodes = remember(scene3DNodes, reticleRoot) {
        scene3DNodes + reticleRoot
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sz ->
                viewportWidth = sz.width.coerceAtLeast(1)
                viewportHeight = sz.height.coerceAtLeast(1)
            }
    ) {
        ARScene(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            materialLoader = materialLoader,
            planeRenderer = uiState.activeTool != ArTool.ROOM_PLAN,
            childNodes = allChildNodes,
            sessionConfiguration = { session, config ->
                config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
                if (session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                    config.depthMode = Config.DepthMode.AUTOMATIC
                }
                config.focusMode = Config.FocusMode.AUTO
            },
            onSessionFailed = { ex ->
                viewModel.onArSessionFailed(ex.localizedMessage ?: "ARCore session could not start.")
            },
            onSessionUpdated = { session, frame ->
                latestSession = session
                latestFrame = frame
                val depthSupported = session.isDepthModeSupported(Config.DepthMode.AUTOMATIC)
                val cam = frame.camera
                val quality = when (cam.trackingState) {
                    TrackingState.TRACKING -> if (depthSupported) TrackingQuality.DEPTH_SUPPORTED else TrackingQuality.PLANE_ONLY
                    TrackingState.PAUSED -> TrackingQuality.INITIALIZING
                    TrackingState.STOPPED -> TrackingQuality.UNAVAILABLE
                }

                val camPose = cam.displayOrientedPose
                val camOrigin = Point3D(camPose.tx(), camPose.ty(), camPose.tz())
                val zAxis = FloatArray(3)
                camPose.getTransformedAxis(2, -1f, zAxis, 0)
                val camRayDir = Vector3D(zAxis[0], zAxis[1], zAxis[2])

                var hitPoint: Point3D? = null
                var surfaceNormal: Vector3D? = null

                if (cam.trackingState == TrackingState.TRACKING) {
                    val hits = frame.hitTest(viewportWidth * 0.5f, viewportHeight * 0.5f)
                    val best = hits.firstOrNull { h ->
                        val t = h.trackable
                        t is DepthPoint ||
                            (t is Plane && t.isPoseInPolygon(h.hitPose)) ||
                            (t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL)
                    }
                    if (best != null) {
                        val pose = best.hitPose
                        hitPoint = Point3D(pose.tx(), pose.ty(), pose.tz())
                        val yAxis = FloatArray(3)
                        val trackable = best.trackable
                        if (trackable is Plane) {
                            trackable.centerPose.getTransformedAxis(1, 1f, yAxis, 0)
                        } else {
                            pose.getTransformedAxis(1, 1f, yAxis, 0)
                        }
                        surfaceNormal = Vector3D(yAxis[0], yAxis[1], yAxis[2])
                    }

                    // Run Zero-Tap ML Kit + Sobel background frame copy when in AUTO_OBJECT mode
                    if (uiState.activeTool == ArTool.AUTO_OBJECT) {
                        val copied = viewModel.autoScanner.tryCaptureCameraCopy(frame, rotationDegrees = 90)
                        if (copied != null) {
                            scope.launch(Dispatchers.Default) {
                                viewModel.autoScanner.analyzeCopiedFrame(copied)
                            }
                        }
                    }
                }

                val liveAutoDetected = if (uiState.activeTool == ArTool.AUTO_OBJECT) {
                    viewModel.autoScanner.resolveLive3DAutoObject(
                        frame = frame,
                        viewportWidth = viewportWidth,
                        viewportHeight = viewportHeight,
                        cameraOrigin = camOrigin,
                        centerHitPoint = hitPoint,
                        centerSurfaceNormal = surfaceNormal,
                        beamColorHex = uiState.settings.beamColor.hex
                    )
                } else null

                val scannedWalls = if (uiState.activeTool == ArTool.ROOM_PLAN) {
                    viewModel.autoScanner.extractAutoScannedWalls(session)
                } else emptyList()

                projector = WorldScreenProjector.fromFrame(frame, viewportWidth, viewportHeight)
                viewModel.updateFrameTracking(
                    quality = quality,
                    depthSupported = depthSupported,
                    cameraOrigin = camOrigin,
                    cameraRayDir = camRayDir,
                    rawHitPoint = hitPoint,
                    rawSurfaceNormal = surfaceNormal,
                    liveAutoDetected = liveAutoDetected,
                    scannedWalls = scannedWalls
                )
            }
        )

        // 2D Overlay (Yellow Edge Pills, Violet P/S/H/V Stacks, Auto-Wall Blue Grids, Broken-Arc Reticle)
        ArOverlay2DCanvas(
            projector = projector,
            uiState = uiState,
            onSelectBadgeItem = { id -> viewModel.selectSceneItem(id) },
            onDeleteBadgeItem = { id -> viewModel.deleteSceneItem(id) },
            onStartPinDrag = { itemId, ptId, sx, sy ->
                if (uiState.settings.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                viewModel.startPinDrag(itemId, ptId, sx, sy)
            },
            onDragPin = { sx, sy ->
                val f = latestFrame
                var movedPt: Point3D? = null
                if (f != null && f.camera.trackingState == TrackingState.TRACKING) {
                    val h = f.hitTest(sx, sy).firstOrNull { hit ->
                        val t = hit.trackable
                        t is DepthPoint || (t is Plane && t.isPoseInPolygon(hit.hitPose))
                    }
                    if (h != null) {
                        val p = h.hitPose
                        movedPt = Point3D(p.tx(), p.ty(), p.tz())
                    }
                }
                viewModel.updatePinDrag(movedPt, sx, sy)
            },
            onStopPinDrag = viewModel::stopPinDrag,
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD Header + Guidance Pill + Right Vertical Action Stack (Undo / Clear / Save / Projects / Settings)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth()
        ) {
            // Left: Unit Quick-Toggle & Active Mode Pill
            Surface(
                onClick = viewModel::cycleQuickUnit,
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.52f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (uiState.reticleWorldPoint != null) RulerEmerald else RulerTapeYellow
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${uiState.activeTool.shortLabel} • ${uiState.settings.lengthUnit.symbol}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Center Floating Toast / Live Headline Pill (matches dark translucent pill in vid_2.mp4 00:01)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 42.dp)
            ) {
                Text(
                    text = uiState.liveHeadline,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }

            // Right Vertical Floating Circles (Settings, Projects, Save, Clear ✂, Undo ↶ — matches vid_4.mp4!)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingVioletCircleButton(
                        icon = Icons.Default.FolderOpen,
                        contentDescription = "Projects",
                        onClick = onOpenProjects
                    )
                    FloatingVioletCircleButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Settings",
                        onClick = onOpenSettings
                    )
                }
                FloatingVioletCircleButton(
                    icon = Icons.Default.ContentCut,
                    contentDescription = "Clear Scene",
                    onClick = viewModel::clearAll
                )
                FloatingVioletCircleButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    onClick = viewModel::undo
                )
                if (uiState.sceneItems.isNotEmpty() || uiState.liveAutoObject != null) {
                    FloatingVioletCircleButton(
                        icon = Icons.Default.Save,
                        contentDescription = "Save Scene",
                        tint = RulerTapeYellow,
                        onClick = {
                            val act = context.findHostActivity()
                            scope.launch {
                                if (act != null && capturedSnapshotPath == null) {
                                    val snapsDir = File(context.filesDir, "snapshots")
                                    capturedSnapshotPath = CleanArSnapshotCapturer.captureCleanSnapshot(
                                        activity = act,
                                        projector = projector,
                                        uiState = uiState,
                                        outputDir = snapsDir
                                    )
                                }
                                saveTitle = ""
                                saveNotes = ""
                                showSaveDialog = true
                            }
                        }
                    )
                }
            }
        }

        // Precision Corner Zoom Loupe when dragging pins or magnetic snapping
        PrecisionCornerLoupe(
            uiState = uiState,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 104.dp)
        )

        // Bottom Dock: Auto-Room Mini 3D Maquette + [Shutter Ring] [+ / ✓ Yellow Circle] [Active Tool Grid Button]
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 18.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Auto-Scanned Room 3D Mini Maquette + "Generate Plan" Button (matches vid_1.mp4!)
            if (uiState.activeTool == ArTool.ROOM_PLAN && uiState.autoScannedWalls.isNotEmpty()) {
                Mini3DRoomMaquette(walls = uiState.autoScannedWalls)
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        val s = latestSession
                        val built = if (s != null) viewModel.autoScanner.buildAutoRoomPlanFromSession(s) else null
                        if (built != null) {
                            viewModel.commitAutoScannedRoom(built.first, built.second) { roomId ->
                                onOpenRoomPlannerSheet(roomId)
                            }
                        } else {
                            viewModel.showStatus("Pan across at least 2 walls and the floor to generate plan")
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = RulerWallScanBlue)
                ) {
                    Icon(Icons.Default.Architecture, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate Plan", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            } else if (uiState.latestRoomPlanId != null) {
                Surface(
                    onClick = { onOpenRoomPlannerSheet(uiState.latestRoomPlanId!!) },
                    shape = RoundedCornerShape(50),
                    color = RulerSummaryViolet.copy(alpha = 0.92f),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "Open 2D/3D Floor Plan",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Iconic 3-Button Camera Bar ([Shutter Ring]  [Yellow + / ✓]  [Tool Mode Icon])
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Clean Photo Capture Shutter Ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .border(3.dp, Color.White, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.32f))
                        .clickable {
                            val act = context.findHostActivity() ?: return@clickable
                            scope.launch {
                                val snapsDir = File(context.filesDir, "snapshots")
                                val path = withContext(Dispatchers.Default) {
                                    CleanArSnapshotCapturer.captureCleanSnapshot(
                                        activity = act,
                                        projector = projector,
                                        uiState = uiState,
                                        outputDir = snapsDir
                                    )
                                }
                                if (path != null) {
                                    capturedSnapshotPath = path
                                    viewModel.saveCurrentScene(snapshotPath = path)
                                }
                            }
                        }
                ) {}

                // Center: Vibrant Yellow `+` / `✓` Circle Button
                val showCheckIcon = uiState.draftPhase == DraftPhase.EXTRUDING_HEIGHT || uiState.canCompleteDraftShape
                FloatingActionButton(
                    onClick = {
                        if (uiState.settings.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        if (uiState.canCompleteDraftShape) {
                            viewModel.onCompleteDraftShape()
                        } else {
                            viewModel.onAddPointClicked(
                                onRoomPlanCompleted = { roomId -> onOpenRoomPlannerSheet(roomId) }
                            )
                        }
                    },
                    shape = CircleShape,
                    containerColor = RulerTapeYellow,
                    contentColor = Color(0xFF111827),
                    modifier = Modifier.size(70.dp)
                ) {
                    Icon(
                        imageVector = if (showCheckIcon) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = if (showCheckIcon) "Finish" else "Pin / Add Point",
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Right: Active Tool Mode Circle Button (opens 3-column visual icon grid!)
                Surface(
                    onClick = { showVisualToolGrid = true },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.24f),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
                    modifier = Modifier.size(58.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForArTool(uiState.activeTool),
                            contentDescription = "Switch Tool",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        // Full-Screen Dark-Blurred 3-Column Visual Tool Grid Overlay (matches vid_2.mp4 00:00!)
        if (showVisualToolGrid) {
            VisualToolGridOverlay(
                activeTool = uiState.activeTool,
                onSelectArTool = { tool ->
                    viewModel.selectTool(tool)
                    showVisualToolGrid = false
                },
                onSelectUtilityTool = { util ->
                    showVisualToolGrid = false
                    onOpenUtilityTool(util)
                },
                onDismiss = { showVisualToolGrid = false }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 112.dp)
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = RulerGlassSurface,
            title = { Text("Save Scene to ${uiState.activeProjectName}", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = saveTitle,
                        onValueChange = { saveTitle = it },
                        label = { Text("Scene Title (optional)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = saveNotes,
                        onValueChange = { saveNotes = it },
                        label = { Text("Notes (optional)") },
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentScene(
                            customTitle = saveTitle,
                            notes = saveNotes,
                            snapshotPath = capturedSnapshotPath
                        )
                        capturedSnapshotPath = null
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel", color = RulerTextSecondary)
                }
            }
        )
    }

    if (uiState.arErrorMessage != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissArError,
            containerColor = RulerGlassSurface,
            title = { Text("Switching to Camera Auto-Scan", color = Color.White) },
            text = { Text(uiState.arErrorMessage ?: "", color = RulerTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissArError()
                        onOpenUtilityTool(UtilityTool.AUTO_CAMERA_OBJECT)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Open Auto Object Camera")
                }
            }
        )
    }
}

@Composable
private fun VisualToolGridOverlay(
    activeTool: ArTool,
    onSelectArTool: (ArTool) -> Unit,
    onSelectUtilityTool: (UtilityTool) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE1A1829))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Measurement Mode", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(ArTool.entries) { tool ->
                    val selected = tool == activeTool
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onSelectArTool(tool) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) Color.White else RulerSummaryViolet.copy(alpha = 0.28f)
                                )
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) RulerTapeYellow else Color.White.copy(alpha = 0.22f),
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = iconForArTool(tool),
                                contentDescription = tool.label,
                                tint = if (selected) Color(0xFF111827) else RulerTapeYellow,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tool.label,
                            color = if (selected) RulerTapeYellow else Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                item(span = { GridItemSpan(3) }) {
                    Text(
                        text = "Companion & Non-AR Tools",
                        color = RulerCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                items(UtilityTool.entries) { util ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onSelectUtilityTool(util) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(RulerSlateSurface)
                                .border(1.dp, RulerCyan.copy(alpha = 0.45f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Category,
                                contentDescription = util.label,
                                tint = RulerCyan,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = util.label,
                            color = Color.White,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

private fun iconForArTool(tool: ArTool): ImageVector = when (tool) {
    ArTool.AUTO_OBJECT -> Icons.Default.AutoAwesome
    ArTool.LINE -> Icons.Default.Straighten
    ArTool.POLYLINE -> Icons.Default.Timeline
    ArTool.POLYLINE_SMOOTH -> Icons.Default.Gesture
    ArTool.RANGEFINDER -> Icons.Default.ShareLocation
    ArTool.HEIGHT -> Icons.Default.Height
    ArTool.ANGLE -> Icons.Default.Timeline
    ArTool.RECTANGLE -> Icons.Default.CropSquare
    ArTool.CIRCLE -> Icons.Default.PanoramaFishEye
    ArTool.POLYGON_AREA -> Icons.Default.Hexagon
    ArTool.POLY_SMOOTH -> Icons.Default.Gesture
    ArTool.BOX_VOLUME -> Icons.Default.ViewInAr
    ArTool.CYLINDER_VOLUME -> Icons.Default.PanoramaFishEye
    ArTool.EXTRUDED_POLY_VOLUME -> Icons.Default.ViewInAr
    ArTool.ROOM_PLAN -> Icons.Default.Architecture
}

@Composable
private fun FloatingVioletCircleButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color(0x99312E81),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
        modifier = Modifier.size(40.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun CameraPermissionGate(
    onGrantCamera: () -> Unit,
    onUseScreenRuler: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RulerObsidian)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = RulerGlassSurface,
            border = BorderStroke(1.dp, RulerGlassBorder)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text("Camera Access for Point & Measure", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Grant camera permission so Ruler AR can automatically detect objects, 3D volumes, and room walls without clicking — or open the On-Screen 2D Ruler.",
                    color = RulerTextSecondary,
                    fontSize = 14.sp
                )
                Button(
                    onClick = onGrantCamera,
                    colors = ButtonDefaults.buttonColors(containerColor = RulerTapeYellow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Grant Camera Permission", color = Color(0xFF111827), fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onUseScreenRuler) {
                    Text("Use On-Screen 2D Ruler Instead", color = RulerCyan)
                }
            }
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
