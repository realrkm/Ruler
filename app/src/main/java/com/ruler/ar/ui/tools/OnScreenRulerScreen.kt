package com.ruler.ar.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruler.ar.domain.format.ProUnitFormatter
import com.ruler.ar.domain.math.ScreenRulerCalculator
import com.ruler.ar.domain.model.InchFractionPrecision
import com.ruler.ar.domain.model.LengthUnit
import com.ruler.ar.domain.model.UserSettings
import com.ruler.ar.ui.theme.RulerCyan
import com.ruler.ar.ui.theme.RulerEmerald
import com.ruler.ar.ui.theme.RulerGlassBorder
import com.ruler.ar.ui.theme.RulerGlassSurface
import com.ruler.ar.ui.theme.RulerOrange
import com.ruler.ar.ui.theme.RulerOrangeGlow
import com.ruler.ar.ui.theme.RulerTextSecondary
import kotlin.math.abs
import kotlin.math.hypot

private enum class CaliperMode(val label: String) {
    SINGLE_AXIS("1D Dual Caliper"),
    TWO_AXIS_BOX("2D XY Box")
}

@Composable
fun OnScreenRulerContent(
    settings: UserSettings,
    onSaveCalibration: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dm = context.resources.displayMetrics
    val rawXDpi = dm.xdpi.takeIf { it in 80f..1000f } ?: (dm.densityDpi.toFloat())
    val rawYDpi = dm.ydpi.takeIf { it in 80f..1000f } ?: (dm.densityDpi.toFloat())

    val pxPerMmY = ScreenRulerCalculator.pixelsPerMillimeter(rawYDpi, settings.screenDpiScaleFactor)
    val pxPerInY = ScreenRulerCalculator.pixelsPerInch(rawYDpi, settings.screenDpiScaleFactor)

    var caliperMode by remember { mutableStateOf(CaliperMode.SINGLE_AXIS) }
    var lineTopY by remember { mutableFloatStateOf(160f) }
    var lineBottomY by remember { mutableFloatStateOf(480f) }
    var boxX by remember { mutableFloatStateOf(320f) }
    var boxY by remember { mutableFloatStateOf(420f) }

    var showCalibrationModal by remember { mutableStateOf(false) }
    var cardCalibWidthPx by remember(rawXDpi, settings.screenDpiScaleFactor) {
        mutableFloatStateOf(
            ScreenRulerCalculator.ISO_ID1_CARD_WIDTH_MM *
                ScreenRulerCalculator.pixelsPerMillimeter(rawXDpi, settings.screenDpiScaleFactor)
        )
    }

    val spanMetersY = ScreenRulerCalculator.pixelsToMeters(
        pixels = if (caliperMode == CaliperMode.SINGLE_AXIS) abs(lineBottomY - lineTopY) else boxY,
        rawDpi = rawYDpi,
        scaleFactor = settings.screenDpiScaleFactor
    )
    val spanMetersX = ScreenRulerCalculator.pixelsToMeters(
        pixels = boxX,
        rawDpi = rawXDpi,
        scaleFactor = settings.screenDpiScaleFactor
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(caliperMode) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val pos = change.position
                        if (caliperMode == CaliperMode.SINGLE_AXIS) {
                            if (abs(pos.y - lineTopY) < abs(pos.y - lineBottomY)) {
                                lineTopY = pos.y.coerceIn(0f, size.height.toFloat())
                            } else {
                                lineBottomY = pos.y.coerceIn(0f, size.height.toFloat())
                            }
                        } else {
                            boxX = pos.x.coerceIn(40f, (size.width.toFloat() - 20f).coerceAtLeast(40f))
                            boxY = pos.y.coerceIn(40f, (size.height.toFloat() - 20f).coerceAtLeast(40f))
                        }
                    }
                }
        ) {
            val textPaintLeft = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = 24f
                isFakeBoldText = true
            }
            val textPaintRight = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#38BDF8")
                textSize = 24f
                isFakeBoldText = true
                textAlign = android.graphics.Paint.Align.RIGHT
            }

            // Left Edge: True-Scale Metric Millimeter & Centimeter Graduations
            val totalMm = (size.height / pxPerMmY).toInt()
            for (mm in 0..totalMm) {
                val y = mm * pxPerMmY
                val tickLen = when {
                    mm % 10 == 0 -> 46f
                    mm % 5 == 0 -> 30f
                    else -> 16f
                }
                val alpha = if (mm % 10 == 0) 0.95f else 0.55f
                drawLine(
                    color = Color.White.copy(alpha = alpha),
                    start = Offset(0f, y),
                    end = Offset(tickLen, y),
                    strokeWidth = if (mm % 10 == 0) 2.6f else 1.4f
                )
                if (mm > 0 && mm % 10 == 0) {
                    drawContext.canvas.nativeCanvas.drawText("${mm / 10}", 54f, y + 8f, textPaintLeft)
                }
            }

            // Right Edge: True-Scale Imperial 1/16" Graduations
            val sixteenthStepPx = pxPerInY / 16f
            val totalSixteenths = (size.height / sixteenthStepPx).toInt()
            for (s in 0..totalSixteenths) {
                val y = s * sixteenthStepPx
                val tickLen = when {
                    s % 16 == 0 -> 48f
                    s % 8 == 0 -> 36f
                    s % 4 == 0 -> 26f
                    else -> 15f
                }
                drawLine(
                    color = RulerCyan.copy(alpha = if (s % 16 == 0) 0.95f else 0.5f),
                    start = Offset(size.width, y),
                    end = Offset(size.width - tickLen, y),
                    strokeWidth = if (s % 16 == 0) 2.6f else 1.3f
                )
                if (s > 0 && s % 16 == 0) {
                    drawContext.canvas.nativeCanvas.drawText("${s / 16}\"", size.width - 56f, y + 8f, textPaintRight)
                }
            }

            // Active Caliper Overlay
            if (caliperMode == CaliperMode.SINGLE_AXIS) {
                val yMin = minOf(lineTopY, lineBottomY)
                val yMax = maxOf(lineTopY, lineBottomY)
                drawRect(
                    color = RulerOrange.copy(alpha = 0.14f),
                    topLeft = Offset(0f, yMin),
                    size = Size(size.width, yMax - yMin)
                )
                listOf(lineTopY, lineBottomY).forEach { y ->
                    drawLine(RulerOrangeGlow, Offset(0f, y), Offset(size.width, y), strokeWidth = 14f)
                    drawLine(RulerOrange, Offset(0f, y), Offset(size.width, y), strokeWidth = 4.5f)
                    drawCircle(RulerOrange, radius = 14f, center = Offset(size.width * 0.5f, y))
                    drawCircle(Color.White, radius = 5f, center = Offset(size.width * 0.5f, y))
                }
            } else {
                drawRect(
                    color = RulerOrange.copy(alpha = 0.16f),
                    topLeft = Offset.Zero,
                    size = Size(boxX, boxY)
                )
                drawRect(
                    color = RulerOrange,
                    topLeft = Offset.Zero,
                    size = Size(boxX, boxY),
                    style = Stroke(width = 4f)
                )
                drawLine(
                    color = RulerOrange,
                    start = Offset(boxX, 0f),
                    end = Offset(boxX, size.height),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )
                drawLine(
                    color = RulerOrange,
                    start = Offset(0f, boxY),
                    end = Offset(size.width, boxY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )
                drawCircle(RulerOrange, radius = 16f, center = Offset(boxX, boxY))
                drawCircle(Color.White, radius = 6f, center = Offset(boxX, boxY))
            }
        }

        // Floating Center Readout & Calibration Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RulerGlassSurface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, RulerGlassBorder),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 44.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                if (caliperMode == CaliperMode.SINGLE_AXIS) {
                    Text(
                        text = ProUnitFormatter.formatLength(spanMetersY, LengthUnit.CM),
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${ProUnitFormatter.formatLength(spanMetersY, LengthUnit.MM)}  •  ${
                            ProUnitFormatter.formatLength(spanMetersY, LengthUnit.INCH, InchFractionPrecision.SIXTEENTH)
                        }",
                        color = RulerCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = "${ProUnitFormatter.formatLength(spanMetersX, LengthUnit.MM)} × ${
                            ProUnitFormatter.formatLength(spanMetersY, LengthUnit.MM)
                        }",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Area: ${ProUnitFormatter.formatArea(spanMetersX * spanMetersY, LengthUnit.CM)}",
                        color = RulerEmerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CaliperMode.entries.forEach { mode ->
                        FilterChip(
                            selected = caliperMode == mode,
                            onClick = { caliperMode = mode },
                            label = { Text(mode.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RulerOrange.copy(alpha = 0.25f),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                OutlinedButton(onClick = { showCalibrationModal = true }) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = RulerOrange)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Credit-Card Calibrate (${String.format("%.0f%%", settings.screenDpiScaleFactor * 100f)})", color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }

    if (showCalibrationModal) {
        AlertDialog(
            onDismissRequest = { showCalibrationModal = false },
            containerColor = RulerGlassSurface,
            title = { Text("True-Scale Display Calibration", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Place a standard bank or ID card (85.60 mm wide) horizontally against the orange bar below and adjust the slider until it matches the card's exact width.",
                        color = RulerTextSecondary,
                        fontSize = 13.sp
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        val barW = cardCalibWidthPx.coerceAtMost(size.width)
                        drawRect(
                            color = RulerOrange.copy(alpha = 0.28f),
                            topLeft = Offset(0f, 8f),
                            size = Size(barW, size.height - 16f)
                        )
                        drawRect(
                            color = RulerOrange,
                            topLeft = Offset(0f, 8f),
                            size = Size(barW, size.height - 16f),
                            style = Stroke(width = 3f)
                        )
                    }
                    Slider(
                        value = cardCalibWidthPx,
                        onValueChange = { cardCalibWidthPx = it },
                        valueRange = (rawXDpi * 2.2f)..(rawXDpi * 4.5f),
                        colors = SliderDefaults.colors(thumbColor = RulerOrange, activeTrackColor = RulerOrange)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val newScale = ScreenRulerCalculator.computeCalibrationScaleFactor(
                            measuredPixels = cardCalibWidthPx,
                            rawDpi = rawXDpi
                        )
                        onSaveCalibration(newScale)
                        showCalibrationModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RulerOrange)
                ) {
                    Text("Save Calibration")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onSaveCalibration(1.0f)
                        showCalibrationModal = false
                    }
                ) {
                    Text("Reset 100%", color = RulerCyan)
                }
            }
        )
    }
}
