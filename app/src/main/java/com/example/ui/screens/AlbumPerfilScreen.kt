package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AlbumPhoto
import com.example.model.BirdRarity
import com.example.model.UnlockedAvatar
import com.example.model.UserProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.components.FramedAlbumPhotoCard
import com.example.ui.components.FramedPhotoDetailDialog
import com.example.ui.components.RarityBadge
import com.example.ui.components.rarityColor
import com.example.ui.theme.OchreAndes

@Composable
fun AlbumPerfilScreen(
    userProfile: UserProfile?,
    albumPhotos: List<AlbumPhoto>,
    unlockedAvatars: List<UnlockedAvatar>,
    isGuestMode: Boolean,
    maxPerSpecies: Int,
    onEquipAvatar: (UnlockedAvatar) -> Unit,
    onSharePhoto: (AlbumPhoto) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onOpenProSheet: (String?) -> Unit,
    onGoToIdentify: () -> Unit,
    onSwitchToGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val groupedPhotos = remember(albumPhotos) {
        albumPhotos.groupBy { it.speciesId }
    }
    val sortedAvatars = remember(unlockedAvatars) {
        unlockedAvatars.sortedByDescending { BirdRarity.fromId(it.rarity).stars }
    }
    val isPro = userProfile?.planTier == "pro_trial"
    var inspectedPhoto by remember { mutableStateOf<AlbumPhoto?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
    ) {
        // Profile Header Card
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            val avatarUrl = userProfile?.activeAvatarUrl.orEmpty()
                            if (avatarUrl.startsWith("https://")) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = "Avatar equipado",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = "Avatar de usuario",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile?.displayName?.ifBlank { "Explorador Chileno" }
                                    ?: "Explorador Chileno",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val activeSpecies = userProfile?.activeAvatarSpecies.orEmpty()
                            Text(
                                text = if (activeSpecies.isNotBlank()) "Avatar: $activeSpecies"
                                else "Captura un ave para desbloquear tu avatar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                color = if (isPro) OchreAndes.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (isPro) "Explorador Pro · 50 fotos/especie"
                                    else "Plan Gratuito · 5 fotos/especie",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPro) OchreAndes else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = if (isGuestMode) "Salir del modo invitado" else "Cerrar sesión"
                            )
                        }
                    }

                    if (isGuestMode) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Modo Invitado (guardado en este dispositivo)",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onSwitchToGoogleSignIn,
                                    modifier = Modifier.testTag("guest_upgrade_google_btn")
                                ) {
                                    Text("Ir a Google")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatBox("Especies", "${groupedPhotos.size}", Modifier.weight(1f))
                        StatBox("Fotos", "${albumPhotos.size}", Modifier.weight(1f))
                        StatBox("Avatares", "${sortedAvatars.size}", Modifier.weight(1f))
                    }

                    if (!isPro) {
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { onOpenProSheet(null) },
                            colors = ButtonDefaults.buttonColors(containerColor = OchreAndes),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_pro_upgrade_btn")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ampliar almacenamiento (+50 fotos/especie)")
                        }
                    }
                }
            }
        }

        // Unlocked Bird Avatars Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Avatares por Dificultad de Avistamiento",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (sortedAvatars.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "Aún no tienes avatares. Identifica un ave silvestre para ganar su fotografía profesional.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            OutlinedButton(onClick = onGoToIdentify) {
                                Text("Capturar")
                            }
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(sortedAvatars, key = { it.speciesId }) { avatar ->
                            val rarity = BirdRarity.fromId(avatar.rarity)
                            val equipped = userProfile?.activeAvatarUrl == avatar.avatarUrl &&
                                avatar.avatarUrl.isNotBlank()
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .width(134.dp)
                                    .clickable { onEquipAvatar(avatar) }
                                    .testTag("avatar_card_${avatar.speciesId}")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Box {
                                        AsyncImage(
                                            model = avatar.avatarUrl,
                                            contentDescription = "Avatar ${avatar.commonName}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(74.dp)
                                                .clip(CircleShape)
                                                .border(2.5.dp, rarityColor(rarity), CircleShape)
                                        )
                                        if (equipped) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = "Equipado",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .align(Alignment.BottomEnd)
                                                    .background(Color.White, CircleShape)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = avatar.commonName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = rarity.rewardTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = rarityColor(rarity),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Species Album Section
        item {
            Text(
                text = "Mi Álbum por Especies",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (groupedPhotos.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Text(
                            text = "Tu álbum está vacío",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Fotografía un chincol, loica o chucao con el Identificador IA para inaugurar tu colección.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onGoToIdentify,
                            modifier = Modifier.testTag("empty_album_identify_btn")
                        ) {
                            Text("Ir al Identificador")
                        }
                    }
                }
            }
        } else {
            groupedPhotos.forEach { (speciesId, photos) ->
                item(key = "group_$speciesId") {
                    val sample = photos.first()
                    val rarity = BirdRarity.fromId(sample.rarity)
                    val atCap = photos.size >= maxPerSpecies
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                                        text = sample.commonName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${sample.scientificName} · ${sample.zone}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                RarityBadge(rarity = rarity)
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${photos.size} / $maxPerSpecies fotos guardadas",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (atCap) OchreAndes else MaterialTheme.colorScheme.primary
                                )
                                if (atCap) {
                                    Text(
                                        text = "Ampliar cupo",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OchreAndes,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { onOpenProSheet(sample.commonName) }
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { (photos.size.toFloat() / maxPerSpecies.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(photos, key = { it.id }) { photo ->
                                    FramedAlbumPhotoCard(
                                        photo = photo,
                                        onClick = { inspectedPhoto = photo },
                                        onShare = { onSharePhoto(photo) },
                                        onDelete = { onDeletePhoto(photo.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(18.dp)) }
    }

    inspectedPhoto?.let { photo ->
        FramedPhotoDetailDialog(
            photo = photo,
            onShare = { onSharePhoto(photo) },
            onDismiss = { inspectedPhoto = null }
        )
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
