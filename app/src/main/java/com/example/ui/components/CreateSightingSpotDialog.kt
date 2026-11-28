package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessible
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ChileanZone
import com.example.model.LocationBiomeState
import com.example.model.RecommendedSpot
import java.util.Locale

@Composable
fun CreateSightingSpotDialog(
    currentLocation: LocationBiomeState,
    onDismiss: () -> Unit,
    onSubmit: (RecommendedSpot) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var zone by remember { mutableStateOf(currentLocation.zone) }
    var subzone by remember { mutableStateOf(currentLocation.zone.subzones.first()) }
    var regionName by remember { mutableStateOf("") }
    var latitude by remember { mutableDoubleStateOf(currentLocation.latitude) }
    var longitude by remember { mutableDoubleStateOf(currentLocation.longitude) }
    var targetBirds by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var accessibilityLevel by remember { mutableStateOf("Sendero plano / Familiar") }
    var safetyNotes by remember { mutableStateOf("") }
    var hasParking by remember { mutableStateOf(true) }
    var hasRestrooms by remember { mutableStateOf(false) }
    var isPublicConfirmed by remember { mutableStateOf(false) }
    var isSafetyConfirmed by remember { mutableStateOf(false) }

    val accessibilityOptions = listOf(
        "Acceso universal",
        "Sendero plano / Familiar",
        "Baja dificultad / Mirador",
        "Auto hasta el punto"
    )

    val canSubmit = name.trim().length >= 3 &&
        description.trim().length >= 10 &&
        safetyNotes.trim().length >= 5 &&
        isPublicConfirmed &&
        isSafetyConfirmed

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recomendar Lugar Seguro") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Solo se publican puntos de acceso público, señalizados y seguros para observadores.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del punto o humedal (mín. 3)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spot_name_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    ChileanZone.entries.forEach { z ->
                        FilterChip(
                            selected = zone == z,
                            onClick = {
                                zone = z
                                subzone = z.subzones.first()
                            },
                            label = { Text(z.label) }
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    zone.subzones.forEach { sz ->
                        FilterChip(
                            selected = subzone == sz,
                            onClick = { subzone = sz },
                            label = { Text(sz) }
                        )
                    }
                }

                OutlinedTextField(
                    value = regionName,
                    onValueChange = { regionName = it },
                    label = { Text("Comuna / Región (ej. Valdivia, Los Ríos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        latitude = currentLocation.latitude
                        longitude = currentLocation.longitude
                        zone = currentLocation.zone
                        subzone = currentLocation.zone.subzones.first()
                        if (regionName.isBlank()) {
                            regionName = currentLocation.placeLabel
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = String.format(
                            Locale.US,
                            "Usar ubicación actual (%.3f, %.3f)",
                            latitude,
                            longitude
                        )
                    )
                }

                Text(
                    text = "Nivel de accesibilidad",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    accessibilityOptions.forEach { opt ->
                        FilterChip(
                            selected = accessibilityLevel == opt,
                            onClick = { accessibilityLevel = opt },
                            leadingIcon = {
                                Icon(Icons.Filled.Accessible, contentDescription = null)
                            },
                            label = { Text(opt) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = hasParking,
                        onClick = { hasParking = !hasParking },
                        leadingIcon = { Icon(Icons.Filled.LocalParking, contentDescription = null) },
                        label = { Text("Estacionamiento") }
                    )
                    FilterChip(
                        selected = hasRestrooms,
                        onClick = { hasRestrooms = !hasRestrooms },
                        leadingIcon = { Icon(Icons.Filled.Wc, contentDescription = null) },
                        label = { Text("Baños / Guardaparques") }
                    )
                }

                OutlinedTextField(
                    value = targetBirds,
                    onValueChange = { targetBirds = it },
                    label = { Text("Aves frecuentes (separadas por coma)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción del lugar y mirador (mín. 10)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spot_desc_input")
                )

                OutlinedTextField(
                    value = safetyNotes,
                    onValueChange = { safetyNotes = it },
                    label = { Text("Indicaciones de seguridad y acceso (mín. 5)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("spot_safety_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isPublicConfirmed,
                        onCheckedChange = { isPublicConfirmed = it },
                        modifier = Modifier.testTag("spot_public_check")
                    )
                    Text(
                        text = "Confirmo acceso público permitido (sin propiedad privada ni área prohibida).",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isSafetyConfirmed,
                        onCheckedChange = { isSafetyConfirmed = it },
                        modifier = Modifier.testTag("spot_safety_check")
                    )
                    Text(
                        text = "Confirmo entorno seguro (sendero estable, sin tránsito riesgoso ni acantilados).",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        RecommendedSpot(
                            name = name.trim(),
                            zone = zone.label,
                            subzone = subzone,
                            regionName = regionName.trim(),
                            latitude = latitude,
                            longitude = longitude,
                            description = description.trim(),
                            targetBirds = targetBirds.trim(),
                            accessibilityLevel = accessibilityLevel,
                            safetyNotes = safetyNotes.trim(),
                            safetyConfirmed = true,
                            isPublicAccess = true,
                            hasParking = hasParking,
                            hasRestrooms = hasRestrooms
                        )
                    )
                },
                enabled = canSubmit,
                modifier = Modifier.testTag("submit_safe_spot_btn")
            ) {
                Text("Publicar punto")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
