package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class BiomeStyle(
    val id: String,
    val labelEs: String,
    val subtitleEs: String,
    val topColor: Color,
    val midColor: Color,
    val bottomColor: Color,
    val accentColor: Color
) {
    URBANO(
        id = "URBANO",
        labelEs = "Urbano",
        subtitleEs = "Parques y plazas de ciudad",
        topColor = UrbanSkyTop,
        midColor = UrbanSkyMid,
        bottomColor = UrbanSkyBot,
        accentColor = UrbanAccent
    ),
    RURAL(
        id = "RURAL",
        labelEs = "Rural",
        subtitleEs = "Valles, espinales y campiña",
        topColor = RuralSkyTop,
        midColor = RuralSkyMid,
        bottomColor = RuralSkyBot,
        accentColor = RuralAccent
    ),
    MONTANA(
        id = "MONTANA",
        labelEs = "Montañoso",
        subtitleEs = "Cordillera y altiplano andino",
        topColor = MountainSkyTop,
        midColor = MountainSkyMid,
        bottomColor = MountainSkyBot,
        accentColor = MountainAccent
    ),
    PLAYA(
        id = "PLAYA",
        labelEs = "Playa y Litoral",
        subtitleEs = "Costa Pacífica y humedales",
        topColor = BeachSkyTop,
        midColor = BeachSkyMid,
        bottomColor = BeachSkyBot,
        accentColor = BeachAccent
    ),
    BOSQUE(
        id = "BOSQUE",
        labelEs = "Bosque",
        subtitleEs = "Selva valdiviana y bosque nativo",
        topColor = ForestSkyTop,
        midColor = ForestSkyMid,
        bottomColor = ForestSkyBot,
        accentColor = ForestAccent
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AvesDeChileTheme(
    biome: BiomeStyle = BiomeStyle.BOSQUE,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = biome.accentColor,
            onPrimary = Color.White,
            primaryContainer = biome.midColor,
            onPrimaryContainer = Color.White,
            secondary = biome.bottomColor,
            onSecondary = Color.White,
            tertiary = OchreAndes,
            onTertiary = Color.White,
            background = DarkCanopyBg,
            onBackground = LightMintInk,
            surface = DarkCanopySurface,
            onSurface = LightMintInk,
            surfaceVariant = DarkCanopySurfaceHigh,
            onSurfaceVariant = MutedSageInk,
            outline = Color(0xFF394B40)
        )
    } else {
        lightColorScheme(
            primary = biome.midColor,
            onPrimary = Color.White,
            primaryContainer = biome.bottomColor.copy(alpha = 0.16f),
            onPrimaryContainer = biome.topColor,
            secondary = biome.accentColor,
            onSecondary = Color.White,
            secondaryContainer = biome.accentColor.copy(alpha = 0.15f),
            onSecondaryContainer = biome.accentColor,
            tertiary = OchreAndes,
            onTertiary = Color.White,
            background = WarmParchment,
            onBackground = DeepSlateInk,
            surface = Color.White,
            onSurface = DeepSlateInk,
            surfaceVariant = SoftLinen,
            onSurfaceVariant = MutedMossText,
            outline = Color(0xFFD6D0C4)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
