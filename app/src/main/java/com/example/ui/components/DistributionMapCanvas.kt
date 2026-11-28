package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.model.BirdHotspot
import com.example.model.ChileMacrozone
import com.example.ui.theme.OchreAndes
import com.example.ui.theme.PacificTurquoise

@Composable
fun ChileDistributionMapCanvas(
    latMin: Double = -18.0,
    latMax: Double = -55.9,
    hotspots: List<BirdHotspot> = emptyList(),
    selectedHotspotId: String? = null,
    selectedMacrozone: ChileMacrozone? = null,
    onSelectHotspot: ((BirdHotspot) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary
    val seaTop = PacificTurquoise.copy(alpha = 0.18f)
    val seaBot = primaryColor.copy(alpha = 0.12f)
    val labelTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val latTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(seaTop, seaBot)))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(hotspots) {
                    if (onSelectHotspot != null && hotspots.isNotEmpty()) {
                        detectTapGestures { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nearest = hotspots.minByOrNull { spot ->
                                val px = spot.mapXFraction * w
                                val py = spot.mapYFraction * h
                                val dx = px - offset.x
                                val dy = py - offset.y
                                dx * dx + dy * dy
                            }
                            if (nearest != null) {
                                onSelectHotspot(nearest)
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height

            fun latToY(lat: Double): Float {
                val clamped = lat.coerceIn(-56.0, -17.5)
                val t = ((-17.5 - clamped) / (56.0 - 17.5)).toFloat()
                return (0.04f + t * 0.92f) * h
            }

            fun macrozoneColor(mz: ChileMacrozone): Color = when (mz) {
                ChileMacrozone.NORTE_GRANDE -> Color(0xFFD97736)
                ChileMacrozone.NORTE_CHICO -> OchreAndes
                ChileMacrozone.ZONA_CENTRAL -> primaryColor
                ChileMacrozone.ZONA_SUR -> Color(0xFF2B7A58)
                ChileMacrozone.ZONA_AUSTRAL -> PacificTurquoise
            }

            // 1. Color-coded Macrozona background bands
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            ChileMacrozone.entries.forEach { mz ->
                val yTop = latToY(mz.latStart)
                val yBot = latToY(mz.latEnd)
                val isFocused = selectedMacrozone == mz
                val tint = macrozoneColor(mz).copy(alpha = if (isFocused) 0.24f else 0.08f)
                drawRect(
                    color = tint,
                    topLeft = Offset(0f, yTop),
                    size = Size(w, (yBot - yTop).coerceAtLeast(4f))
                )
                if (mz != ChileMacrozone.NORTE_GRANDE) {
                    drawLine(
                        color = macrozoneColor(mz).copy(alpha = if (isFocused) 0.75f else 0.35f),
                        start = Offset(0f, yTop),
                        end = Offset(w, yTop),
                        strokeWidth = if (isFocused) 2.5f else 1.5f,
                        pathEffect = dashEffect
                    )
                }
            }

            // 2. Mainland silhouette of Chile (Arica -> Estrecho de Magallanes)
            val chileMainland = Path().apply {
                moveTo(w * 0.56f, h * 0.04f)
                lineTo(w * 0.73f, h * 0.06f)
                lineTo(w * 0.78f, h * 0.14f)
                lineTo(w * 0.71f, h * 0.23f)
                lineTo(w * 0.63f, h * 0.33f)
                lineTo(w * 0.59f, h * 0.42f)
                lineTo(w * 0.54f, h * 0.52f)
                lineTo(w * 0.49f, h * 0.62f)
                lineTo(w * 0.48f, h * 0.74f)
                lineTo(w * 0.50f, h * 0.85f)
                lineTo(w * 0.54f, h * 0.90f)
                lineTo(w * 0.42f, h * 0.89f)
                lineTo(w * 0.37f, h * 0.78f)
                lineTo(w * 0.38f, h * 0.67f)
                lineTo(w * 0.41f, h * 0.55f)
                lineTo(w * 0.44f, h * 0.43f)
                lineTo(w * 0.48f, h * 0.31f)
                lineTo(w * 0.50f, h * 0.18f)
                lineTo(w * 0.52f, h * 0.09f)
                close()
            }

            // Isla Grande de Chiloé (~42°S)
            val chiloeIsland = Path().apply {
                moveTo(w * 0.35f, h * 0.61f)
                lineTo(w * 0.39f, h * 0.615f)
                lineTo(w * 0.38f, h * 0.655f)
                lineTo(w * 0.34f, h * 0.65f)
                close()
            }

            // Tierra del Fuego & Cabo de Hornos (~53°-56°S)
            val tierraDelFuego = Path().apply {
                moveTo(w * 0.46f, h * 0.90f)
                lineTo(w * 0.62f, h * 0.91f)
                lineTo(w * 0.63f, h * 0.96f)
                lineTo(w * 0.52f, h * 0.97f)
                lineTo(w * 0.44f, h * 0.94f)
                close()
            }

            val landColor = Color(0xFFE7E2D6)
            val borderColor = primaryColor.copy(alpha = 0.70f)
            listOf(chileMainland, chiloeIsland, tierraDelFuego).forEach { island ->
                drawPath(path = island, color = landColor)
                drawPath(path = island, color = borderColor, style = Stroke(width = 2.6f))
            }

            // 3. Labels for the 5 Macrozonas + Latitude markers on the canvas
            val showMacroLabels = w >= 240f
            if (showMacroLabels) {
                ChileMacrozone.entries.forEach { mz ->
                    val yMid = (latToY(mz.latStart) + latToY(mz.latEnd)) * 0.5f + 7f
                    val isFocused = selectedMacrozone == mz
                    val mzCol = macrozoneColor(mz)
                    labelTextPaint.color = mzCol.copy(alpha = if (isFocused) 1f else 0.85f).toArgb()
                    labelTextPaint.textSize = (w * 0.068f).coerceIn(16f, 24f)
                    val shortName = when (mz) {
                        ChileMacrozone.NORTE_GRANDE -> "N. Grande"
                        ChileMacrozone.NORTE_CHICO -> "N. Chico"
                        ChileMacrozone.ZONA_CENTRAL -> "Central"
                        ChileMacrozone.ZONA_SUR -> "Sur"
                        ChileMacrozone.ZONA_AUSTRAL -> "Austral"
                    }
                    drawContext.canvas.nativeCanvas.drawText(shortName, w * 0.04f, yMid, labelTextPaint)

                    latTextPaint.color = Color(0xFF5A6560).toArgb()
                    latTextPaint.textSize = (w * 0.052f).coerceIn(13f, 18f)
                    val latTxt = "${(-mz.latStart).toInt()}°S"
                    drawContext.canvas.nativeCanvas.drawText(
                        latTxt,
                        w * 0.76f,
                        latToY(mz.latStart) + 14f,
                        latTextPaint
                    )
                }
            }

            // 4. Species latitudinal band (in BirdDetailModal) OR Interactive Hotspots (in MapaGuiaScreen)
            val topY = minOf(latToY(latMin), latToY(latMax))
            val botY = maxOf(latToY(latMin), latToY(latMax))
            val bandHeight = (botY - topY).coerceAtLeast(18f)

            if (hotspots.isEmpty()) {
                drawRect(
                    color = accentColor.copy(alpha = 0.36f),
                    topLeft = Offset(w * 0.33f, topY),
                    size = Size(w * 0.46f, bandHeight)
                )
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.25f, topY),
                    end = Offset(w * 0.82f, topY),
                    strokeWidth = 2.5f
                )
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.25f, topY + bandHeight),
                    end = Offset(w * 0.82f, topY + bandHeight),
                    strokeWidth = 2.5f
                )
            } else {
                hotspots.forEach { spot ->
                    val cx = spot.mapXFraction * w
                    val cy = spot.mapYFraction * h
                    val isSelected = spot.id == selectedHotspotId
                    val mz = ChileMacrozone.fromLatitude(spot.latitude)
                    val pinColor = macrozoneColor(mz)
                    if (isSelected) {
                        drawCircle(
                            color = pinColor.copy(alpha = 0.28f),
                            radius = 28f,
                            center = Offset(cx, cy)
                        )
                    }
                    drawCircle(
                        color = Color.White,
                        radius = if (isSelected) 15f else 11f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = pinColor,
                        radius = if (isSelected) 11f else 7.5f,
                        center = Offset(cx, cy)
                    )
                }
            }
        }
    }
}
