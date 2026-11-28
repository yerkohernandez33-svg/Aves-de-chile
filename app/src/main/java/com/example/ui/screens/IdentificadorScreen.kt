package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.media.MicAudioTelemetry
import com.example.media.SongPlaybackState
import com.example.model.BirdSpecies
import com.example.ui.AudioIdentificationUiState
import com.example.ui.IdentificationUiState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import com.example.ui.components.FramedBirdBitmapPreview
import com.example.ui.components.LiveSongIdentifierPanel
import com.example.ui.components.RarityBadge
import com.example.ui.theme.OchreAndes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IdentificadorScreen(
    idState: IdentificationUiState,
    audioIdState: AudioIdentificationUiState,
    micTelemetry: MicAudioTelemetry,
    playbackState: SongPlaybackState,
    defaultLocationLabel: String,
    maxPerSpecies: Int,
    countForSpecies: (String) -> Int,
    onStartMic: () -> Unit,
    onStopMic: () -> Unit,
    onStartLiveSongRecording: () -> Unit,
    onStopAndAnalyzeLiveSong: () -> Unit,
    onResetAudioId: () -> Unit,
    onToggleSong: (BirdSpecies) -> Unit,
    resolvePhotoUrl: suspend (String) -> String?,
    onAnalyzeBitmap: (Bitmap) -> Unit,
    onSaveOfflineQueue: (Bitmap) -> Unit,
    onShareSuccessCard: (
        state: IdentificationUiState.Success,
        capturedDate: String,
        locationLabel: String,
        cameraDevice: String,
        gearNotes: String
    ) -> Unit,
    onSaveToAlbum: (
        state: IdentificationUiState.Success,
        notes: String,
        capturedDate: String,
        locationLabel: String,
        cameraDevice: String,
        gearNotes: String
    ) -> Unit,
    onReset: () -> Unit,
    onOpenProSheet: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var liveSongMode by remember { mutableStateOf(false) }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPerm = granted
        if (granted) onStartMic()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = decodeUriBitmap(context, uri)
            if (bmp != null) {
                onAnalyzeBitmap(bmp)
            }
        }
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    DisposableEffect(Unit) {
        onDispose { onStopMic() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Identificador IA & Audio",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Identifica especies por fotografía de terreno o grabando su canto en vivo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = !liveSongMode,
                onClick = { liveSongMode = false },
                leadingIcon = { Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Foto + IA") },
                modifier = Modifier.testTag("mode_photo_id_chip")
            )
            FilterChip(
                selected = liveSongMode,
                onClick = {
                    onStopMic()
                    liveSongMode = true
                },
                leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Canto en Vivo + IA") },
                modifier = Modifier.testTag("mode_song_id_chip")
            )
        }

        if (liveSongMode) {
            LiveSongIdentifierPanel(
                audioIdState = audioIdState,
                micTelemetry = micTelemetry,
                playbackState = playbackState,
                locationLabel = defaultLocationLabel,
                onStartRecording = onStartLiveSongRecording,
                onStopAndAnalyze = onStopAndAnalyzeLiveSong,
                onResetAudioId = onResetAudioId,
                onToggleSong = onToggleSong,
                resolvePhotoUrl = resolvePhotoUrl
            )
            Spacer(Modifier.height(16.dp))
            return@Column
        }

        // Microphone Acoustic Telemetry Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (micTelemetry.isListening) {
                                    "Micrófono activo · ${micTelemetry.decibels} dB" +
                                        if (micTelemetry.peakHz > 0) " · ~${micTelemetry.peakHz} Hz" else ""
                                } else {
                                    "Captura bioacústica de canto"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Mejora el contexto para aves ocultas en follaje",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            if (micTelemetry.isListening) {
                                onStopMic()
                            } else if (hasMicPerm) {
                                onStartMic()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.testTag("toggle_mic_btn")
                    ) {
                        Icon(
                            imageVector = if (micTelemetry.isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (micTelemetry.isListening) "Pausar" else "Escuchar")
                    }
                }

                if (micTelemetry.isListening) {
                    Spacer(Modifier.height(10.dp))
                    val waveColor = MaterialTheme.colorScheme.secondary
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        val bars = micTelemetry.bars
                        val slot = size.width / bars.size
                        bars.forEachIndexed { i, level ->
                            val bh = (size.height * 0.85f * level).coerceAtLeast(4f)
                            drawRoundRect(
                                color = waveColor,
                                topLeft = Offset(i * slot + 3f, (size.height - bh) / 2f),
                                size = Size((slot - 6f).coerceAtLeast(3f), bh),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                    }
                }
            }
        }

        when (idState) {
            is IdentificationUiState.Idle -> {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF132018)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasCameraPerm) {
                                AndroidView(
                                    factory = { ctx ->
                                        val previewView = PreviewView(ctx)
                                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                        providerFuture.addListener({
                                            runCatching {
                                                val provider = providerFuture.get()
                                                val preview = Preview.Builder().build().also {
                                                    it.surfaceProvider = previewView.surfaceProvider
                                                }
                                                provider.unbindAll()
                                                provider.bindToLifecycle(
                                                    lifecycleOwner,
                                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                                    preview,
                                                    imageCapture
                                                )
                                            }.onFailure { e ->
                                                Log.w("Identificador", "Camera bind skipped: ${e.message}")
                                            }
                                        }, ContextCompat.getMainExecutor(ctx))
                                        previewView
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(20.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Activa la cámara para fotografiar aves en vivo o elige desde tu galería.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                                        modifier = Modifier.testTag("grant_camera_perm_btn")
                                    ) {
                                        Text("Habilitar Cámara")
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    if (!hasCameraPerm) {
                                        cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                    } else {
                                        imageCapture.takePicture(
                                            ContextCompat.getMainExecutor(context),
                                            object : ImageCapture.OnImageCapturedCallback() {
                                                override fun onCaptureSuccess(image: ImageProxy) {
                                                    val bmp = image.toBitmap()
                                                    image.close()
                                                    onAnalyzeBitmap(bmp)
                                                }

                                                override fun onError(exception: ImageCaptureException) {
                                                    Log.e("Identificador", "Capture failed", exception)
                                                }
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("capture_bird_photo_btn")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Fotografiar", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("pick_bird_gallery_btn")
                            ) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Galería")
                            }
                        }
                    }
                }
            }

            is IdentificationUiState.Analyzing -> {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Image(
                            bitmap = idState.bitmap.asImageBitmap(),
                            contentDescription = "Fotografía en análisis",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.height(16.dp))
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Analizando plumaje, silueta y morfología con IA...",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            is IdentificationUiState.Success -> {
                val res = idState.result
                val speciesId = idState.matchedSpecies?.id ?: res.matchedSpeciesId
                val currentCount = countForSpecies(speciesId)
                val limitReached = currentCount >= maxPerSpecies
                val todayText = remember {
                    SimpleDateFormat("dd MMM yyyy", Locale("es", "CL")).format(Date())
                }
                val defaultCam = remember {
                    val mfg = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
                    val mdl = Build.MODEL.orEmpty()
                    "$mfg $mdl".trim().ifBlank { "Cámara Android" }
                }
                var notes by remember(speciesId) { mutableStateOf("") }
                var capturedDate by remember(speciesId) { mutableStateOf(todayText) }
                var locationText by remember(speciesId) { mutableStateOf(defaultLocationLabel) }
                var cameraText by remember(speciesId) { mutableStateOf(defaultCam) }
                var gearText by remember(speciesId) { mutableStateOf("Lente móvil · Mano alzada") }

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FramedBirdBitmapPreview(
                            bitmap = idState.bitmap,
                            commonName = res.commonNameEs,
                            scientificName = res.scientificName,
                            capturedDate = capturedDate,
                            locationLabel = locationText,
                            cameraDevice = cameraText,
                            gearNotes = gearText
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = res.commonNameEs,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (res.scientificName.isNotBlank()) {
                                    Text(
                                        text = res.scientificName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "${res.confidence}% IA",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RarityBadge(rarity = res.rarity)
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "${res.zone} · ${res.subzone}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        if (res.plumageNotes.isNotBlank()) {
                            Text(res.plumageNotes, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (res.behaviorNotes.isNotBlank()) {
                            Text(
                                text = res.behaviorNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            color = if (limitReached) OchreAndes.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Álbum de ${res.commonNameEs}: $currentCount / $maxPerSpecies fotos",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (currentCount == 0) {
                                        "Al guardar desbloquearás el avatar de perfil ${res.rarity.rewardTitle} de esta especie."
                                    } else if (limitReached) {
                                        "Alcanzaste el tope del plan actual. Mejora a Explorador Pro para ampliar almacenamiento."
                                    } else {
                                        "Puedes añadir otra toma diferente a tu colección."
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Text(
                            text = "Datos del marco fotográfico",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = capturedDate,
                                onValueChange = { capturedDate = it },
                                label = { Text("Fecha") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f).testTag("photo_date_input")
                            )
                            OutlinedTextField(
                                value = locationText,
                                onValueChange = { locationText = it },
                                label = { Text("Lugar") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f).testTag("photo_location_input")
                            )
                        }
                        OutlinedTextField(
                            value = cameraText,
                            onValueChange = { cameraText = it },
                            label = { Text("Cámara utilizada") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("photo_camera_input")
                        )
                        OutlinedTextField(
                            value = gearText,
                            onValueChange = { gearText = it },
                            label = { Text("Equipo usado (lente, binoculares, trípode)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("photo_gear_input")
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "Telefoto 200mm",
                                "Lente 400mm · Trípode",
                                "Binoculares 8x42",
                                "Cámara réflex APS-C"
                            ).forEach { preset ->
                                FilterChip(
                                    selected = gearText == preset,
                                    onClick = { gearText = preset },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notas de campo opcionales") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        FilledTonalButton(
                            onClick = {
                                onShareSuccessCard(
                                    idState,
                                    capturedDate,
                                    locationText,
                                    cameraText,
                                    gearText
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("share_identified_card_btn")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Exportar tarjeta compartible con marco")
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onReset,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("retry_id_btn")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Nueva toma")
                            }

                            if (limitReached) {
                                Button(
                                    onClick = { onOpenProSheet(res.commonNameEs) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("upgrade_pro_from_id_btn")
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ampliar Pro")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        onSaveToAlbum(
                                            idState,
                                            notes,
                                            capturedDate,
                                            locationText,
                                            cameraText,
                                            gearText
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("save_to_album_btn")
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Guardar")
                                }
                            }
                        }
                    }
                }
            }

            is IdentificationUiState.Error -> {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No se pudo completar la identificación",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = idState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = onReset,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reset_id_error_btn")
                            ) {
                                Text("Reintentar")
                            }
                            idState.bitmap?.let { failedBmp ->
                                FilledTonalButton(
                                    onClick = { onSaveOfflineQueue(failedBmp) },
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("queue_offline_capture_btn")
                                ) {
                                    Icon(Icons.Filled.WifiOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Guardar sin señal")
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

private fun decodeUriBitmap(context: android.content.Context, uri: Uri): Bitmap? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    }.getOrNull()
}
