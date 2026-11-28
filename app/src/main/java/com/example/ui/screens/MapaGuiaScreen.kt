package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessible
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BirdHotspot
import com.example.model.ChileMacrozone
import com.example.model.ChileanZone
import com.example.model.LocationBiomeState
import com.example.model.RecommendedSpot
import com.example.ui.components.ChileDistributionMapCanvas
import com.example.ui.components.CreateSightingSpotDialog

@Composable
fun MapaGuiaScreen(
    hotspots: List<BirdHotspot>,
    recommendedSpots: List<RecommendedSpot>,
    votedSpotIds: Set<String>,
    currentLocation: LocationBiomeState,
    onCreateSpot: (RecommendedSpot) -> Unit,
    onToggleVoteSpot: (String) -> Unit,
    onOpenGoogleMaps: (Double, Double, String) -> Unit,
    onOpenOfflineSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allMapHotspots = remember(hotspots, recommendedSpots) {
        hotspots + recommendedSpots.map { it.toBirdHotspot() }
    }
    var showCreateSpotDialog by remember { mutableStateOf(false) }
    var selectedMacrozone by remember { mutableStateOf<ChileMacrozone?>(null) }

    val filteredHotspots = remember(allMapHotspots, selectedMacrozone) {
        if (selectedMacrozone == null) allMapHotspots
        else allMapHotspots.filter { ChileMacrozone.fromLatitude(it.latitude) == selectedMacrozone }
    }

    var selectedHotspot by remember(filteredHotspots) {
        mutableStateOf(
            filteredHotspots.firstOrNull { it.id == "torres_del_paine_austral" }
                ?: filteredHotspots.firstOrNull()
        )
    }

    val activeMacrozone = selectedMacrozone ?: selectedHotspot?.let { ChileMacrozone.fromLatitude(it.latitude) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Mapa de Macrozonas de Chile",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Explora las 5 macrozonas (Norte Grande, Norte Chico, Central, Sur y Austral), rutas y puntos recomendados.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = { showCreateSpotDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_safe_spot_btn")
            ) {
                Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Recomendar lugar")
            }
            OutlinedButton(
                onClick = onOpenOfflineSheet,
                modifier = Modifier
                    .weight(1f)
                    .testTag("mapa_offline_packs_btn")
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Zonas offline")
            }
        }

        // Macrozonas selector strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedMacrozone == null,
                onClick = { selectedMacrozone = null },
                label = { Text("Todas las macrozonas") },
                modifier = Modifier.testTag("macrozone_chip_all")
            )
            ChileMacrozone.entries.forEach { mz ->
                FilterChip(
                    selected = selectedMacrozone == mz,
                    onClick = {
                        selectedMacrozone = if (selectedMacrozone == mz) null else mz
                    },
                    label = { Text(mz.label) },
                    modifier = Modifier.testTag("macrozone_chip_${mz.id}")
                )
            }
        }

        // Active Macrozona Summary Banner
        activeMacrozone?.let { mz ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Macrozona ${mz.label} (${(-mz.latStart).toInt()}°S – ${(-mz.latEnd).toInt()}°S)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = mz.regionsSummary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = mz.climateEcosystem,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Aves emblemáticas: ${mz.signatureBirds.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Hotspot Selector Chips within Macrozona
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filteredHotspots.forEach { spot ->
                FilterChip(
                    selected = selectedHotspot?.id == spot.id,
                    onClick = { selectedHotspot = spot },
                    label = {
                        Text(
                            text = "${spot.subzone}: ${spot.name.substringBefore(" y")}",
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("hotspot_chip_${spot.id}")
                )
            }
        }

        // Interactive Chile Macrozonas Map + Selected Hotspot Summary
        selectedHotspot?.let { spot ->
            val spotMacrozone = ChileMacrozone.fromLatitude(spot.latitude)
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ChileDistributionMapCanvas(
                        hotspots = allMapHotspots,
                        selectedHotspotId = spot.id,
                        selectedMacrozone = activeMacrozone,
                        onSelectHotspot = { clicked ->
                            selectedHotspot = clicked
                            if (selectedMacrozone != null) {
                                selectedMacrozone = ChileMacrozone.fromLatitude(clicked.latitude)
                            }
                        },
                        modifier = Modifier
                            .width(148.dp)
                            .height(310.dp)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${spotMacrozone.label} · ${spot.subzone}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = spot.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = spot.regionName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = spot.summary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = { onOpenGoogleMaps(spot.latitude, spot.longitude, spot.name) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_hotspot_maps_btn")
                        ) {
                            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Abrir en Google Maps")
                        }
                    }
                }
            }

            if (spot.zone == ChileanZone.SUR && spot.subzone == "Zona Austral") {
                Image(
                    painter = painterResource(id = R.drawable.img_austral_patagonia),
                    contentDescription = "Paisaje de la Zona Austral y Patagonia chilena",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
            }

            // Key Birds, Fauna & Flora Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionBulletRow(
                        icon = Icons.Filled.Explore,
                        title = "Aves clave del sector",
                        items = spot.keyBirds
                    )
                    SectionBulletRow(
                        icon = Icons.Filled.Pets,
                        title = "Fauna nativa asociada",
                        items = spot.faunaHighlights
                    )
                    SectionBulletRow(
                        icon = Icons.Filled.Eco,
                        title = "Flora característica",
                        items = spot.floraHighlights
                    )
                }
            }

            // Suggested Birding Routes
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AltRoute,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Rutas de avistamiento sugeridas",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    spot.suggestedRoutes.forEach { route ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = route.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${route.distanceKm} · ${route.duration} · Dificultad: ${route.difficulty}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = route.description,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pequeña Guía de Explorador
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Guía de Explorador",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Image(
                    painter = painterResource(id = R.drawable.img_guide_field_journal),
                    contentDescription = "Kit de explorador ornitológico",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                val tips = listOf(
                    "1. Horario dorado: las aves son más activas entre el amanecer y las 10:30 h, cuando vocalizan y buscan alimento.",
                    "2. Escucha primero: usa el micrófono en selva valdiviana o matorral esclerófilo para detectar chucaos y churrines antes de verlos.",
                    "3. Zonas y altura: en Zona Norte busca bofedales altoandinos (>4.000 m); en Zona Austral revisa estepas de coirón y costas.",
                    "4. Avistamiento ético: mantén distancia de nidos, evita usar playback excesivo en época reproductiva y no salgas de senderos."
                )
                tips.forEach { tip ->
                    Text(tip, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Community Safe & Accessible Birding Spots Section
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag("safe_spots_section_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Puntos Seguros y Accesibles",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Nuevos lugares públicos recomendados por observadores",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = { showCreateSpotDialog = true },
                        modifier = Modifier.testTag("create_safe_spot_inline_btn")
                    ) {
                        Text("+ Crear")
                    }
                }

                if (recommendedSpots.isEmpty()) {
                    Text(
                        text = "Sé el primero en recomendar un humedal urbano, pasarela o mirador seguro y accesible en tu zona.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    recommendedSpots.forEach { recSpot ->
                        val isVoted = votedSpotIds.contains(recSpot.id)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = recSpot.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = recSpot.accessibilityLevel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${recSpot.zone} · ${recSpot.subzone}" +
                                        if (recSpot.regionName.isNotBlank()) " · ${recSpot.regionName}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(recSpot.description, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "Seguridad: ${recSpot.safetyNotes}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (recSpot.hasParking) {
                                        Icon(Icons.Filled.LocalParking, contentDescription = "Estacionamiento", modifier = Modifier.size(16.dp))
                                    }
                                    if (recSpot.hasRestrooms) {
                                        Icon(Icons.Filled.Wc, contentDescription = "Baños", modifier = Modifier.size(16.dp))
                                    }
                                    Icon(Icons.Filled.Accessible, contentDescription = recSpot.accessibilityLevel, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.weight(1f))
                                    OutlinedButton(
                                        onClick = { onToggleVoteSpot(recSpot.id) },
                                        modifier = Modifier.testTag("vote_spot_${recSpot.id}")
                                    ) {
                                        Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isVoted) "Verificado (${recSpot.votesCount})" else "Seguro (${recSpot.votesCount})")
                                    }
                                    FilledTonalButton(
                                        onClick = { onOpenGoogleMaps(recSpot.latitude, recSpot.longitude, recSpot.name) }
                                    ) {
                                        Text("Mapa")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showCreateSpotDialog) {
        CreateSightingSpotDialog(
            currentLocation = currentLocation,
            onDismiss = { showCreateSpotDialog = false },
            onSubmit = { spot ->
                onCreateSpot(spot)
                showCreateSpotDialog = false
            }
        )
    }
}

@Composable
private fun SectionBulletRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    items: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Text(
            text = items.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
