package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ChileanZone
import com.example.model.OfflineQueuedCapture
import com.example.model.OfflineZoneStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflinePackSheet(
    zoneStatuses: Map<ChileanZone, OfflineZoneStatus>,
    queuedCaptures: List<OfflineQueuedCapture>,
    totalDiskMb: Float,
    onDownloadZone: (ChileanZone) -> Unit,
    onClearZone: (ChileanZone) -> Unit,
    onAnalyzeQueuedCapture: (OfflineQueuedCapture) -> Unit,
    onDeleteQueuedCapture: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Paquetes Offline por Zona",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Todas las fichas, mapas y cantos base ya funcionan sin señal. Descarga aquí las fotos de referencia para terreno remoto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = String.format(Locale.US, "Espacio offline usado: %.1f MB", totalDiskMb),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            ChileanZone.entries.forEach { zone ->
                val status = zoneStatuses[zone] ?: OfflineZoneStatus(zone = zone)
                val allCached = status.totalSpecies > 0 && status.cachedImagesCount >= status.totalSpecies
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${zone.label} (${zone.subzones.joinToString(", ")})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${status.cachedImagesCount} / ${status.totalSpecies} fotos en caché" +
                                        if (status.lastSyncedDate.isNotBlank()) " · ${status.lastSyncedDate}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (allCached) {
                                Icon(
                                    imageVector = Icons.Filled.CloudDone,
                                    contentDescription = "Zona descargada",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (status.isDownloading) {
                            LinearProgressIndicator(
                                progress = { (status.progressPercent / 100f).coerceIn(0.02f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = "Descargando fotografías... ${status.progressPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onDownloadZone(zone) },
                                enabled = !status.isDownloading,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("download_zone_${zone.name.lowercase()}")
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (status.cachedImagesCount > 0) "Completar zona" else "Descargar zona")
                            }
                            if (status.cachedImagesCount > 0 && !status.isDownloading) {
                                OutlinedButton(
                                    onClick = { onClearZone(zone) },
                                    modifier = Modifier.testTag("clear_zone_${zone.name.lowercase()}")
                                ) {
                                    Text("Liberar")
                                }
                            }
                        }
                    }
                }
            }

            if (queuedCaptures.isNotEmpty()) {
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.HourglassTop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Capturas guardadas sin señal (${queuedCaptures.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                queuedCaptures.forEach { capture ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = capture.locationLabel.ifBlank { "Captura en terreno" },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${capture.capturedDate} · ${capture.cameraDevice}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { onAnalyzeQueuedCapture(capture) },
                                modifier = Modifier.testTag("process_queued_${capture.id}")
                            ) {
                                Text("Identificar")
                            }
                            IconButton(onClick = { onDeleteQueuedCapture(capture.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Descartar captura pendiente")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
        }
    }
}
