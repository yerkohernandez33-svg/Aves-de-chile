package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.media.MicAudioTelemetry
import com.example.media.SongPlaybackState
import com.example.model.BirdSpecies
import com.example.ui.AudioIdentificationUiState

@Composable
fun LiveSongIdentifierPanel(
    audioIdState: AudioIdentificationUiState,
    micTelemetry: MicAudioTelemetry,
    playbackState: SongPlaybackState,
    locationLabel: String,
    onStartRecording: () -> Unit,
    onStopAndAnalyze: () -> Unit,
    onResetAudioId: () -> Unit,
    onToggleSong: (BirdSpecies) -> Unit,
    resolvePhotoUrl: suspend (String) -> String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasMicPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPerm = granted
        if (granted) onStartRecording()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Identificador de Cantos en Vivo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Graba hasta 8 s del canto silvestre en $locationLabel y la IA sugerirá hasta 3 especies chilenas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                when (audioIdState) {
                    is AudioIdentificationUiState.Idle -> {
                        Button(
                            onClick = {
                                if (hasMicPerm) onStartRecording()
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_live_song_id_btn")
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Grabar canto (hasta 8 s)", fontWeight = FontWeight.Bold)
                        }
                    }

                    is AudioIdentificationUiState.Recording -> {
                        val elapsed = micTelemetry.clipElapsedSec
                        val maxSec = micTelemetry.clipMaxSec.coerceAtLeast(1)
                        LinearProgressIndicator(
                            progress = { (elapsed.toFloat() / maxSec.toFloat()).coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        val waveColor = MaterialTheme.colorScheme.secondary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            val bars = micTelemetry.bars
                            val slot = size.width / bars.size
                            bars.forEachIndexed { i, level ->
                                val bh = (size.height * 0.86f * level).coerceAtLeast(5f)
                                drawRoundRect(
                                    color = waveColor,
                                    topLeft = Offset(i * slot + 3f, (size.height - bh) / 2f),
                                    size = Size((slot - 6f).coerceAtLeast(4f), bh),
                                    cornerRadius = CornerRadius(5f, 5f)
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Escuchando ${elapsed}s / ${maxSec}s · ${micTelemetry.decibels} dB" +
                                    if (micTelemetry.peakHz > 0) " · ~${micTelemetry.peakHz} Hz" else "",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = onStopAndAnalyze,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("stop_analyze_song_btn")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Detener y analizar canto", fontWeight = FontWeight.Bold)
                        }
                    }

                    is AudioIdentificationUiState.AnalyzingAudio -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Text(
                                text = "Analizando espectro, trinos y cadencia vocal con IA...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is AudioIdentificationUiState.Success -> {
                        val res = audioIdState.result
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (res.isBirdSoundDetected) {
                                        "Vocalización detectada" + if (res.peakHz > 0) " (~${res.peakHz} Hz)" else ""
                                    } else {
                                        "No se distinguió un canto claro"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (res.acousticSummary.isNotBlank()) {
                                    Text(res.acousticSummary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        res.candidates.forEachIndexed { idx, candidate ->
                            val species = candidate.matchedSpecies
                            val isPlayingThis = species != null && playbackState.playingSpeciesId == species.id
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SpeciesRemoteImage(
                                        scientificName = species?.scientificName ?: candidate.scientificName,
                                        commonName = candidate.commonNameEs,
                                        resolveUrl = resolvePhotoUrl,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "#${idx + 1} ${species?.commonName ?: candidate.commonNameEs}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(50)
                                            ) {
                                                Text(
                                                    text = "${candidate.confidence}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = candidate.scientificName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontStyle = FontStyle.Italic,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (candidate.acousticMatchNotes.isNotBlank()) {
                                            Text(
                                                text = candidate.acousticMatchNotes,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (species != null) {
                                            Spacer(Modifier.height(2.dp))
                                            FilledTonalButton(
                                                onClick = { onToggleSong(species) },
                                                modifier = Modifier.testTag("candidate_play_song_${species.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlayingThis) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (isPlayingThis) "Detener referencia" else "Escuchar referencia")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onResetAudioId,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("retry_audio_id_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Grabar otro canto")
                        }
                    }

                    is AudioIdentificationUiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = audioIdState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Button(onClick = onResetAudioId) {
                                    Text("Reintentar grabación")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
