package com.ruler.ar.ui.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.PhotoScaleCalculator
import com.ruler.ar.domain.math.ReferenceObjectPreset
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.NormalizedPoint2D
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.SceneSourceType
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.ui.theme.RulerAmber
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerOrangeGlow
import com.ruler.ar.ui.theme.RulerRed
import com.ruler.ar.ui.theme.RulerTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot

private enum class PhotoDrawTool(val label: String) {
    LINE("Line"),
    POLYLINE("Polyline"),
    ANGLE("Angle"),
    POLYGON("Area")
}

@Composable
fun PhotoRulerContent(
    settings: UserSettings,
    onSaveScene: (
        title: String,
        sourceType: SceneSourceType,
        items: List<SceneItem>,
        sourcePhotoPath: String?,
        refMetersPerNorm: Float?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var savedPhotoPath by remember { mutableStateOf<String?>(null) }
    var showLiveCapture by remember { mutableStateOf(false) }

    var selectedPreset by remember { mutableStateOf(ReferenceObjectPreset.CREDIT_CARD_LONG) }
    var customRefMeters by remember { mutableFloatStateOf(0.10f) }
    var showCustomRefDialog by remember { mutableStateOf(false) }
    var customRefInput by remember { mutableStateOf("10.0") }

    // Reference arrow endpoints in normalized [0..1] image coordinates
    var refStart by remember { mutableStateOf(NormalizedPoint2D(0.25f, 0.72f)) }
    var refEnd by remember { mutableStateOf(NormalizedPoint2D(0.55f, 0.72f)) }

    var activeTool by remember { mutableStateOf(PhotoDrawTool.LINE) }
    val draftPoints = remember { mutableStateListOf<NormalizedPoint2D>() }
    val committedItems = remember { mutableStateListOf<SceneItem>() }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loaded = loadOrientedBitmapFromUri(context, uri)
                if (loaded != null) {
                    photoBitmap = loaded.first
                    savedPhotoPath = loaded.second
                    committedItems.clear()
                    draftPoints.clear()
                }
            }
        }
    }

    if (showLiveCapture) {
        PhotoCameraCaptureBox(
            onPhotoCaptured = { file ->
                scope.launch {
                    val loaded = loadOrientedBitmapFromFile(file)
                    if (loaded != null) {
                        photoBitmap = loaded
                        savedPhotoPath = file.absolutePath
                        committedItems.clear()
                        draftPoints.clear()
                    }
                    showLiveCapture = false
                }
            },
            onCancel = { showLiveCapture = false }
        )
        return
    }

    val bmp = photoBitmap
    if (bmp == null) {
        // Empty Photo Ruler Landing Card
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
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
                    Text("Photo Ruler (2D Reference Scale)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Snap a photo or pick one from your gallery containing a known reference object (Credit Card, A4 sheet, Door, or Custom size), then measure any length, angle, or area inside the photo.",
                        color = RulerTextSecondary,
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = { showLiveCapture = true },
                        colors = ButtonDefaults.buttonColors(containerColor = RulerOrange),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Capture New Photo")
                    }
                    OutlinedButton(
                        onClick = {
                            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = RulerCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import Photo from Gallery", color = Color.White)
                    }
                }
            }
        }
        return
    }

    val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
    val refMeters = if (selectedPreset == ReferenceObjectPreset.CUSTOM) customRefMeters else selectedPreset.meters
    val metersPerNormWidth = PhotoScaleCalculator.metersPerNormalizedWidth(
        refStart = refStart,
        refEnd = refEnd,
        imageAspectRatio = aspect,
        knownReferenceMeters = refMeters
    ) ?: 1.0f

    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }

    // Compute fitted image rectangle inside container
    val containerAspect = containerSize.width.toFloat() / containerSize.height.coerceAtLeast(1).toFloat()
    val (imgDrawW, imgDrawH) = if (aspect > containerAspect) {
        containerSize.width.toFloat() to (containerSize.width.toFloat() / aspect)
    } else {
        (containerSize.height.toFloat() * aspect) to containerSize.height.toFloat()
    }
    val imgLeft = (containerSize.width - imgDrawW) * 0.5f
    val imgTop = (containerSize.height - imgDrawH) * 0.5f

    fun normToScreen(pt: NormalizedPoint2D): Offset = Offset(
        x = imgLeft + pt.u * imgDrawW,
        y = imgTop + pt.v * imgDrawH
    )

    fun screenToNorm(pos: Offset): NormalizedPoint2D = NormalizedPoint2D(
        u = ((pos.x - imgLeft) / imgDrawW.coerceAtLeast(1f)).coerceIn(0f, 1f),
        v = ((pos.y - imgTop) / imgDrawH.coerceAtLeast(1f)).coerceIn(0f, 1f)
    )

    fun commitPhotoDraft(pts2D: List<NormalizedPoint2D>) {
        val pts3D = pts2D.map { PhotoScaleCalculator.toMetricPoint3D(it, aspect, metersPerNormWidth) }
        val idx = committedItems.size + 1
        val item: SceneItem? = when (activeTool) {
            PhotoDrawTool.LINE -> if (pts3D.size >= 2) {
                SceneItem.Line(label = "Photo Line $idx", start = pts3D[0], end = pts3D[1], normalized2D = pts2D)
            } else null
            PhotoDrawTool.POLYLINE -> if (pts3D.size >= 2) {
                SceneItem.Polyline(label = "Photo Path $idx", points = pts3D, normalized2D = pts2D)
            } else null
            PhotoDrawTool.ANGLE -> if (pts3D.size >= 3) {
                SceneItem.Angle(label = "Photo Angle $idx", armA = pts3D[0], vertex = pts3D[1], armB = pts3D[2], normalized2D = pts2D)
            } else null
            PhotoDrawTool.POLYGON -> if (pts3D.size >= 3) {
                SceneItem.PolygonArea(label = "Photo Area $idx", vertices = pts3D, normalized2D = pts2D)
            } else null
        }
        if (item != null) {
            committedItems.add(item)
            draftPoints.clear()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Reference Preset Bar
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(ReferenceObjectPreset.entries) { preset ->
                FilterChip(
                    selected = selectedPreset == preset,
                    onClick = {
                        selectedPreset = preset
                        if (preset == ReferenceObjectPreset.CUSTOM) {
                            showCustomRefDialog = true
                        }
                    },
                    label = { Text(preset.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RulerAmber.copy(alpha = 0.25f),
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Photo Interactive Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { containerSize = it }
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Source Photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(activeTool, imgLeft, imgTop, imgDrawW, imgDrawH, metersPerNormWidth) {
                        var draggingRefHandle: Int? = null // 0 = refStart, 1 = refEnd
                        detectDragGestures(
                            onDragStart = { down ->
                                val rs = normToScreen(refStart)
                                val re = normToScreen(refEnd)
                                draggingRefHandle = when {
                                    hypot((down.x - rs.x).toDouble(), (down.y - rs.y).toDouble()) < 48f -> 0
                                    hypot((down.x - re.x).toDouble(), (down.y - re.y).toDouble()) < 48f -> 1
                                    else -> null
                                }
                            },
                            onDrag = { change, _ ->
                                if (draggingRefHandle != null) {
                                    change.consume()
                                    val n = screenToNorm(change.position)
                                    if (draggingRefHandle == 0) refStart = n else refEnd = n
                                }
                            },
                            onDragEnd = { draggingRefHandle = null }
                        )
                    }
                    .pointerInput(activeTool, imgLeft, imgTop, imgDrawW, imgDrawH, metersPerNormWidth) {
                        detectTapGestures { tap ->
                            val n = screenToNorm(tap)
                            draftPoints.add(n)
                            if (activeTool == PhotoDrawTool.LINE && draftPoints.size == 2) {
                                commitPhotoDraft(draftPoints.toList())
                            } else if (activeTool == PhotoDrawTool.ANGLE && draftPoints.size == 3) {
                                commitPhotoDraft(draftPoints.toList())
                            }
                        }
                    }
            ) {
                val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    textSize = 28f
                    isFakeBoldText = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
                }

                // 1. Amber Reference Calibration Bar
                val rs = normToScreen(refStart)
                val re = normToScreen(refEnd)
                drawLine(RulerAmber.copy(alpha = 0.35f), rs, re, strokeWidth = 16f, cap = StrokeCap.Round)
                drawLine(RulerAmber, rs, re, strokeWidth = 6f, cap = StrokeCap.Round)
                drawCircle(RulerAmber, radius = 14f, center = rs)
                drawCircle(RulerAmber, radius = 14f, center = re)
                drawContext.canvas.nativeCanvas.drawText(
                    "REF: ${ProUnitFormatter.formatLength(refMeters, settings)}",
                    (rs.x + re.x) * 0.5f,
                    (rs.y + re.y) * 0.5f - 18f,
                    labelPaint
                )

                // 2. Committed Photo Measurements (recomputed dynamically if Reference Bar moves!)
                for (item in committedItems) {
                    val normPts = when (item) {
                        is SceneItem.Line -> item.normalized2D
                        is SceneItem.Polyline -> item.normalized2D
                        is SceneItem.Angle -> item.normalized2D
                        is SceneItem.PolygonArea -> item.normalized2D
                        else -> emptyList()
                    }
                    if (normPts.size >= 2) {
                        val sPts = normPts.map(::normToScreen)
                        val live3D = normPts.map { PhotoScaleCalculator.toMetricPoint3D(it, aspect, metersPerNormWidth) }

                        if (item is SceneItem.PolygonArea && sPts.size >= 3) {
                            val p = Path().apply {
                                moveTo(sPts[0].x, sPts[0].y)
                                for (i in 1 until sPts.size) lineTo(sPts[i].x, sPts[i].y)
                                close()
                            }
                            drawPath(p, color = RulerOrange.copy(alpha = 0.2f))
                            for (i in sPts.indices) {
                                drawLine(RulerOrange, sPts[i], sPts[(i + 1) % sPts.size], 5f, cap = StrokeCap.Round)
                            }
                            val area = SpatialGeometryEngine.polygonArea3D(live3D)
                            val cx = sPts.sumOf { it.x.toDouble() }.toFloat() / sPts.size
                            val cy = sPts.sumOf { it.y.toDouble() }.toFloat() / sPts.size
                            drawContext.canvas.nativeCanvas.drawText(
                                ProUnitFormatter.formatArea(area, settings.lengthUnit),
                                cx, cy, labelPaint
                            )
                        } else if (item is SceneItem.Angle && sPts.size >= 3) {
                            drawLine(RulerCyan, sPts[1], sPts[0], 5f, cap = StrokeCap.Round)
                            drawLine(RulerCyan, sPts[1], sPts[2], 5f, cap = StrokeCap.Round)
                            val deg = PhotoScaleCalculator.angle2DDegrees(normPts[0], normPts[1], normPts[2], aspect)
                            drawContext.canvas.nativeCanvas.drawText(
                                ProUnitFormatter.formatAngle(deg),
                                sPts[1].x, sPts[1].y - 22f, labelPaint
                            )
                        } else {
                            for (i in 0 until sPts.size - 1) {
                                drawLine(RulerOrangeGlow, sPts[i], sPts[i + 1], 14f, cap = StrokeCap.Round)
                                drawLine(RulerOrange, sPts[i], sPts[i + 1], 5f, cap = StrokeCap.Round)
                                val d = SpatialGeometryEngine.distance(live3D[i], live3D[i + 1])
                                drawContext.canvas.nativeCanvas.drawText(
                                    ProUnitFormatter.formatLength(d, settings),
                                    (sPts[i].x + sPts[i + 1].x) * 0.5f,
                                    (sPts[i].y + sPts[i + 1].y) * 0.5f - 16f,
                                    labelPaint
                                )
                            }
                        }
                        sPts.forEach { p ->
                            drawCircle(RulerOrange, radius = 9f, center = p)
                            drawCircle(Color.White, radius = 4f, center = p)
                        }
                    }
                }

                // 3. Active Draft Points
                val dScreen = draftPoints.map(::normToScreen)
                for (i in 0 until dScreen.size - 1) {
                    drawLine(RulerEmerald, dScreen[i], dScreen[i + 1], 4.5f, cap = StrokeCap.Round)
                }
                dScreen.forEach { p ->
                    drawCircle(RulerEmerald, radius = 10f, center = p)
                }
            }
        }

        // Bottom Photo Ruler Controls
        Surface(
            color = RulerGlassSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PhotoDrawTool.entries.forEach { tool ->
                        FilterChip(
                            selected = activeTool == tool,
                            onClick = {
                                activeTool = tool
                                draftPoints.clear()
                            },
                            label = { Text(tool.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        IconButton(onClick = { showLiveCapture = true }) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "New Photo", tint = RulerCyan)
                        }
                        IconButton(
                            onClick = {
                                galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Gallery", tint = RulerCyan)
                        }
                        IconButton(
                            onClick = {
                                if (draftPoints.isNotEmpty()) draftPoints.removeAt(draftPoints.lastIndex)
                                else if (committedItems.isNotEmpty()) committedItems.removeAt(committedItems.lastIndex)
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                draftPoints.clear()
                                committedItems.clear()
                            }
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Clear", tint = RulerRed)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if ((activeTool == PhotoDrawTool.POLYLINE && draftPoints.size >= 2) ||
                            (activeTool == PhotoDrawTool.POLYGON && draftPoints.size >= 3)
                        ) {
                            Button(
                                onClick = { commitPhotoDraft(draftPoints.toList()) },
                                colors = ButtonDefaults.buttonColors(containerColor = RulerEmerald)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Finish")
                            }
                        }

                        Button(
                            onClick = {
                                // Re-bake latest calibrated 3D metric points before saving
                                val refreshed = committedItems.map { item ->
                                    when (item) {
                                        is SceneItem.Line -> {
                                            val p = item.normalized2D.map { PhotoScaleCalculator.toMetricPoint3D(it, aspect, metersPerNormWidth) }
                                            if (p.size >= 2) item.copy(start = p[0], end = p[1]) else item
                                        }
                                        is SceneItem.Polyline -> item.copy(
                                            points = item.normalized2D.map { PhotoScaleCalculator.toMetricPoint3D(it, aspect, metersPerNormWidth) }
                                        )
                                        is SceneItem.PolygonArea -> item.copy(
                                            vertices = item.normalized2D.map { PhotoScaleCalculator.toMetricPoint3D(it, aspect, metersPerNormWidth) }
                                        )
                                        else -> item
                                    }
                                }
                                val title = "Photo Measure ${SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())}"
                                onSaveScene(title, SceneSourceType.PHOTO_RULER, refreshed, savedPhotoPath, metersPerNormWidth)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
            }
        }
    }

    if (showCustomRefDialog) {
        AlertDialog(
            onDismissRequest = { showCustomRefDialog = false },
            containerColor = RulerGlassSurface,
            title = { Text("Custom Reference Size", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = customRefInput,
                    onValueChange = { customRefInput = it },
                    label = { Text("Reference length in centimeters (cm)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cm = customRefInput.toFloatOrNull()?.coerceIn(0.5f, 2000f) ?: 10f
                        customRefMeters = cm / 100f
                        showCustomRefDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Apply")
                }
            }
        )
    }
}

@Composable
private fun PhotoCameraCaptureBox(
    onPhotoCaptured: (File) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageCapture = remember { ImageCapture.Builder().build() }

    Box(modifier = Modifier.fillMaxSize()) {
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
                    runCatching {
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(28.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) {
                Text("Cancel", color = Color.White, fontWeight = FontWeight.Bold)
            }
            FloatingActionButton(
                onClick = {
                    val dir = File(context.filesDir, "photo_ruler").apply { mkdirs() }
                    val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
                    val output = ImageCapture.OutputFileOptions.Builder(file).build()
                    imageCapture.takePicture(
                        output,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                                onPhotoCaptured(file)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                onCancel()
                            }
                        }
                    )
                },
                shape = CircleShape,
                containerColor = RulerOrange,
                contentColor = Color.White,
                modifier = Modifier.size(68.dp)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Snap Photo", modifier = Modifier.size(30.dp))
            }
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

private suspend fun loadOrientedBitmapFromUri(context: Context, uri: Uri): Pair<Bitmap, String>? =
    withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "photo_ruler").apply { mkdirs() }
            val copyFile = File(dir, "imported_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(copyFile).use { output -> input.copyTo(output) }
            } ?: return@withContext null
            val bmp = loadOrientedBitmapFromFile(copyFile) ?: return@withContext null
            bmp to copyFile.absolutePath
        }.getOrNull()
    }

private suspend fun loadOrientedBitmapFromFile(file: File): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > 2048 || opts.outHeight / sample > 2048) {
            sample *= 2
        }
        val raw = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return@withContext null

        val exif = ExifInterface(file.absolutePath)
        val rot = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rot == 0f) raw else {
            val matrix = Matrix().apply { postRotate(rot) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        }
    }.getOrNull()
}
