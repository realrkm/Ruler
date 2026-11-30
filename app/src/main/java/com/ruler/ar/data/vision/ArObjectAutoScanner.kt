package com.ruler.ar.data.vision

import android.graphics.ImageFormat
import android.media.Image
import android.opengl.Matrix
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.ruler.ar.domain.math.AutoDetectionStabilizer
import com.ruler.ar.domain.math.AutoDimensionSolver
import com.ruler.ar.domain.math.SpatialGeometryEngine
import com.ruler.ar.domain.model.AutoScannedWall
import com.ruler.ar.domain.model.LiveAutoDetectedObject
import com.ruler.ar.domain.model.NormalizedRect2D
import com.ruler.ar.domain.model.Point3D
import com.ruler.ar.domain.model.Vector3D
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class Detected2DTarget(
    val boundsNorm: NormalizedRect2D,
    val label: String,
    val confidence: Float,
    val circularityScore: Float,
    val trackingKey: String
)

/**
 * Real-time zero-tap object & wall auto-scanner combining:
 * 1. Bundled on-device ML Kit ObjectDetector (STREAM_MODE, multi-object + classification)
 * 2. Pure-Kotlin Center-Seeded Sobel Luma Contour Segmenter (catches wall frames, windows, doors & boxes)
 * 3. ARCore 16-bit Depth Point-Cloud OBB Fitter + Ray-Plane 3D Solver
 * 4. ARCore Vertical Plane Auto-Wall Extractor
 *
 * Copies a lightweight NV21 frame buffer and closes ARCore's [Image] immediately (< 1ms)
 * so the 60 FPS AR camera pipeline never starves.
 */
@Singleton
class ArObjectAutoScanner @Inject constructor() {

    private val detector: ObjectDetector by lazy {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
        ObjectDetection.getClient(options)
    }

    private val isBusy = AtomicBoolean(false)
    private val stabilizer = AutoDetectionStabilizer(alpha = 0.30f)

    @Volatile
    private var latest2DTarget: Detected2DTarget? = null
    @Volatile
    private var lastAnalyzedTimestampMs: Long = 0L

    fun resetStabilizer() {
        stabilizer.reset()
        latest2DTarget = null
    }

