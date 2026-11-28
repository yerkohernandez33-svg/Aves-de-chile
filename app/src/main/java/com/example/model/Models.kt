package com.example.model

import androidx.annotation.Keep
import com.example.ui.theme.BiomeStyle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ChileanZone(val label: String, val subzones: List<String>) {
    NORTE("Zona Norte", listOf("Costera Litoral", "Montaña")),
    CENTRO("Zona Centro", listOf("Valles", "Cordillera", "Costa")),
    SUR("Zona Sur", listOf("Selva Valdiviana", "Zona Austral"));

    companion object {
        fun fromLabel(raw: String): ChileanZone =
            entries.firstOrNull { it.label.equals(raw, ignoreCase = true) } ?: CENTRO
    }
}

enum class ChileMacrozone(
    val id: String,
    val label: String,
    val latStart: Double,
    val latEnd: Double,
    val regionsSummary: String,
    val climateEcosystem: String,
    val signatureBirds: List<String>
) {
    NORTE_GRANDE(
        id = "norte_grande",
        label = "Norte Grande",
        latStart = -17.5,
        latEnd = -26.0,
        regionsSummary = "Arica y Parinacota · Tarapacá · Antofagasta",
        climateEcosystem = "Desierto costero de neblina, salares y altiplano sobre 4.000 m",
        signatureBirds = listOf("Tagua gigante", "Flamenco andino", "Suri", "Picaflor de Arica", "Saca-tu-real")
    ),
    NORTE_CHICO(
        id = "norte_chico",
        label = "Norte Chico",
        latStart = -26.0,
        latEnd = -32.2,
        regionsSummary = "Atacama · Coquimbo",
        climateEcosystem = "Valles transversales, islas marinas de Humboldt y matorral semidesértico",
        signatureBirds = listOf("Pingüino de Humboldt", "Yunco", "Loro tricahue", "Churrete costero", "Tenca")
    ),
    ZONA_CENTRAL(
        id = "zona_central",
        label = "Zona Central",
        latStart = -32.2,
        latEnd = -38.0,
        regionsSummary = "Valparaíso · Metropolitana · O'Higgins · Maule · Ñuble",
        climateEcosystem = "Clima mediterráneo, bosque esclerófilo, cordillera alta y humedales costeros",
        signatureBirds = listOf("Turca", "Tapaculo", "Picaflor gigante", "Cisne coscoroba", "Cóndor andino")
    ),
    ZONA_SUR(
        id = "zona_sur",
        label = "Zona Sur",
        latStart = -38.0,
        latEnd = -43.5,
        regionsSummary = "Biobío · La Araucanía · Los Ríos · Los Lagos (Chiloé)",
        climateEcosystem = "Selva valdiviana siempreverde, lagos glaciales, volcanes y archipiélagos",
        signatureBirds = listOf("Chucao", "Hued-hued del sur", "Carpintero negro", "Cisne de cuello negro", "Concón")
    ),
    ZONA_AUSTRAL(
        id = "zona_austral",
        label = "Zona Austral",
        latStart = -43.5,
        latEnd = -56.0,
        regionsSummary = "Aysén · Magallanes y Antártica Chilena",
        climateEcosystem = "Fiordos, bosques de lenga, estepa patagónica y canales subantárticos",
        signatureBirds = listOf("Pingüino rey", "Ñandú (Choique)", "Rayadito subantártico", "Quetru no volador", "Pato cortacorrientes")
    );

    companion object {
        fun fromLatitude(lat: Double): ChileMacrozone = when {
            lat > -26.0 -> NORTE_GRANDE
            lat > -32.2 -> NORTE_CHICO
            lat > -38.0 -> ZONA_CENTRAL
            lat > -43.5 -> ZONA_SUR
            else -> ZONA_AUSTRAL
        }
    }
}

enum class BirdRarity(
    val id: String,
    val labelEs: String,
    val rewardTitle: String,
    val stars: Int
) {
    COMUN("COMUN", "Común", "Avatar Bronce", 1),
    MODERADA("MODERADA", "Moderada", "Avatar Plata", 2),
    DIFICIL("DIFICIL", "Difícil", "Avatar Oro", 3),
    RARA("RARA", "Rara", "Avatar Cóndor", 4),
    MITICA("MITICA", "Mítica", "Avatar Austral", 5);

    companion object {
        fun fromId(raw: String?): BirdRarity =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: COMUN
    }
}

