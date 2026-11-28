package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.media.SongPlaybackState
import com.example.model.AlbumPhoto
import com.example.model.BirdRarity
import com.example.model.BirdSpecies
import com.example.model.ChileanZone
import com.example.ui.CatalogFilterState
import com.example.ui.components.ChileDistributionMapCanvas
import com.example.ui.components.RarityBadge
import com.example.ui.components.SongPlayerCard
import com.example.ui.components.SpeciesRemoteImage

@Composable
fun CatalogoScreen(
    speciesList: List<BirdSpecies>,
    totalCount: Int,
    filterState: CatalogFilterState,
    albumPhotos: List<AlbumPhoto>,
    maxPerSpecies: Int,
    queuedOfflineCount: Int,
    playbackState: SongPlaybackState,
    onSearchChange: (String) -> Unit,
    onZoneSelected: (ChileanZone?) -> Unit,
    onSubzoneSelected: (String?) -> Unit,
    onRaritySelected: (BirdRarity?) -> Unit,
    onToggleSong: (BirdSpecies) -> Unit,
    onOpenOfflineSheet: () -> Unit,
    resolvePhotoUrl: suspend (String) -> String?,
    modifier: Modifier = Modifier
) {
    var selectedSpecies by remember { mutableStateOf<BirdSpecies?>(null) }

    val countsBySpecies = remember(albumPhotos) {
        albumPhotos.groupingBy { it.speciesId }.eachCount()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aves de Chile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onOpenOfflineSheet,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.WifiOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (queuedOfflineCount > 0) "Offline ($queuedOfflineCount)" else "Offline",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("catalog_offline_btn")
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
                    ) {
                        Text(
                            text = "${speciesList.size} / $totalCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = filterState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Buscar por nombre común, latín o familia...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (filterState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("catalog_search_input")
            )
        }

        Spacer(Modifier.height(8.dp))

        // Zone Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = filterState.selectedZone == null,
                onClick = { onZoneSelected(null) },
                label = { Text("Todo Chile") },
                modifier = Modifier.testTag("zone_filter_all")
            )
            ChileanZone.entries.forEach { zone ->
                FilterChip(
                    selected = filterState.selectedZone == zone,
                    onClick = { onZoneSelected(if (filterState.selectedZone == zone) null else zone) },
                    label = { Text(zone.label) },
                    modifier = Modifier.testTag("zone_filter_${zone.name.lowercase()}")
                )
            }
        }

        // Subzone Filter Chips when a Zone is selected
        val activeZone = filterState.selectedZone
        if (activeZone != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                activeZone.subzones.forEach { subzone ->
                    FilterChip(
                        selected = filterState.selectedSubzone == subzone,
                        onClick = {
                            onSubzoneSelected(if (filterState.selectedSubzone == subzone) null else subzone)
                        },
                        label = { Text(subzone) },
                        modifier = Modifier.testTag("subzone_filter_${subzone.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }

        // Rarity Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BirdRarity.entries.forEach { rarity ->
                FilterChip(
                    selected = filterState.selectedRarity == rarity,
                    onClick = {
                        onRaritySelected(if (filterState.selectedRarity == rarity) null else rarity)
                    },
                    label = { Text("${rarity.labelEs} ${"★".repeat(rarity.stars)}") }
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(speciesList, key = { it.id }) { bird ->
                val capturedCount = countsBySpecies[bird.id] ?: 0
                BirdSpeciesCard(
                    species = bird,
                    capturedCount = capturedCount,
                    maxPerSpecies = maxPerSpecies,
                    resolvePhotoUrl = resolvePhotoUrl,
                    onClick = { selectedSpecies = bird }
                )
            }
        }
    }

    selectedSpecies?.let { bird ->
        EspecieDetailSheet(
            species = bird,
            capturedCount = countsBySpecies[bird.id] ?: 0,
            maxPerSpecies = maxPerSpecies,
            playbackState = playbackState,
            onToggleSong = { onToggleSong(bird) },
            resolvePhotoUrl = resolvePhotoUrl,
            onDismiss = { selectedSpecies = null }
        )
    }
}

@Composable
private fun BirdSpeciesCard(
    species: BirdSpecies,
    capturedCount: Int,
    maxPerSpecies: Int,
    resolvePhotoUrl: suspend (String) -> String?,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("bird_card_${species.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpeciesRemoteImage(
                scientificName = species.scientificName,
                commonName = species.commonName,
                resolveUrl = resolvePhotoUrl,
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(16.dp))
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = species.commonName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (capturedCount > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "$capturedCount/$maxPerSpecies",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "${species.scientificName} · ${species.family}",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RarityBadge(rarity = species.rarity)
                    if (species.endemic) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "Endémica",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "${species.zones.joinToString(" · ")} (${species.subzones.take(2).joinToString(", ")})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EspecieDetailSheet(
    species: BirdSpecies,
    capturedCount: Int,
    maxPerSpecies: Int,
    playbackState: SongPlaybackState,
    onToggleSong: () -> Unit,
    resolvePhotoUrl: suspend (String) -> String?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            SpeciesRemoteImage(
                scientificName = species.scientificName,
                commonName = species.commonName,
                resolveUrl = resolvePhotoUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(22.dp))
            )

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = species.commonName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${species.scientificName} · Orden ${species.order}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                RarityBadge(rarity = species.rarity)
            }

            Spacer(Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                InfoPill(label = "Tamaño", value = species.sizeCm, modifier = Modifier.weight(1f))
                InfoPill(label = "Estado", value = species.conservationStatus, modifier = Modifier.weight(1f))
                InfoPill(label = "Álbum", value = "$capturedCount/$maxPerSpecies fotos", modifier = Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Recompensa al fotografiar: ${species.rarity.rewardTitle} (foto profesional de perfil)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            SongPlayerCard(
                species = species,
                playbackState = playbackState,
                onTogglePlay = onToggleSong
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Descripción de campo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = species.fieldDescription,
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Distribución en Chile",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ChileDistributionMapCanvas(
                    latMin = species.latMin,
                    latMax = species.latMax,
                    modifier = Modifier
                        .width(120.dp)
                        .height(210.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Zonas: ${species.zones.joinToString(", ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Subzonas: ${species.subzones.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Regiones (${species.regions.size}): ${species.regions.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (species.endemic) "Especie endémica exclusiva de Chile." else "Especie nativa/migratoria presente en Chile.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun InfoPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
