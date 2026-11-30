package com.ruler.ar.ui.tools

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ruler.ar.data.vision.ArObjectAutoScanner
import com.ruler.ar.data.vision.Detected2DTarget
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.AutoDetectionStabilizer
import com.ruler.ar.domain.math.AutoDimensionSolver
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.DetectedShapeKind
import com.ruler.ar.domain.model.LevelReading
import com.ruler.ar.domain.model.LiveAutoDetectedObject
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerObsidian
import com.ruler.ar.ui.theme.RulerSummaryViolet
import com.ruler.ar.ui.theme.RulerTapeYellow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hands-free, zero-click Object Dimension Scanner powered by CameraX ImageAnalysis +
 * On-Device ML Kit ObjectDetector + Radial Sobel Contour + IMU Tilt Trigonometry.
 * Point at any object and its 3D wireframe + edge pills + P/S/H/V summary stack appear automatically!
 */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun CameraAutoObjectContent(
    autoScanner: ArObjectAutoScanner,
    settings: UserSettings,
    levelReading: LevelReading,
    onSaveScene: (String, SceneSourceType, List<SceneItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPerm = it
    }

    if (!hasCameraPerm) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(RulerObsidian),
            contentAlignment = Alignment.Center
        ) {
            Button(
                onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                colors = ButtonDefaults.buttonColors(containerColor = RulerTapeYellow)
            ) {
                Text("Grant Camera for Auto Object Scan", color = Color(0xFF111827), fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    var latest2D by remember { mutableStateOf<Detected2DTarget?>(null) }
    val stabilizer = remember { AutoDetectionStabilizer(alpha = 0.28f) }
    val pinnedItems = remember { mutableStateListOf<LiveAutoDetectedObject>() }
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }

    val liveAutoObj: LiveAutoDetectedObject? = remember(
        latest2D,
        levelReading.cameraElevationDegrees,
        settings.cameraEyeHeightMeters,
        settings.beamColor
    ) {
        val t = latest2D ?: return@remember null
        val raw = AutoDimensionSolver.solveFromNonArCameraBox(
            boxNorm = t.boundsNorm,
            cameraEyeHeightMeters = settings.cameraEyeHeightMeters,
            cameraElevationDegrees = levelReading.cameraElevationDegrees,
            circularityScore = t.circularityScore,
            colorHex = settings.beamColor.hex,
            label = t.label
        )
        raw?.let { stabilizer.smooth(it) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    val provider = future.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { ia ->
                            ia.setAnalyzer(analysisExecutor) { proxy ->
                                val mediaImg = proxy.image
                                val copied = if (mediaImg != null) {
                                    autoScanner.tryCaptureFromCameraXImage(
                                        mediaImg,
                                        proxy.imageInfo.rotationDegrees
                                    )
                                } else null
                                proxy.close()
                                if (copied != null) {
                                    scope.launch(Dispatchers.Default) {
                                        val res = autoScanner.analyzeCopiedFrame(copied)
                                        latest2D = res
                                    }
                                }
                            }
                        }

                    runCatching {
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        // Live 3D Perspective Bounding Wireframe + Broken-Arc Reticle Canvas
        val activeDisplayObjects = buildList {
            addAll(pinnedItems)
            if (liveAutoObj != null) add(liveAutoObj)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            for (det in activeDisplayObjects) {
                val b = det.screenBoundsNorm
                val left = b.left * w
                val right = b.right * w
                val top = b.top * h
                val bottom = b.bottom * h
                val depthShiftX = (right - left) * 0.16f
                val depthShiftY = (bottom - top) * 0.14f

                if (det.shapeKind == DetectedShapeKind.CYLINDER_3D) {
                    val rx = (right - left) * 0.5f
                    val ry = rx * 0.26f
                    val cx = (left + right) * 0.5f
                    val topCy = top + ry
                    val botCy = bottom - ry

                    drawOval(
                        color = RulerTapeYellow.copy(alpha = 0.16f),
                        topLeft = Offset(cx - rx, topCy - ry),
                        size = Size(rx * 2f, ry * 2f)
                    )
                    drawOval(
                        color = RulerTapeYellow,
                        topLeft = Offset(cx - rx, topCy - ry),
                        size = Size(rx * 2f, ry * 2f),
                        style = Stroke(width = 3.8f)
                    )
                    drawOval(
                        color = RulerTapeYellow,
                        topLeft = Offset(cx - rx, botCy - ry),
                        size = Size(rx * 2f, ry * 2f),
                        style = Stroke(width = 3.8f)
                    )
                    for (i in 0 until 12) {
                        val theta = 2.0 * PI * i / 12.0
                        val gx = cx + (cos(theta) * rx).toFloat()
                        val gyOff = (sin(theta) * ry).toFloat()
                        drawLine(
                            color = RulerTapeYellow.copy(alpha = 0.85f),
                            start = Offset(gx, topCy + gyOff),
                            end = Offset(gx, botCy + gyOff),
                            strokeWidth = 2.2f
                        )
                    }
                } else {
                    // 3D Perspective Cuboid Wireframe around detected object
                    val fBL = Offset(left, bottom)
                    val fBR = Offset(right, bottom)
                    val fTR = Offset(right, top + depthShiftY)
                    val fTL = Offset(left, top + depthShiftY)

                    val bBL = Offset(left + depthShiftX, bottom - depthShiftY)
                    val bBR = Offset(right + depthShiftX, bottom - depthShiftY)
                    val bTR = Offset(right + depthShiftX, top)
                    val bTL = Offset(left + depthShiftX, top)

                    val frontFace = Path().apply {
                        moveTo(fBL.x, fBL.y); lineTo(fBR.x, fBR.y); lineTo(fTR.x, fTR.y); lineTo(fTL.x, fTL.y); close()
                    }
                    val topFace = Path().apply {
                        moveTo(fTL.x, fTL.y); lineTo(fTR.x, fTR.y); lineTo(bTR.x, bTR.y); lineTo(bTL.x, bTL.y); close()
                    }
                    drawPath(frontFace, color = RulerTapeYellow.copy(alpha = 0.14f))
                    drawPath(topFace, color = RulerTapeYellow.copy(alpha = 0.20f))

                    val edges = listOf(
                        fBL to fBR, fBR to fTR, fTR to fTL, fTL to fBL,
                        bBL to bBR, bBR to bTR, bTR to bTL, bTL to bBL,
                        fBL to bBL, fBR to bBR, fTR to bTR, fTL to bTL
                    )
                    edges.forEach { (a, bPt) ->
                        drawLine(RulerTapeYellow, a, bPt, strokeWidth = 3.8f, cap = StrokeCap.Round)
                    }
                    listOf(fBL, fBR, fTR, fTL, bTR, bTL).forEach { corner ->
                        drawCircle(RulerTapeYellow, radius = 6.5f, center = corner)
                    }
                }
            }

            // Center 4-Arc Broken Reticle
            val c = Offset(w * 0.5f, h * 0.5f)
            for (q in 0..3) {
                drawArc(
                    color = Color.White.copy(alpha = 0.9f),
                    startAngle = q * 90f + 12f,
                    sweepAngle = 66f,
                    useCenter = false,
                    topLeft = Offset(c.x - 26f, c.y - 26f),
                    size = Size(52f, 52f),
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                )
            }
            drawCircle(RulerTapeYellow, radius = 4.5f, center = c)
        }

        // Yellow Edge Dimension Capsules + Violet Stacked P/S/H/V Pills for each detected object
        activeDisplayObjects.forEachIndexed { index, det ->
            val isPinned = index < pinnedItems.size
            val b = det.screenBoundsNorm
            val vw = viewportSize.width.toFloat()
            val vh = viewportSize.height.toFloat()

            val item = det.previewItem
            val telemetry = AutoDimensionSolver.computeTelemetry(item)

            // Top width & right height yellow capsules
            val (widthLabel, depthLabel, heightLabel) = when (item) {
                is SceneItem.BoxVolume -> {
                    val r = SpatialGeometryEngine.rectangleMetrics(item.baseCorners)
                    Triple(
                        ProUnitFormatter.formatLength(r.widthMeters, settings),
                        ProUnitFormatter.formatLength(r.depthMeters, settings),
                        ProUnitFormatter.formatLength(item.heightMeters, settings)
                    )
                }
                is SceneItem.CylinderVolume -> {
                    val c = SpatialGeometryEngine.circleMetrics(item.center, item.edgePoint)
                    Triple(
                        "Ø ${ProUnitFormatter.formatLength(c.diameterMeters, settings)}",
                        "r ${ProUnitFormatter.formatLength(c.radiusMeters, settings)}",
                        ProUnitFormatter.formatLength(item.heightMeters, settings)
                    )
                }
                else -> Triple("", "", "")
            }

            if (widthLabel.isNotEmpty()) {
                YellowEdgePill(
                    text = widthLabel,
                    xPx = b.centerX * vw,
                    yPx = b.top * vh - 12f
                )
            }
            if (depthLabel.isNotEmpty()) {
                YellowEdgePill(
                    text = depthLabel,
                    xPx = b.left * vw,
                    yPx = (b.top + b.height * 0.22f) * vh
                )
            }
            if (heightLabel.isNotEmpty()) {
                YellowEdgePill(
                    text = heightLabel,
                    xPx = b.right * vw + 18f,
                    yPx = b.centerY * vh
                )
            }

            if (telemetry != null) {
                val lines = buildList {
                    add("P=${ProUnitFormatter.formatLength(telemetry.perimeterMeters, settings)}")
                    add("S=${ProUnitFormatter.formatArea(telemetry.surfaceAreaSqMeters, settings.lengthUnit)}")
                    telemetry.heightMeters?.let { add("H=${ProUnitFormatter.formatLength(it, settings)}") }
                    telemetry.volumeCubicMeters?.let { add("V=${ProUnitFormatter.formatVolume(it, settings.volumeUnit)}") }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.offset {
                        IntOffset(
                            x = (b.centerX * vw - 52f).roundToInt(),
                            y = (b.centerY * vh - 24f).roundToInt()
                        )
                    }
                ) {
                    lines.forEach { line ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = RulerSummaryViolet.copy(alpha = 0.92f)
                        ) {
                            Text(
                                text = line,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.5.dp)
                            )
                        }
                    }
                    if (isPinned) {
                        Surface(
                            shape = CircleShape,
                            color = RulerSummaryViolet,
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { pinnedItems.removeAt(index) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Top Live Status Pill
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Black.copy(alpha = 0.62f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        ) {
            Text(
                text = if (liveAutoObj != null) {
                    "Auto-Detected ${liveAutoObj.categoryLabel} (Zero-Tap Live)"
                } else {
                    "Point camera at any object — dimensions appear automatically"
                },
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        // Bottom Pin `+` & Save Controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(20.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pinnedItems.isNotEmpty()) {
                OutlinedButton(onClick = { pinnedItems.clear() }) {
                    Text("Clear (${pinnedItems.size})", color = Color.White)
                }
            } else {
                Spacer(modifier = Modifier.width(72.dp))
            }

            FloatingActionButton(
                onClick = {
                    liveAutoObj?.let { pinnedItems.add(it) }
                },
                shape = CircleShape,
                containerColor = RulerTapeYellow,
                contentColor = Color(0xFF111827),
                modifier = Modifier.size(66.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Pin Object", modifier = Modifier.size(32.dp))
            }

            Button(
                onClick = {
                    val items = if (pinnedItems.isNotEmpty()) {
                        pinnedItems.map { it.previewItem }
                    } else {
                        listOfNotNull(liveAutoObj?.previewItem)
                    }
                    val title = "Auto Object ${SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())}"
                    onSaveScene(title, SceneSourceType.IMU_TRIG, items)
                },
                colors = ButtonDefaults.buttonColors(containerColor = RulerSummaryViolet)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save", color = Color.White)
            }
        }
    }
}

@Composable
private fun YellowEdgePill(text: String, xPx: Float, yPx: Float) {
    var sz by remember(text) { mutableStateOf(IntSize.Zero) }
    Surface(
        shape = RoundedCornerShape(50),
        color = RulerTapeYellow,
        shadowElevation = 3.dp,
        modifier = Modifier
            .onSizeChanged { sz = it }
            .offset {
                IntOffset(
                    x = (xPx - sz.width * 0.5f).roundToInt(),
                    y = (yPx - sz.height * 0.5f).roundToInt()
                )
            }
    ) {
        Text(
            text = text,
            color = Color(0xFF111827),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}