data class BirdSpecies(
    val id: String,
    val commonName: String,
    val scientificName: String,
    val family: String,
    val order: String,
    val zones: List<String>,
    val subzones: List<String>,
    val biomes: List<BiomeStyle>,
    val rarity: BirdRarity,
    val conservationStatus: String,
    val endemic: Boolean,
    val sizeCm: String,
    val freqMinHz: Int,
    val freqMaxHz: Int,
    val latMin: Double,
    val latMax: Double,
    val regions: List<String>,
    val songDescription: String,
    val fieldDescription: String
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val planTier: String = "free",
    val activeAvatarUrl: String = "",
    val activeAvatarSpecies: String = "",
    val unlockedAvatarsCount: Long = 0L,
    val totalPhotosCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlbumPhoto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val speciesId: String = "",
    val commonName: String = "",
    val scientificName: String = "",
    val zone: String = "Zona Centro",
    val subzone: String = "Valles",
    val biome: String = "RURAL",
    val rarity: String = "COMUN",
    val slotIndex: Long = 1L,
    val confidence: Long = 90L,
    val notes: String = "",
    val thumbnailBase64: String = "",
    val rewardAvatarUrl: String = "",
    val audioPeakHz: Long = 0L,
    val locationLabel: String = "",
    val capturedDate: String = "",
    val cameraDevice: String = "",
    val gearNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UnlockedAvatar(
    @DocumentId val id: String = "",
    val userId: String = "",
    val speciesId: String = "",
    val commonName: String = "",
    val scientificName: String = "",
    val rarity: String = "COMUN",
    val avatarUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ForumPost(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String = "",
    val speciesName: String = "",
    val zone: String = "Zona Centro",
    val category: String = "Avistamiento",
    val title: String = "",
    val body: String = "",
    val photoBase64: String = "",
    val locationHint: String = "",
    val visibility: String = "public",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ForumComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String = "",
    val text: String = "",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class BirdIdentificationResult(
    val commonNameEs: String,
    val scientificName: String,
    val confidence: Int,
    val matchedSpeciesId: String,
    val zone: String,
    val subzone: String,
    val rarity: BirdRarity,
    val plumageNotes: String,
    val behaviorNotes: String,
    val isBirdDetected: Boolean
)

data class LocationBiomeState(
    val biome: BiomeStyle = BiomeStyle.BOSQUE,
    val zone: ChileanZone = ChileanZone.CENTRO,
    val placeLabel: String = "Chile · Modo Explorador",
    val latitude: Double = -33.4489,
    val longitude: Double = -70.6693,
    val isGpsActive: Boolean = false,
    val isManualOverride: Boolean = false
)

data class BirdHotspot(
    val id: String,
    val name: String,
    val zone: ChileanZone,
    val subzone: String,
    val regionName: String,
    val latitude: Double,
    val longitude: Double,
    val mapXFraction: Float,
    val mapYFraction: Float,
    val keyBirds: List<String>,
    val faunaHighlights: List<String>,
    val floraHighlights: List<String>,
    val suggestedRoutes: List<SuggestedRoute>,
    val summary: String
)

data class SuggestedRoute(
    val name: String,
    val distanceKm: String,
    val duration: String,
    val difficulty: String,
    val description: String
)

data class AudioSpeciesCandidate(
    val commonNameEs: String,
    val scientificName: String,
    val confidence: Int,
    val matchedSpecies: BirdSpecies?,
    val acousticMatchNotes: String
)

data class AudioIdentificationResult(
    val isBirdSoundDetected: Boolean,
    val acousticSummary: String,
    val peakHz: Int,
    val candidates: List<AudioSpeciesCandidate>
)

data class OfflineZoneStatus(
    val zone: ChileanZone,
    val totalSpecies: Int = 0,
    val cachedImagesCount: Int = 0,
    val isDownloading: Boolean = false,
    val progressPercent: Int = 0,
    val lastSyncedDate: String = ""
)

data class OfflineQueuedCapture(
    val id: String,
    val imagePath: String,
    val capturedDate: String,
    val locationLabel: String,
    val cameraDevice: String,
    val gearNotes: String,
    val audioPeakHz: Int
)

data class WeeklyExplorerScore(
    val authorId: String,
    val authorName: String,
    val authorAvatarUrl: String,
    val sightingsCount: Int,
    val distinctSpeciesCount: Int,
    val likesReceived: Int,
    val scorePoints: Int,
    val explorerTitle: String
)

@Keep
@IgnoreExtraProperties
data class RecommendedSpot(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val name: String = "",
    val zone: String = "Zona Centro",
    val subzone: String = "Valles",
    val regionName: String = "",
    val latitude: Double = -33.4489,
    val longitude: Double = -70.6693,
    val description: String = "",
    val targetBirds: String = "",
    val accessibilityLevel: String = "Sendero plano / Familiar",
    val safetyNotes: String = "",
    val safetyConfirmed: Boolean = true,
    val isPublicAccess: Boolean = true,
    val hasParking: Boolean = false,
    val hasRestrooms: Boolean = false,
    val visibility: String = "public",
    val votesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toBirdHotspot(): BirdHotspot {
        val clampedLat = latitude.coerceIn(-56.0, -17.5)
        val latFrac = ((-17.5 - clampedLat) / (56.0 - 17.5)).toFloat()
        val mapY = (0.06f + latFrac * 0.88f).coerceIn(0.06f, 0.94f)
        // Chile centerline roughly shifts from ~0.62 in north to ~0.46 in center/south
        val centerX = 0.62f - latFrac * 0.14f
        val lonOffset = ((longitude + 71.0) * 0.015).toFloat().coerceIn(-0.08f, 0.08f)
        val mapX = (centerX + lonOffset).coerceIn(0.32f, 0.72f)
        val parsedBirds = targetBirds.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("Observación variada de avifauna local") }
        val accessBadge = buildString {
            append(accessibilityLevel)
            if (hasParking) append(" · Estacionamiento")
            if (hasRestrooms) append(" · Baños")
        }
        return BirdHotspot(
            id = "community_$id",
            name = name,
            zone = ChileanZone.fromLabel(zone),
            subzone = subzone,
            regionName = regionName.ifBlank { zone },
            latitude = latitude,
            longitude = longitude,
            mapXFraction = mapX,
            mapYFraction = mapY,
            keyBirds = parsedBirds,
            faunaHighlights = listOf("Punto recomendado por $authorName", accessBadge),
            floraHighlights = listOf("Seguridad verificada: $safetyNotes"),
            suggestedRoutes = listOf(
                SuggestedRoute(
                    name = "Acceso recomendado: $accessibilityLevel",
                    distanceKm = "Ruta accesible",
                    duration = "Libre",
                    difficulty = "Baja / Segura",
                    description = safetyNotes
                )
            ),
            summary = description
        )
    }
}


