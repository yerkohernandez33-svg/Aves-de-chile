package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Park
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.LocationBiomeState
import com.example.ui.theme.BiomeStyle

@Composable
fun BiomeBackdrop(
    biome: BiomeStyle,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val top by animateColorAsState(biome.topColor, tween(650), label = "top")
    val mid by animateColorAsState(biome.midColor, tween(650), label = "mid")
    val bot by animateColorAsState(biome.bottomColor, tween(650), label = "bot")
    val surfaceColor = MaterialTheme.colorScheme.background

    Box(modifier = modifier.fillMaxSize().background(surfaceColor)) {
        // Upper atmospheric biome banner that blends seamlessly into content background
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
        ) {
            val w = size.width
            val h = size.height

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(top, mid, bot.copy(alpha = 0.72f), surfaceColor)
                ),
                size = Size(w, h)
            )

            // Sun / atmospheric orb
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = w * 0.14f,
                center = Offset(w * 0.82f, h * 0.24f)
            )

            when (biome) {
                BiomeStyle.URBANO -> {
                    val bColor = Color.Black.copy(alpha = 0.16f)
                    val heights = listOf(0.45f, 0.62f, 0.38f, 0.70f, 0.50f, 0.58f, 0.42f, 0.65f)
                    val bw = w / heights.size
                    heights.forEachIndexed { idx, hf ->
                        val bh = h * 0.48f * hf
                        drawRect(
                            color = bColor,
                            topLeft = Offset(idx * bw + 4f, h * 0.78f - bh),
                            size = Size(bw - 8f, bh)
                        )
                    }
                    // Plaza trees silhouette
                    for (i in 0..4) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.10f),
                            radius = w * 0.055f,
                            center = Offset(w * (0.12f + i * 0.2f), h * 0.76f)
                        )
                    }
                }

                BiomeStyle.RURAL -> {
                    val hillBack = Path().apply {
                        moveTo(0f, h * 0.78f)
                        quadraticTo(w * 0.28f, h * 0.52f, w * 0.62f, h * 0.68f)
                        quadraticTo(w * 0.82f, h * 0.76f, w, h * 0.60f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(hillBack, Color.Black.copy(alpha = 0.12f))

                    val hillFront = Path().apply {
                        moveTo(0f, h * 0.84f)
                        quadraticTo(w * 0.35f, h * 0.68f, w * 0.72f, h * 0.79f)
                        quadraticTo(w * 0.90f, h * 0.84f, w, h * 0.74f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(hillFront, Color.Black.copy(alpha = 0.18f))
                }

                BiomeStyle.MONTANA -> {
                    val farPeaks = Path().apply {
                        moveTo(0f, h * 0.80f)
                        lineTo(w * 0.18f, h * 0.40f)
                        lineTo(w * 0.34f, h * 0.66f)
                        lineTo(w * 0.52f, h * 0.30f)
                        lineTo(w * 0.70f, h * 0.62f)
                        lineTo(w * 0.88f, h * 0.36f)
                        lineTo(w, h * 0.58f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(farPeaks, Color.Black.copy(alpha = 0.20f))

                    // Snow caps
                    val snowCap = Path().apply {
                        moveTo(w * 0.52f, h * 0.30f)
                        lineTo(w * 0.45f, h * 0.44f)
                        lineTo(w * 0.52f, h * 0.41f)
                        lineTo(w * 0.58f, h * 0.45f)
                        close()
                    }
                    drawPath(snowCap, Color.White.copy(alpha = 0.24f))
                }

                BiomeStyle.PLAYA -> {
                    for (waveIdx in 0..2) {
                        val yBase = h * (0.58f + waveIdx * 0.10f)
                        val wavePath = Path().apply {
                            moveTo(0f, yBase)
                            quadraticTo(w * 0.25f, yBase - 18f, w * 0.5f, yBase)
                            quadraticTo(w * 0.75f, yBase + 18f, w, yBase)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(wavePath, Color.White.copy(alpha = 0.08f + waveIdx * 0.04f))
                    }
                }

                BiomeStyle.BOSQUE -> {
                    val canopy = Path().apply {
                        moveTo(0f, h * 0.75f)
                        val count = 10
                        val step = w / count
                        for (i in 0 until count) {
                            val peakY = if (i % 2 == 0) h * 0.48f else h * 0.56f
                            lineTo(i * step + step * 0.5f, peakY)
                            lineTo((i + 1) * step, h * 0.74f)
                        }
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(canopy, Color.Black.copy(alpha = 0.19f))
                }
            }
        }
        content()
    }
}

fun biomeIcon(biome: BiomeStyle): ImageVector = when (biome) {
    BiomeStyle.URBANO -> Icons.Filled.Apartment
    BiomeStyle.RURAL -> Icons.Filled.Park
    BiomeStyle.MONTANA -> Icons.Filled.Landscape
    BiomeStyle.PLAYA -> Icons.Filled.BeachAccess
    BiomeStyle.BOSQUE -> Icons.Filled.Forest
}

@Composable
fun BiomeLocationHeaderBar(
    locationState: LocationBiomeState,
    onRequestGps: () -> Unit,
    onSelectBiome: (BiomeStyle) -> Unit,
    onOpenGoogleMaps: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(locationState.biome.accentColor.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = biomeIcon(locationState.biome),
                        contentDescription = locationState.biome.labelEs,
                        tint = locationState.biome.accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${locationState.biome.labelEs} · ${locationState.zone.label}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = locationState.placeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onOpenGoogleMaps,
                    modifier = Modifier.testTag("open_google_maps_header_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Map,
                        contentDescription = "Abrir ubicación en Google Maps",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onRequestGps,
                    modifier = Modifier.testTag("refresh_gps_biome_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = "Detectar entorno por GPS",
                        tint = locationState.biome.accentColor
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BiomeStyle.entries.forEach { biome ->
                val selected = locationState.biome == biome
                FilterChip(
                    selected = selected,
                    onClick = { onSelectBiome(biome) },
                    label = { Text(biome.labelEs, style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = biomeIcon(biome),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        selectedContainerColor = biome.accentColor,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White
                    ),
                    modifier = Modifier.testTag("biome_chip_${biome.id.lowercase()}")
                )
            }
        }
    }
}