    /**
     * Copies a compact NV21 buffer from [image] on the caller thread, closes [image] immediately,
     * and returns a [CopiedFrameData] safe for background ML Kit + Sobel analysis.
     */
    fun tryCaptureCameraCopy(frame: Frame, rotationDegrees: Int = 90): CopiedFrameData? {
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedTimestampMs < 95L || !isBusy.compareAndSet(false, true)) {
            return null
        }
        var camImage: Image? = null
        return try {
            camImage = frame.acquireCameraImage()
            if (camImage.format != ImageFormat.YUV_420_888) {
                isBusy.set(false)
                return null
            }
            val copied = copyYuv420ToNv21(camImage, rotationDegrees)
            lastAnalyzedTimestampMs = now
            copied
        } catch (_: Throwable) {
            isBusy.set(false)
            null
        } finally {
            runCatching { camImage?.close() }
        }
    }

    fun tryCaptureFromCameraXImage(image: Image, rotationDegrees: Int): CopiedFrameData? {
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedTimestampMs < 95L || !isBusy.compareAndSet(false, true)) {
            return null
        }
        return try {
            if (image.format != ImageFormat.YUV_420_888) {
                isBusy.set(false)
                return null
            }
            lastAnalyzedTimestampMs = now
            copyYuv420ToNv21(image, rotationDegrees)
        } catch (_: Throwable) {
            isBusy.set(false)
            null
        }
    }

    /**
     * Runs ML Kit Object Detection + Sobel radial contour fallback on a background coroutine.
     */
    suspend fun analyzeCopiedFrame(copied: CopiedFrameData): Detected2DTarget? {
        return try {
            val inputImage = InputImage.fromByteArray(
                copied.nv21Bytes,
                copied.width,
                copied.height,
                copied.rotationDegrees,
                InputImage.IMAGE_FORMAT_NV21
            )

            val uprightW = if (copied.rotationDegrees % 180 != 0) copied.height else copied.width
            val uprightH = if (copied.rotationDegrees % 180 != 0) copied.width else copied.height

            val mlBoxes = suspendCancellableCoroutine { cont ->
                detector.process(inputImage)
                    .addOnSuccessListener { list -> if (cont.isActive) cont.resume(list) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
            }

            // Pick the ML Kit object containing or nearest to the center reticle (0.5, 0.5)
            val bestMl = mlBoxes
                .map { obj ->
                    val b = obj.boundingBox
                    val norm = NormalizedRect2D(
                        left = (b.left.toFloat() / uprightW).coerceIn(0.02f, 0.98f),
                        top = (b.top.toFloat() / uprightH).coerceIn(0.02f, 0.98f),
                        right = (b.right.toFloat() / uprightW).coerceIn(0.02f, 0.98f),
                        bottom = (b.bottom.toFloat() / uprightH).coerceIn(0.02f, 0.98f)
                    )
                    obj to norm
                }
                .filter { (_, r) -> r.width in 0.06f..0.92f && r.height in 0.06f..0.92f }
                .minByOrNull { (_, r) ->
                    val insidePenalty = if (0.5f in r.left..r.right && 0.5f in r.top..r.bottom) 0f else 0.35f
                    hypot((r.centerX - 0.5f).toDouble(), (r.centerY - 0.5f).toDouble()).toFloat() + insidePenalty
                }

            val target = if (bestMl != null &&
                hypot((bestMl.second.centerX - 0.5f).toDouble(), (bestMl.second.centerY - 0.5f).toDouble()) < 0.32
            ) {
                val obj = bestMl.first
                val rect = bestMl.second
                val topCat = obj.labels.maxByOrNull { it.confidence }
                val catText = topCat?.text ?: "Detected Object"
                val circularity = estimateCircularityFromLuma(copied, rect)
                Detected2DTarget(
                    boundsNorm = rect,
                    label = catText,
                    confidence = topCat?.confidence ?: 0.82f,
                    circularityScore = circularity,
                    trackingKey = "ml_${obj.trackingId ?: 0}"
                )
            } else {
                // Stage 2 Fallback: Center-Seeded Sobel Gradient Contour Segmenter (catches wall frames, doors, crates, rugs)
                segmentCenterContourFromLuma(copied)
            }

            latest2DTarget = target
            target
        } finally {
            isBusy.set(false)
        }
    }

    /**
     * Fuses the latest 2D detected object target with ARCore 3D Depth / Plane raycasts
     * to produce a rock-steady zero-tap [LiveAutoDetectedObject] on every frame.
     */
    fun resolveLive3DAutoObject(
        frame: Frame,
        viewportWidth: Int,
        viewportHeight: Int,
        cameraOrigin: Point3D,
        centerHitPoint: Point3D?,
        centerSurfaceNormal: Vector3D?,
        beamColorHex: Long
    ): LiveAutoDetectedObject? {
        if (frame.camera.trackingState != TrackingState.TRACKING || viewportWidth <= 1 || viewportHeight <= 1) {
            return null
        }

        val target2D = latest2DTarget
        val supportPt = centerHitPoint
        val supportNorm = centerSurfaceNormal ?: Vector3D.UP

        // Compute inverse View-Projection matrix to unproject screen normalized coords into 3D world rays
        val invVp = computeInverseViewProjection(frame) ?: return null

        if (target2D != null && supportPt != null) {
            val r = target2D.boundsNorm

            // Tier A: Try ARCore 16-bit Depth Cloud OBB fit when horizontal support surface is locked
            if (abs(supportNorm.y) >= 0.42f) {
                val depthCluster = sampleDepthClusterInBounds(frame, r)
                if (depthCluster.size >= 12) {
                    val baseY = depthCluster.minOf { it.y }
                    val fitted = AutoDimensionSolver.fit3DObjectFromPointCluster(
                        clusterPoints = depthCluster,
                        basePlaneY = minOf(baseY, supportPt.y),
                        circularityHint = target2D.circularityScore,
                        colorHex = beamColorHex,
                        label = target2D.label
                    )
                    if (fitted != null) {
                        return stabilizer.smooth(
                            LiveAutoDetectedObject(
                                trackingKey = target2D.trackingKey,
                                shapeKind = fitted.first,
                                categoryLabel = target2D.label,
                                confidence = target2D.confidence,
                                previewItem = fitted.second,
                                screenBoundsNorm = r
                            )
                        )
                    }
                }
            }

            // Tier B: Ray-Plane 3D Frustum + Vertical Extrusion Solver (works on ALL ARCore phones!)
            val tlRay = screenNormToWorldRay(invVp, cameraOrigin, r.left, r.top)
            val tcRay = screenNormToWorldRay(invVp, cameraOrigin, r.centerX, r.top)
            val trRay = screenNormToWorldRay(invVp, cameraOrigin, r.right, r.top)
            val blRay = screenNormToWorldRay(invVp, cameraOrigin, r.left, r.bottom)
            val bcRay = screenNormToWorldRay(invVp, cameraOrigin, r.centerX, r.bottom)
            val brRay = screenNormToWorldRay(invVp, cameraOrigin, r.right, r.bottom)

            // Refine bottom-plane Y if ARCore hits floor directly at bottom-center of 2D box
            val bottomHits = frame.hitTest(r.centerX * viewportWidth, r.bottom * viewportHeight)
            val floorPlaneHit = bottomHits.firstOrNull { h ->
                val t = h.trackable
                t is Plane && t.type == Plane.Type.HORIZONTAL_UPWARD_FACING && t.isPoseInPolygon(h.hitPose)
            }
            val effectiveSupportPt = if (floorPlaneHit != null && abs(supportNorm.y) >= 0.42f) {
                val p = floorPlaneHit.hitPose
                Point3D(p.tx(), p.ty(), p.tz())
            } else supportPt

            val solved = AutoDimensionSolver.solveFrom2DBoxAndPlane(
                cameraOrigin = cameraOrigin,
                supportPoint = effectiveSupportPt,
                supportNormal = supportNorm,
                topLeftRay = tlRay,
                topCenterRay = tcRay,
                topRightRay = trRay,
                bottomLeftRay = blRay,
                bottomCenterRay = bcRay,
                bottomRightRay = brRay,
                circularityScore = target2D.circularityScore,
                colorHex = beamColorHex,
                label = target2D.label
            )
            if (solved != null) {
                return stabilizer.smooth(
                    LiveAutoDetectedObject(
                        trackingKey = target2D.trackingKey,
                        shapeKind = solved.first,
                        categoryLabel = target2D.label,
                        confidence = target2D.confidence,
                        previewItem = solved.second,
                        screenBoundsNorm = r
                    )
                )
            }
        }

        // Tier C: Bounded ARCore Plane Polygon Auto-Wrap (e.g., pointing at a tabletop, rug, or wall panel)
        val centerHits = frame.hitTest(viewportWidth * 0.5f, viewportHeight * 0.5f)
        val planeHit = centerHits.firstOrNull { h ->
            val t = h.trackable
            t is Plane && t.isPoseInPolygon(h.hitPose) && t.extentX in 0.12f..6.0f && t.extentZ in 0.12f..6.0f
        }
        if (planeHit != null) {
            val plane = planeHit.trackable as Plane
            val pose = plane.centerPose
            val hx = plane.extentX * 0.5f
            val hz = plane.extentZ * 0.5f
            val localCorners = arrayOf(
                floatArrayOf(-hx, 0f, -hz),
                floatArrayOf(hx, 0f, -hz),
                floatArrayOf(hx, 0f, hz),
                floatArrayOf(-hx, 0f, hz)
            )
            val worldCorners = localCorners.map { lc ->
                val out = FloatArray(3)
                pose.transformPoint(lc, 0, out, 0)
                Point3D(out[0], out[1], out[2])
            }
            val yAxis = FloatArray(3)
            pose.getTransformedAxis(1, 1f, yAxis, 0)
            val rectItem = com.ruler.ar.domain.model.SceneItem.Rectangle(
                label = if (plane.type == Plane.Type.VERTICAL) "Detected Wall Surface" else "Detected Surface",
                colorHex = beamColorHex,
                corners = worldCorners,
                planeNormal = Vector3D(yAxis[0], yAxis[1], yAxis[2])
            )
            return stabilizer.smooth(
                LiveAutoDetectedObject(
                    trackingKey = "plane_${plane.hashCode()}",
                    shapeKind = com.ruler.ar.domain.model.DetectedShapeKind.SURFACE_POLYGON,
                    categoryLabel = rectItem.label,
                    confidence = 0.78f,
                    previewItem = rectItem,
                    screenBoundsNorm = NormalizedRect2D(0.2f, 0.25f, 0.8f, 0.75f)
                )
            )
        }

        return null
    }

    /**
     * Automatically extracts tracked vertical ARCore wall planes so `ROOM_PLAN` displays
     * the live blue architectural wall grid & 3D mini room maquette without clicking!
     */
    fun extractAutoScannedWalls(session: Session): List<AutoScannedWall> {
        return runCatching {
            session.getAllTrackables(Plane::class.java)
                .filter { plane ->
                    plane.trackingState == TrackingState.TRACKING &&
                        plane.subsumedBy == null &&
                        plane.type == Plane.Type.VERTICAL &&
                        plane.extentX >= 0.35f &&
                        plane.extentZ >= 0.45f
                }
                .map { plane ->
                    val pose = plane.centerPose
                    val hx = plane.extentX * 0.5f
                    val hz = plane.extentZ * 0.5f
                    val locals = arrayOf(
                        floatArrayOf(-hx, 0f, -hz),
                        floatArrayOf(hx, 0f, -hz),
                        floatArrayOf(hx, 0f, hz),
                        floatArrayOf(-hx, 0f, hz)
                    )
                    val corners = locals.map { lc ->
                        val out = FloatArray(3)
                        pose.transformPoint(lc, 0, out, 0)
                        Point3D(out[0], out[1], out[2])
                    }
                    val normalArr = FloatArray(3)
                    pose.getTransformedAxis(1, 1f, normalArr, 0)
                    AutoScannedWall(
                        id = "wall_${plane.hashCode()}",
                        corners3D = corners,
                        normal = Vector3D(normalArr[0], normalArr[1], normalArr[2]),
                        widthMeters = plane.extentX,
                        heightMeters = plane.extentZ
                    )
                }
        }.getOrDefault(emptyList())
    }

    /**
     * Converts auto-scanned ARCore planes (floor polygon or vertical wall intersections)
     * into ordered room floor corners + ceiling height for instant 1-tap "Generate Plan".
     */
    fun buildAutoRoomPlanFromSession(session: Session): Pair<List<Point3D>, Float>? {
        return runCatching {
            val planes = session.getAllTrackables(Plane::class.java)
                .filter { it.trackingState == TrackingState.TRACKING && it.subsumedBy == null }

            val verticalWalls = planes.filter { it.type == Plane.Type.VERTICAL && it.extentX >= 0.4f }
            val floorPlane = planes
                .filter { it.type == Plane.Type.HORIZONTAL_UPWARD_FACING && it.extentX >= 0.6f }
                .minByOrNull { it.centerPose.ty() }

            val floorY = floorPlane?.centerPose?.ty()
                ?: verticalWalls.minOfOrNull { it.centerPose.ty() - it.extentZ * 0.5f }
                ?: return null
            val ceilingH = verticalWalls.maxOfOrNull {
                (it.centerPose.ty() + it.extentZ * 0.5f) - floorY
            }?.coerceIn(1.8f, 4.5f) ?: 2.60f

            // Prefer floor polygon vertices when floor has >= 3 well-separated corners
            if (floorPlane != null) {
                val poly = floorPlane.polygon
                val pts = mutableListOf<Point3D>()
                val pose = floorPlane.centerPose
                var i = 0
                while (i + 1 < poly.limit()) {
                    val out = FloatArray(3)
                    pose.transformPoint(floatArrayOf(poly.get(i), 0f, poly.get(i + 1)), 0, out, 0)
                    val candidate = Point3D(out[0], floorY, out[2])
                    if (pts.none { SpatialGeometryEngine.distance(it, candidate) < 0.25f }) {
                        pts.add(candidate)
                    }
                    i += 2
                }
                if (pts.size >= 3) {
                    return pts to ceilingH
                }
            }

            // Otherwise order endpoints of scanned vertical walls around room centroid
            if (verticalWalls.size >= 2) {
                val rawPts = verticalWalls.flatMap { wall ->
                    val p = wall.centerPose
                    val hx = wall.extentX * 0.5f
                    val a = FloatArray(3)
                    val b = FloatArray(3)
                    p.transformPoint(floatArrayOf(-hx, 0f, 0f), 0, a, 0)
                    p.transformPoint(floatArrayOf(hx, 0f, 0f), 0, b, 0)
                    listOf(Point3D(a[0], floorY, a[2]), Point3D(b[0], floorY, b[2]))
                }
                val merged = mutableListOf<Point3D>()
                for (pt in rawPts) {
                    if (merged.none { SpatialGeometryEngine.distance(it, pt) < 0.30f }) {
                        merged.add(pt)
                    }
                }
                if (merged.size >= 3) {
                    val cx = merged.sumOf { it.x.toDouble() }.toFloat() / merged.size
                    val cz = merged.sumOf { it.z.toDouble() }.toFloat() / merged.size
                    val ordered = merged.sortedBy { kotlin.math.atan2((it.z - cz).toDouble(), (it.x - cx).toDouble()) }
                    return ordered to ceilingH
                }
            }
            null
        }.getOrNull()
    }

    private fun sampleDepthClusterInBounds(frame: Frame, bounds: NormalizedRect2D): List<Point3D> {
        var depthImg: Image? = null
        return try {
            depthImg = frame.acquireDepthImage16Bits()
            val dw = depthImg.width
            val dh = depthImg.height
            val plane = depthImg.planes[0]
            val buf = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride

            val intrinsics = frame.camera.textureIntrinsics
            val focal = intrinsics.focalLength
            val principal = intrinsics.principalPoint
            val imgDims = intrinsics.imageDimensions
            val camPose = frame.camera.pose

            val pts = mutableListOf<Point3D>()
            val steps = 9
            for (iy in 1 until steps) {
                val vNorm = bounds.top + bounds.height * (iy.toFloat() / steps)
                for (ix in 1 until steps) {
                    val uNorm = bounds.left + bounds.width * (ix.toFloat() / steps)
                    // Portrait display (90° CW): camera sensor x corresponds to vNorm, sensor y to (1 - uNorm)
                    val sx = (vNorm * dw).toInt().coerceIn(0, dw - 1)
                    val sy = ((1f - uNorm) * dh).toInt().coerceIn(0, dh - 1)
                    val byteIndex = sy * rowStride + sx * pixelStride
                    if (byteIndex + 1 < buf.limit()) {
                        val lo = buf.get(byteIndex).toInt() and 0xFF
                        val hi = buf.get(byteIndex + 1).toInt() and 0xFF
                        val depthMm = (hi shl 8) or lo
                        if (depthMm in 150..5500) {
                            val zMeters = depthMm / 1000f
                            val camX = ((vNorm * imgDims[0] - principal[0]) / focal[0]) * zMeters
                            val camY = -(((1f - uNorm) * imgDims[1] - principal[1]) / focal[1]) * zMeters
                            val camZ = -zMeters
                            val worldArr = FloatArray(3)
                            camPose.transformPoint(floatArrayOf(camX, camY, camZ), 0, worldArr, 0)
                            pts.add(Point3D(worldArr[0], worldArr[1], worldArr[2]))
                        }
                    }
                }
            }
            pts
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { depthImg?.close() }
        }
    }

    private fun computeInverseViewProjection(frame: Frame): FloatArray? {
        val view = FloatArray(16)
        val proj = FloatArray(16)
        val vp = FloatArray(16)
        val invVp = FloatArray(16)
        frame.camera.getViewMatrix(view, 0)
        frame.camera.getProjectionMatrix(proj, 0, 0.05f, 30f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        return if (Matrix.invertM(invVp, 0, vp, 0)) invVp else null
    }

    private fun screenNormToWorldRay(
        invVp: FloatArray,
        camOrigin: Point3D,
        uNorm: Float,
        vNorm: Float
    ): Vector3D {
        val ndcX = uNorm * 2f - 1f
        val ndcY = 1f - vNorm * 2f
        val farClip = floatArrayOf(ndcX, ndcY, 1f, 1f)
        val world = FloatArray(4)
        Matrix.multiplyMV(world, 0, invVp, 0, farClip, 0)
        val invW = if (abs(world[3]) > 1e-6f) 1f / world[3] else 1f
        val wx = world[0] * invW - camOrigin.x
        val wy = world[1] * invW - camOrigin.y
        val wz = world[2] * invW - camOrigin.z
        val mag = sqrt(wx * wx + wy * wy + wz * wz).coerceAtLeast(1e-5f)
        return Vector3D(wx / mag, wy / mag, wz / mag)
    }

    /**
     * Pure-Kotlin radial Sobel gradient segmenter around screen center `(0.5, 0.5)`.
     * Detects framed wall art, windows, doors, rugs, and tabletop boxes even when ML Kit finds no class!
     */
    private fun segmentCenterContourFromLuma(copied: CopiedFrameData): Detected2DTarget? {
        val w = copied.uprightLumaWidth
        val h = copied.uprightLumaHeight
        val luma = copied.uprightLuma
        if (w < 32 || h < 32 || luma.size < w * h) return null

        val cx = w / 2
        val cy = h / 2
        val numRays = 16
        val hitPointsX = FloatArray(numRays)
        val hitPointsY = FloatArray(numRays)
        var strongEdgeHits = 0

        val maxRadius = (minOf(w, h) * 0.44f).toInt()
        val minRadius = (minOf(w, h) * 0.06f).toInt()

        for (rIdx in 0 until numRays) {
            val angle = 2.0 * PI * rIdx / numRays
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()

            var bestGrad = 0
            var bestStep = (maxRadius * 0.55f).toInt()

            for (step in minRadius..maxRadius step 2) {
                val px = (cx + dx * step).toInt().coerceIn(2, w - 3)
                val py = (cy + dy * step).toInt().coerceIn(2, h - 3)
                val gx = (luma[py * w + px + 1].toInt() and 0xFF) - (luma[py * w + px - 1].toInt() and 0xFF)
                val gy = (luma[(py + 1) * w + px].toInt() and 0xFF) - (luma[(py - 1) * w + px].toInt() and 0xFF)
                val grad = abs(gx) + abs(gy)
                if (grad > bestGrad) {
                    bestGrad = grad
                    bestStep = step
                }
            }
            if (bestGrad >= 26) strongEdgeHits++
            hitPointsX[rIdx] = (cx + dx * bestStep) / w.toFloat()
            hitPointsY[rIdx] = (cy + dy * bestStep) / h.toFloat()
        }

        if (strongEdgeHits < 6) return null

        val left = (hitPointsX.minOrNull() ?: 0.3f).coerceIn(0.05f, 0.90f)
        val right = (hitPointsX.maxOrNull() ?: 0.7f).coerceIn(left + 0.08f, 0.95f)
        val top = (hitPointsY.minOrNull() ?: 0.25f).coerceIn(0.05f, 0.90f)
        val bottom = (hitPointsY.maxOrNull() ?: 0.75f).coerceIn(top + 0.08f, 0.95f)
        val rect = NormalizedRect2D(left, top, right, bottom)

        // Compute radial variance to distinguish circular objects (vases/round tables) from boxes
        val radii = (0 until numRays).map { i ->
            hypot((hitPointsX[i] - rect.centerX).toDouble(), (hitPointsY[i] - rect.centerY).toDouble()).toFloat()
        }
        val meanR = radii.average().toFloat().coerceAtLeast(0.01f)
        val stdR = sqrt(radii.map { (it - meanR) * (it - meanR) }.average()).toFloat()
        val circularity = (1f - (stdR / meanR) * 2.2f).coerceIn(0f, 1f)

        return Detected2DTarget(
            boundsNorm = rect,
            label = if (circularity >= 0.65f) "Cylindrical Object" else "Detected Object",
            confidence = (strongEdgeHits / numRays.toFloat()).coerceIn(0.45f, 0.92f),
            circularityScore = circularity,
            trackingKey = "contour_center"
        )
    }

    private fun estimateCircularityFromLuma(copied: CopiedFrameData, rect: NormalizedRect2D): Float {
        val aspect = minOf(rect.width, rect.height) / maxOf(rect.width, rect.height).coerceAtLeast(0.01f)
        if (aspect < 0.55f) return 0.25f
        val contour = segmentCenterContourFromLuma(copied)
        return contour?.circularityScore ?: 0.35f
    }

    data class CopiedFrameData(
        val nv21Bytes: ByteArray,
        val width: Int,
        val height: Int,
        val rotationDegrees: Int,
        val uprightLuma: ByteArray,
        val uprightLumaWidth: Int,
        val uprightLumaHeight: Int
    )

    private fun copyYuv420ToNv21(image: Image, rotationDegrees: Int): CopiedFrameData {
        val w = image.width
        val h = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val nv21 = ByteArray(w * h + (w * h) / 2)
        val yBuf = yPlane.buffer
        val yRowStride = yPlane.rowStride
        var dstPos = 0
        for (row in 0 until h) {
            yBuf.position(row * yRowStride)
            yBuf.get(nv21, dstPos, w)
            dstPos += w
        }

        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val uvRowStride = uPlane.rowStride
        val uvPixelStride = uPlane.pixelStride
        val halfH = h / 2
        val halfW = w / 2
        for (row in 0 until halfH) {
            val rowStart = row * uvRowStride
            for (col in 0 until halfW) {
                val offset = rowStart + col * uvPixelStride
                nv21[dstPos++] = vBuf.get(offset)
                nv21[dstPos++] = uBuf.get(offset)
            }
        }

        // Also build a fast 4x-downsampled upright luma grid (~160x120) for sub-millisecond Sobel contour analysis
        val scale = 4
        val dsW = (w / scale).coerceAtLeast(16)
        val dsH = (h / scale).coerceAtLeast(16)
        val rot90 = rotationDegrees % 180 != 0
        val upW = if (rot90) dsH else dsW
        val upH = if (rot90) dsW else dsH
        val upLuma = ByteArray(upW * upH)

        for (ry in 0 until dsH) {
            val srcY = ry * scale
            for (rx in 0 until dsW) {
                val srcX = rx * scale
                val lum = nv21[srcY * w + srcX]
                if (rotationDegrees == 90) {
                    val ux = dsH - 1 - ry
                    val uy = rx
                    upLuma[uy * upW + ux] = lum
                } else if (rotationDegrees == 270) {
                    val ux = ry
                    val uy = dsW - 1 - rx
                    upLuma[uy * upW + ux] = lum
                } else {
                    upLuma[ry * upW + rx] = lum
                }
            }
        }

        return CopiedFrameData(
            nv21Bytes = nv21,
            width = w,
            height = h,
            rotationDegrees = rotationDegrees,
            uprightLuma = upLuma,
            uprightLumaWidth = upW,
            uprightLumaHeight = upH
        )
    }
}
