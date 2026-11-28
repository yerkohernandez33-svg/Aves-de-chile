package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.os.Build
import com.example.model.ChileanZone
import com.example.model.LocationBiomeState
import com.example.ui.theme.BiomeStyle
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

class LocationBiomeManager(private val context: Context) {

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentBiome(): LocationBiomeState? {
        val location = suspendCancellableCoroutine<Location?> { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(loc)
                    } else {
                        fusedClient.lastLocation
                            .addOnSuccessListener { last -> cont.resume(last) }
                            .addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener {
                    cont.resume(null)
                }
        } ?: return null

        val lat = location.latitude
        val lng = location.longitude
        val locality = resolveLocalityName(lat, lng)
        val zone = inferZoneFromLatitude(lat)
        val biome = inferBiome(lat, lng, locality)

        return LocationBiomeState(
            biome = biome,
            zone = zone,
            placeLabel = locality ?: formatLatLabel(zone),
            latitude = lat,
            longitude = lng,
            isGpsActive = true,
            isManualOverride = false
        )
    }

    private suspend fun resolveLocalityName(lat: Double, lng: Double): String? =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            runCatching {
                val geocoder = Geocoder(context, Locale("es", "CL"))
                @Suppress("DEPRECATION")
                val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lng, 1) { list ->
                            cont.resume(list)
                        }
                    }
                } else {
                    geocoder.getFromLocation(lat, lng, 1)
                }
                val addr = addresses?.firstOrNull() ?: return@runCatching null
                val parts = listOfNotNull(
                    addr.locality ?: addr.subAdminArea,
                    addr.adminArea
                ).distinct()
                parts.joinToString(", ").ifBlank { addr.countryName }
            }.getOrNull()
        }

    fun inferZoneFromLatitude(lat: Double): ChileanZone = when {
        lat > -29.2 -> ChileanZone.NORTE
        lat > -37.5 -> ChileanZone.CENTRO
        else -> ChileanZone.SUR
    }

    fun inferBiome(lat: Double, lng: Double, placeName: String?): BiomeStyle {
        val text = (placeName ?: "").lowercase()
        return when {
            text.containsAny("playa", "viña", "valparaíso", "la serena", "antofagasta", "arica", "iquique", "pichilemu", "algarrobo", "talcahuano", "castro", "puerto montt", "punta arenas") ->
                BiomeStyle.PLAYA
            text.containsAny("cordillera", "andes", "farellones", "cajón", "putre", "san pedro", "lauca", "nevados", "paine") ->
                BiomeStyle.MONTANA
            text.containsAny("valdivia", "puyehue", "pucon", "pucón", "villarrica", "osorno", "chiloé", "aysén", "coyhaique", "bosque", "parque") ->
                BiomeStyle.BOSQUE
            text.containsAny("santiago", "providencia", "las condes", "concepción", "temuco", "rancagua", "talca") ->
                BiomeStyle.URBANO
            lng > -70.4 && lat in -38.0..-17.5 -> BiomeStyle.MONTANA
            lat <= -38.0 -> BiomeStyle.BOSQUE
            lng < -71.5 -> BiomeStyle.PLAYA
            else -> BiomeStyle.RURAL
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }

    private fun formatLatLabel(zone: ChileanZone): String =
        "${zone.label} · GPS Chile"

    fun openInGoogleMaps(latitude: Double, longitude: Double, label: String) {
        val encoded = Uri.encode(label)
        val uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encoded)")
        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(mapIntent) }
            .onFailure {
                val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitude,$longitude")
                val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(webIntent) }
            }
    }
}
