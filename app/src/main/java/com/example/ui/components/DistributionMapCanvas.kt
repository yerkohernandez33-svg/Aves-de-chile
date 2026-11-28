package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.model.BirdHotspot
import com.example.model.ChileanZone
import com.example.ui.theme.OchreAndes
import com.example.ui.theme.PacificTurquoise

@Composable
fun ChileDistributionMapCanvas(
    latMin: Double = -18.0,
    latMax: Double = -55.9,
    hotspots: List<BirdHotspot> = emptyList(),
    selectedHotspotId: String? = null,
    onSelectHotspot: ((BirdHotspot) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary
    val seaTop = PacificTurquoise.copy(alpha = 0.16f)
    val seaBot = primaryColor.copy(alpha = 0.10f)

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

            // Latitude grid lines & Zone bands (Norte 0..0.34, Centro 0.34..0.54, Sur 0.54..1.0)
            drawLine(
                color = Color.Gray.copy(alpha = 0.28f),
                start = Offset(0f, h * 0.34f),
                end = Offset(w, h * 0.34f),
                strokeWidth = 2f
            )
            drawLine(
                color = Color.Gray.copy(alpha = 0.28f),
                start = Offset(0f, h * 0.54f),
                end = Offset(w, h * 0.54f),
                strokeWidth = 2f
            )

            // Elongated geographic silhouette of Chile (Arica -> Cabo de Hornos)
            val chilePath = Path().apply {
                moveTo(w * 0.54f, h * 0.04f)
                lineTo(w * 0.72f, h * 0.06f)
                lineTo(w * 0.78f, h * 0.14f)
                lineTo(w * 0.70f, h * 0.24f)
                lineTo(w * 0.62f, h * 0.34f)
                lineTo(w * 0.58f, h * 0.44f)
                lineTo(w * 0.52f, h * 0.54f)
                lineTo(w * 0.47f, h * 0.65f)
                lineTo(w * 0.44f, h * 0.76f)
                lineTo(w * 0.48f, h * 0.86f)
                lineTo(w * 0.62f, h * 0.94f)
                lineTo(w * 0.55f, h * 0.97f)
                lineTo(w * 0.39f, h * 0.91f)
                lineTo(w * 0.34f, h * 0.79f)
                lineTo(w * 0.36f, h * 0.65f)
                lineTo(w * 0.40f, h * 0.52f)
                lineTo(w * 0.43f, h * 0.39f)
                lineTo(w * 0.48f, h * 0.25f)
                lineTo(w * 0.50f, h * 0.12f)
                close()
            }

            drawPath(
                path = chilePath,
                color = Color(0xFFE7E2D6)
            )
            drawPath(
                path = chilePath,
                color = primaryColor.copy(alpha = 0.65f),
                style = Stroke(width = 3f)
            )

            // Highlight species latitudinal distribution band (-17.5 -> 0.04f, -56.0 -> 0.96f)
            fun latToY(lat: Double): Float {
                val clamped = lat.coerceIn(-56.0, -17.5)
                val t = ((-17.5 - clamped) / (56.0 - 17.5)).toFloat()
                return (0.04f + t * 0.92f) * h
            }

            val topY = minOf(latToY(latMin), latToY(latMax))
            val botY = maxOf(latToY(latMin), latToY(latMax))
            val bandHeight = (botY - topY).coerceAtLeast(18f)

            if (hotspots.isEmpty()) {
                // Distribution overlay inside Chile bounds
                drawRect(
                    color = accentColor.copy(alpha = 0.38f),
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
                    val pinColor = when (spot.zone) {
                        ChileanZone.NORTE -> OchreAndes
                        ChileanZone.CENTRO -> primaryColor
                        ChileanZone.SUR -> accentColor
                    }
                    if (isSelected) {
                        drawCircle(
                            color = pinColor.copy(alpha = 0.26f),
                            radius = 28f,
                            center = Offset(cx, cy)
                        )
                    }
                    drawCircle(
                        color = Color.White,
                        radius = if (isSelected) 16f else 12f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = pinColor,
                        radius = if (isSelected) 12f else 8f,
                        center = Offset(cx, cy)
                    )
                }
            }
        }
    }
}
