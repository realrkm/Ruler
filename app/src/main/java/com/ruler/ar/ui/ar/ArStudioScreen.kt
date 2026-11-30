package com.ruler.ar.ui.ar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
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
import com.google.ar.core.TrackingState
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.model.ArTool
import com.ruler.ar.domain.model.ArToolCategory
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SnapType
import com.ruler.ar.domain.model.TrackingQuality
import com.ruler.ar.domain.model.UtilityTool
import com.ruler.ar.domain.model.Vector3D
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerRed
import com.ruler.ar.ui.theme.RulerSlateSurface
import com.ruler.ar.ui.theme.RulerTextPrimary
import com.ruler.ar.ui.theme.RulerTextSecondary
import io.github.sceneview.ar.ARScene
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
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

    // Haptic pulse when magnetic snap locks
    var prevSnap by remember { mutableStateOf(SnapType.NONE) }
    LaunchedEffect(uiState.activeSnapType) {
        if (uiState.settings.hapticsEnabled && uiState.activeSnapType != SnapType.NONE && prevSnap == SnapType.NONE) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        prevSnap = uiState.activeSnapType
    }

    // Check ARCore availability and route seamlessly to Unified Toolkit when ARCore is absent
    LaunchedEffect(Unit) {
        var avail = ArCoreApk.getInstance().checkAvailability(context)
        if (avail.isTransient) {
            delay(250)
            avail = ArCoreApk.getInstance().checkAvailability(context)
        }
        if (!avail.isSupported) {
            onOpenUtilityTool(UtilityTool.IMU_TRIG)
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
    var projector by remember { mutableStateOf<WorldScreenProjector?>(null) }

    var showToolSheet by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveTitle by remember { mutableStateOf("") }
    var saveNotes by remember { mutableStateOf("") }
    var capturedSnapshotPath by remember { mutableStateOf<String?>(null) }
    var renamingItem by remember { mutableStateOf<SceneItem?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showProjectSheet by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }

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
            planeRenderer = true,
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
                camPose.getTransformedAxis(2, -1f, zAxis, 0) // -Z is forward camera ray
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
                }

                projector = WorldScreenProjector.fromFrame(frame, viewportWidth, viewportHeight)
                viewModel.updateFrameTracking(
                    quality = quality,
                    depthSupported = depthSupported,
                    cameraOrigin = camOrigin,
                    cameraRayDir = camRayDir,
                    rawHitPoint = hitPoint,
                    rawSurfaceNormal = surfaceNormal
                )
            }
        )

        // 2D Projected AR Overlay (Fills, Ticks, Pins, Floating Badges)
        ArOverlay2DCanvas(
            projector = projector,
            uiState = uiState,
            onSelectBadgeItem = { id -> viewModel.selectSceneItem(id) },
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

        // Top Glassmorphic Studio Header + Live Headline Card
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
                // Tracking & Active Project Pill
                Surface(
                    onClick = { showProjectSheet = true },
                    shape = RoundedCornerShape(20.dp),
                    color = RulerGlassSurface.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, RulerGlassBorder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        val dotColor = when (uiState.trackingQuality) {
                            TrackingQuality.DEPTH_SUPPORTED, TrackingQuality.GOOD -> RulerEmerald
                            TrackingQuality.PLANE_ONLY -> RulerCyan
                            TrackingQuality.INITIALIZING -> RulerAmber
                            TrackingQuality.UNAVAILABLE -> RulerRed
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = uiState.activeProjectName,
                            color = RulerTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Quick Actions: Unit Cycle, Toolkit, Projects, Settings
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = viewModel::cycleQuickUnit,
                        shape = RoundedCornerShape(20.dp),
                        color = RulerGlassSurface.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, RulerOrange.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = uiState.settings.lengthUnit.symbol,
                            color = RulerOrange,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    GlassIconButton(
                        icon = Icons.Default.Apps,
                        contentDescription = "Utility Toolkit",
                        tint = RulerCyan,
                        onClick = { showToolSheet = true }
                    )
                    GlassIconButton(
                        icon = Icons.Default.FolderOpen,
                        contentDescription = "Projects",
                        onClick = onOpenProjects
                    )
                    GlassIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Settings",
                        onClick = onOpenSettings
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Primary Live Readout Banner
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = RulerGlassSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color(uiState.settings.beamColor.hex.toInt()).copy(alpha = 0.6f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = uiState.liveHeadline,
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (uiState.activeSnapType != SnapType.NONE) {
                            "Magnet: ${uiState.activeSnapType.label} • ${uiState.activeTool.label}"
                        } else {
                            uiState.activeTool.guidance
                        },
                        color = if (uiState.activeSnapType != SnapType.NONE) RulerEmerald else RulerTextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            // Scene Items Chip Strip (multi-measurement selection, rename, delete, Room Plan Blueprint jump)
            AnimatedVisibility(visible = uiState.sceneItems.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(uiState.sceneItems, key = { it.id }) { item ->
                        val isSel = item.id == uiState.selectedItemId
                        Surface(
                            onClick = { viewModel.selectSceneItem(item.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSel) RulerEmerald.copy(alpha = 0.25f) else RulerGlassSurface.copy(alpha = 0.85f),
                            border = BorderStroke(
                                1.dp,
                                if (isSel) RulerEmerald else RulerGlassBorder
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${item.label}: ${ProUnitFormatter.summarizeItem(item, uiState.settings)}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                                if (item is SceneItem.RoomPlan) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Architecture,
                                        contentDescription = "Open Blueprint",
                                        tint = RulerCyan,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onOpenRoomPlannerSheet(item.id) }
                                    )
                                }
                                if (isSel) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Rename",
                                        tint = RulerCyan,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable {
                                                renamingItem = item
                                                renameText = item.label
                                            }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = RulerRed,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { viewModel.deleteSceneItem(item.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Precision Corner Zoom Loupe (Top-Start below header)
        PrecisionCornerLoupe(
            uiState = uiState,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 132.dp)
        )

        // Room Plan Quick Action Pill when a Room Plan exists in scene
        val latestRoomId = uiState.latestRoomPlanId
        if (latestRoomId != null) {
            Surface(
                onClick = { onOpenRoomPlannerSheet(latestRoomId) },
                shape = RoundedCornerShape(24.dp),
                color = RulerCyan.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, RulerCyan),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 138.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(Icons.Default.Architecture, contentDescription = null, tint = RulerCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("2D/3D Blueprint & Doors", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bottom Controls Dock: Quick Tool Strip + Shutter Row
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Horizontal Quick-Switch Strip of all 12 AR Tools
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(ArTool.entries) { tool ->
                    val selected = tool == uiState.activeTool
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (uiState.settings.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            viewModel.selectTool(tool)
                        },
                        label = {
                            Text(
                                text = tool.shortLabel,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = RulerGlassSurface.copy(alpha = 0.88f),
                            labelColor = RulerTextSecondary,
                            selectedContainerColor = RulerOrange.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = RulerGlassBorder,
                            selectedBorderColor = RulerOrange
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary Action Dock: Undo / Redo / Clear | Center `+` & `✓` | Clean Camera Snap & Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    onClick = viewModel::undo
                )
                GlassIconButton(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    onClick = viewModel::redo
                )

                // Primary `+` Add Point / Extrude Confirm FAB
                FloatingActionButton(
                    onClick = {
                        if (uiState.settings.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        viewModel.onAddPointClicked(
                            onRoomPlanCompleted = { roomId -> onOpenRoomPlannerSheet(roomId) }
                        )
                    },
                    shape = CircleShape,
                    containerColor = RulerOrange,
                    contentColor = Color.White,
                    modifier = Modifier.size(66.dp)
                ) {
                    Icon(
                        imageVector = if (uiState.draftPhase == DraftPhase.EXTRUDING_HEIGHT) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = "Add Point",
                        modifier = Modifier.size(32.dp)
                    )
                }

                // Conditional `✓` Complete Multi-Point Shape button OR Clean AR Photo Shutter
                if (uiState.canCompleteDraftShape) {
                    FloatingActionButton(
                        onClick = {
                            if (uiState.settings.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            viewModel.onCompleteDraftShape()
                        },
                        shape = CircleShape,
                        containerColor = RulerEmerald,
                        contentColor = Color.White,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Finish Shape")
                    }
                } else {
                    GlassIconButton(
                        icon = Icons.Default.CameraAlt,
                        contentDescription = "Clean AR Snapshot",
                        tint = RulerCyan,
                        onClick = {
                            val act = context.findHostActivity() ?: return@GlassIconButton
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
                                    viewModel.showStatus("Captured clean AR measurement photo")
                                }
                            }
                        }
                    )
                }

                // Save Scene to Project OR Clear All
                GlassIconButton(
                    icon = Icons.Default.Save,
                    contentDescription = "Save Scene",
                    tint = RulerEmerald,
                    onClick = {
                        if (uiState.sceneItems.isEmpty()) {
                            viewModel.showStatus("Place at least one measurement before saving")
                        } else {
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
                    }
                )

                GlassIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Clear Scene",
                    tint = RulerRed,
                    onClick = viewModel::clearAll
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 140.dp)
        )
    }

    // All-Tools Suite Drawer (12 AR Tools + 5 Unified Non-AR Utility Tools)
    if (showToolSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolSheet = false },
            containerColor = RulerObsidian
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("AR & Utility Measurement Suite", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)

                ArToolCategory.entries.forEach { cat ->
                    Text(cat.label, color = RulerOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ArTool.entries.filter { it.category == cat }) { tool ->
                            FilterChip(
                                selected = tool == uiState.activeTool,
                                onClick = {
                                    viewModel.selectTool(tool)
                                    showToolSheet = false
                                },
                                label = { Text(tool.label) }
                            )
                        }
                    }
                }

                Text("Precision Utility Toolkit (Non-AR)", color = RulerCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                UtilityTool.entries.forEach { util ->
                    Surface(
                        onClick = {
                            showToolSheet = false
                            onOpenUtilityTool(util)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = RulerSlateSurface,
                        border = BorderStroke(1.dp, RulerGlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(Icons.Default.ViewInAr, contentDescription = null, tint = RulerCyan)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(util.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(util.subtitle, color = RulerTextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Active Project Selector Sheet
    if (showProjectSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProjectSheet = false },
            containerColor = RulerObsidian
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Active Project Folder", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                uiState.projects.forEach { proj ->
                    val isCurrent = proj.id == uiState.activeProjectId
                    Surface(
                        onClick = {
                            viewModel.selectProject(proj.id)
                            showProjectSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) RulerOrange.copy(alpha = 0.22f) else RulerSlateSurface,
                        border = BorderStroke(1.dp, if (isCurrent) RulerOrange else RulerGlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(proj.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("${proj.sceneCount} scenes", color = RulerTextSecondary, fontSize = 12.sp)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newProjectName,
                        onValueChange = { newProjectName = it },
                        placeholder = { Text("New project folder name...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newProjectName.isNotBlank()) {
                                viewModel.createQuickProject(newProjectName)
                                newProjectName = ""
                                showProjectSheet = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                    ) {
                        Text("Create")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // Save Scene Dialog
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
                        label = { Text("Project Notes (optional)") },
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

    // Rename Individual Scene Item Dialog
    if (renamingItem != null) {
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            containerColor = RulerGlassSurface,
            title = { Text("Rename Measurement", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Custom Label (e.g., North Wall)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        renamingItem?.let { viewModel.renameSceneItem(it.id, renameText) }
                        renamingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) {
                    Text("Cancel", color = RulerTextSecondary)
                }
            }
        )
    }

    // AR Session Error Modal (offers immediate jump to Non-AR Toolkit)
    if (uiState.arErrorMessage != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissArError,
            containerColor = RulerGlassSurface,
            title = { Text("AR Session Unavailable", color = Color.White) },
            text = { Text(uiState.arErrorMessage ?: "", color = RulerTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissArError()
                        onOpenUtilityTool(UtilityTool.PHOTO_RULER)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Open Utility Toolkit")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissArError) {
                    Text("Dismiss", color = RulerTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun GlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = RulerGlassSurface.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, RulerGlassBorder),
        modifier = Modifier.size(42.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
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
                Text("Camera Access Required for AR", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Grant camera permission to scan 3D surfaces, room floor plans, and volumes — or open the On-Screen 2D Ruler without camera access.",
                    color = RulerTextSecondary,
                    fontSize = 14.sp
                )
                Button(
                    onClick = onGrantCamera,
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Grant Camera Permission")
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
