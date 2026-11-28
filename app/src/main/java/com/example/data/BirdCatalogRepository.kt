package com.example.data

import android.content.Context
import com.example.model.BirdHotspot
import com.example.model.BirdRarity
import com.example.model.BirdSpecies
import com.example.model.ChileanZone
import com.example.model.SuggestedRoute
import com.example.ui.theme.BiomeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class BirdCatalogRepository(private val context: Context) {

    private val loadMutex = Mutex()
    @Volatile
    private var cachedSpecies: List<BirdSpecies>? = null

    private val tsvFiles = listOf(
        "birds_raptors_waterbirds.tsv",
        "birds_seabirds_landbirds.tsv",
        "birds_passeriformes_1.tsv",
        "birds_passeriformes_2.tsv",
        "birds_passeriformes_3.tsv"
    )

    suspend fun getAllSpecies(): List<BirdSpecies> {
        cachedSpecies?.let { return it }
        return loadMutex.withLock {
            cachedSpecies?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                val result = LinkedHashMap<String, BirdSpecies>(550)
                for (fileName in tsvFiles) {
                    runCatching {
                        context.assets.open(fileName).bufferedReader().useLines { lines ->
                            lines.forEach { rawLine ->
                                val line = rawLine.trim()
                                if (line.isNotEmpty()) {
                                    parseLine(line)?.let { bird ->
                                        result.putIfAbsent(bird.id, bird)
                                    }
                                }
                            }
                        }
                    }
                }
                result.values.toList()
            }
            cachedSpecies = loaded
            loaded
        }
    }

    suspend fun findBestMatch(
        speciesId: String,
        scientificName: String,
        commonNameEs: String
    ): BirdSpecies? {
        val all = getAllSpecies()
        val cleanId = speciesId.trim().lowercase()
        val cleanSci = scientificName.trim().lowercase()
        val cleanCommon = commonNameEs.trim().lowercase()

        return all.firstOrNull { it.id.equals(cleanId, ignoreCase = true) }
            ?: all.firstOrNull { it.scientificName.equals(cleanSci, ignoreCase = true) }
            ?: all.firstOrNull { it.commonName.equals(cleanCommon, ignoreCase = true) }
            ?: all.firstOrNull {
                cleanSci.isNotBlank() && (
                    it.scientificName.lowercase().contains(cleanSci) ||
                        cleanSci.contains(it.scientificName.lowercase())
                    )
            }
            ?: all.firstOrNull {
                cleanCommon.isNotBlank() && (
                    it.commonName.lowercase().contains(cleanCommon) ||
                        cleanCommon.contains(it.commonName.lowercase())
                    )
            }
    }

    private fun parseLine(line: String): BirdSpecies? {
        val parts = line.split('|')
        if (parts.size < 19) return null
        val id = parts[0].trim()
        if (id.isEmpty()) return null
        val zones = parts[5].split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val subzones = parts[6].split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val biomes = parts[7].split(',').mapNotNull { token ->
            val clean = token.trim().uppercase()
            BiomeStyle.entries.firstOrNull { it.id == clean }
        }.ifEmpty { listOf(BiomeStyle.RURAL) }

        return BirdSpecies(
            id = id,
            commonName = parts[1].trim(),
            scientificName = parts[2].trim(),
            family = parts[3].trim(),
            order = parts[4].trim(),
            zones = zones,
            subzones = subzones,
            biomes = biomes,
            rarity = BirdRarity.fromId(parts[8].trim()),
            conservationStatus = parts[9].trim(),
            endemic = parts[10].trim().equals("true", ignoreCase = true),
            sizeCm = parts[11].trim(),
            freqMinHz = parts[12].trim().toIntOrNull() ?: 1600,
            freqMaxHz = parts[13].trim().toIntOrNull() ?: 4400,
            latMin = parts[14].trim().toDoubleOrNull() ?: -18.0,
            latMax = parts[15].trim().toDoubleOrNull() ?: -55.0,
            regions = parts[16].split(',').map { it.trim() }.filter { it.isNotEmpty() },
            songDescription = parts[17].trim(),
            fieldDescription = parts[18].trim()
        )
    }

    fun getHotspots(): List<BirdHotspot> = CURATED_HOTSPOTS

    companion object {
        private val CURATED_HOTSPOTS = listOf(
            BirdHotspot(
                id = "lluta_humedal",
                name = "Humedal Desembocadura Río Lluta",
                zone = ChileanZone.NORTE,
                subzone = "Costera Litoral",
                regionName = "Arica y Parinacota",
                latitude = -18.4146,
                longitude = -70.3247,
                mapXFraction = 0.62f,
                mapYFraction = 0.05f,
                keyBirds = listOf("Saca-tu-real", "Rayador americano", "Gaviotín chico", "Siete colores", "Garza azul"),
                faunaHighlights = listOf("Zorro culpeo costero", "Corredor de Atacama", "Cangrejo fantasma del Pacífico"),
                floraHighlights = listOf("Totorales costeros (Typha)", "Grama salada", "Sorona (Tessaria absinthioides)"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Sendero Laguna y Barra Costera",
                        distanceKm = "3.4 km",
                        duration = "1 h 45 min",
                        difficulty = "Fácil",
                        description = "Recorrido plano entre pasarelas, lagunas salobres y playa para aves migratorias boreales."
                    )
                ),
                summary = "Puerta norte de la ruta migratoria del Pacífico; más de 180 especies registradas entre humedal y litoral desértico."
            ),
            BirdHotspot(
                id = "lauca_altiplano",
                name = "Parque Nacional Lauca y Lago Chungará",
                zone = ChileanZone.NORTE,
                subzone = "Montaña",
                regionName = "Arica y Parinacota",
                latitude = -18.2485,
                longitude = -69.1520,
                mapXFraction = 0.78f,
                mapYFraction = 0.07f,
                keyBirds = listOf("Tagua gigante", "Suri (Ñandú de la puna)", "Flamenco andino", "Picaflor de la puna", "Cóndor andino"),
                faunaHighlights = listOf("Vicuña altiplánica", "Vizcacha de la sierra", "Taruca o huemul del norte"),
                floraHighlights = listOf("Llareta milenaria (Azorella compacta)", "Queñoa de altura (Polylepis)", "Bofedales de puna"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Circuito Lagunas Cotacotani",
                        distanceKm = "4.8 km",
                        duration = "2 h 30 min",
                        difficulty = "Media (4.500 m s.n.m.)",
                        description = "Observación de taguas gigantes, patos puna y cóndores frente a los volcanes Payachatas."
                    )
                ),
                summary = "Ecosistema altoandino único a 4.500 m de altitud con bofedales vivos, flamencos y aves especialistas de puna."
            ),
            BirdHotspot(
                id = "punta_choros_norte_chico",
                name = "RN Pingüino de Humboldt y Punta de Choros",
                zone = ChileanZone.NORTE,
                subzone = "Costera Litoral",
                regionName = "Coquimbo / Atacama (Norte Chico)",
                latitude = -29.2478,
                longitude = -71.4644,
                mapXFraction = 0.48f,
                mapYFraction = 0.29f,
                keyBirds = listOf("Pingüino de Humboldt", "Yunco", "Lile", "Cormorán guanay", "Pato jergón chico"),
                faunaHighlights = listOf("Chungungo (nutria marina)", "Delfín nariz de botella", "Zorro chilla costero"),
                floraHighlights = listOf("Chañar y algarrobo en quebradas", "Cactáceas costeras (Copiapoa)", "Puya chilensis"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Sendero Isla Damas y Caleta Los Choros",
                        distanceKm = "3.0 km",
                        duration = "1 h 45 min",
                        difficulty = "Fácil",
                        description = "Observación costera e insular de pingüinos de Humboldt, yuncos y aves marinas de la corriente fría."
                    )
                ),
                summary = "Santuario marino emblemático del Norte Chico donde la corriente de Humboldt sostiene colonias únicas de pingüinos y petreles."
            ),
            BirdHotspot(
                id = "el_yali_humedal",
                name = "Reserva Nacional El Yali",
                zone = ChileanZone.CENTRO,
                subzone = "Costa",
                regionName = "Valparaíso (Santo Domingo)",
                latitude = -33.7652,
                longitude = -71.7165,
                mapXFraction = 0.44f,
                mapYFraction = 0.42f,
                keyBirds = listOf("Cisne coscoroba", "Flamenco chileno", "Piquero", "Churrete costero", "Pilpilén común"),
                faunaHighlights = listOf("Coipo nativo", "Quique", "Lobo marino común en roqueríos"),
                floraHighlights = listOf("Doca costera", "Junquillo de marisma", "Boldo y litre en quebradas"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Mirador Laguna Colejuda y Dunas",
                        distanceKm = "4.2 km",
                        duration = "2 h",
                        difficulty = "Fácil",
                        description = "Ideal para fotografiar cisnes de cuello negro, playeros migratorios y rapaces de matorral."
                    )
                ),
                summary = "Principal humedal Ramsar de Chile central; refugio vital de aves acuáticas, playeras y endémicas costeras."
            ),
            BirdHotspot(
                id = "la_campana_yerba_loca",
                name = "PN La Campana y Cordillera Central",
                zone = ChileanZone.CENTRO,
                subzone = "Valles",
                regionName = "Valparaíso / Metropolitana",
                latitude = -32.9522,
                longitude = -71.0964,
                mapXFraction = 0.56f,
                mapYFraction = 0.39f,
                keyBirds = listOf("Turca", "Tapaculo", "Churrín del norte", "Picaflor gigante", "Carpinterito"),
                faunaHighlights = listOf("Degú común", "Zorro chilla", "Culebra de cola larga"),
                floraHighlights = listOf("Palma chilena (Jubaea chilensis)", "Roble de Santiago", "Quillay, peumo y chagual"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Sendero El Andinista – Palma Ocoa",
                        distanceKm = "6.5 km",
                        duration = "3 h 15 min",
                        difficulty = "Media",
                        description = "Bosque esclerófilo y palmares nativos donde habitan los endémicos turca, tenca y canastero."
                    )
                ),
                summary = "Reserva de la Biósfera con la mayor concentración de aves endémicas de Chile central en valles y quebradas."
            ),
            BirdHotspot(
                id = "valdivia_alerce_costero",
                name = "Selva Valdiviana y Santuario Río Cruces",
                zone = ChileanZone.SUR,
                subzone = "Selva Valdiviana",
                regionName = "Los Ríos (Valdivia)",
                latitude = -39.9612,
                longitude = -73.4408,
                mapXFraction = 0.41f,
                mapYFraction = 0.56f,
                keyBirds = listOf("Chucao", "Hued-hued del sur", "Carpintero negro", "Concón", "Cisne de cuello negro"),
                faunaHighlights = listOf("Pudú del sur", "Monito del monte", "Huillín o nutria de río"),
                floraHighlights = listOf("Alerce milenario (Fitzroya cupressoides)", "Coihue, ulmo y olivillo", "Copihue y quila densa"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Sendero Bosque Siempreverde y Chucao",
                        distanceKm = "5.0 km",
                        duration = "2 h 40 min",
                        difficulty = "Media",
                        description = "Inmersión bajo helechos arborescentes y arrayanes tras el canto del chucao y el golpeteo del carpintero negro."
                    )
                ),
                summary = "Bosque templado lluvioso único en el planeta; hogar de rinocríptidos, rapaces forestales y humedales fluviales."
            ),
            BirdHotspot(
                id = "chiloe_chepu_humedal",
                name = "Humedales de Chepu y PN Chiloé",
                zone = ChileanZone.SUR,
                subzone = "Selva Valdiviana",
                regionName = "Los Lagos (Isla Grande de Chiloé)",
                latitude = -42.0625,
                longitude = -74.0278,
                mapXFraction = 0.35f,
                mapYFraction = 0.63f,
                keyBirds = listOf("Chucao", "Martín pescador", "Zarapito de pico recto", "Pilpilén austral", "Bandurria"),
                faunaHighlights = listOf("Zorro de Chiloé (Darwin)", "Pudú", "Nutria huillín"),
                floraHighlights = listOf("Tepú (Tepualia stipularis)", "Arrayán", "Luma y alerce chilote"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Pasarela Bosque Hundido de Chepu",
                        distanceKm = "3.6 km",
                        duration = "2 h",
                        difficulty = "Fácil",
                        description = "Recorrido entre bosques inundados y estuario rico en garzas, martín pescador y aves migratorias australes."
                    )
                ),
                summary = "Corazón insular de la Zona Sur con estuarios vírgenes, bosque húmedo chilote y aves playeras migratorias."
            ),
            BirdHotspot(
                id = "aysen_rio_simpson",
                name = "RN Río Simpson y Carretera Austral",
                zone = ChileanZone.SUR,
                subzone = "Zona Austral",
                regionName = "Aysén (Coyhaique / Puerto Aysén)",
                latitude = -45.4519,
                longitude = -72.3094,
                mapXFraction = 0.42f,
                mapYFraction = 0.72f,
                keyBirds = listOf("Pato cortacorrientes", "Carpintero negro", "Cachaña", "Hued-hued castaño", "Cóndor andino"),
                faunaHighlights = listOf("Huemul del sur", "Puma", "Gato güiña"),
                floraHighlights = listOf("Coigüe común y de Magallanes", "Lenga", "Chilco y calafate"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Sendero Cascada de la Virgen – Río Simpson",
                        distanceKm = "3.2 km",
                        duration = "1 h 45 min",
                        difficulty = "Fácil",
                        description = "Cañón fluvial con rápidos donde habitan patos cortacorrientes y bosques ribereños con carpinteros."
                    )
                ),
                summary = "Puerta norte de la Zona Austral entre fiordos, bosques siempreverdes cordilleranos y ríos glaciares."
            ),
            BirdHotspot(
                id = "torres_del_paine_austral",
                name = "Torres del Paine y Estepa Patagónica",
                zone = ChileanZone.SUR,
                subzone = "Zona Austral",
                regionName = "Magallanes y Antártica Chilena",
                latitude = -50.9423,
                longitude = -73.4068,
                mapXFraction = 0.42f,
                mapYFraction = 0.84f,
                keyBirds = listOf("Ñandú (Choique)", "Cóndor andino", "Pato cortacorrientes", "Carpintero negro", "Bandurria"),
                faunaHighlights = listOf("Guanaco patagónico", "Puma andino", "Huemul del sur", "Zorro culpeo magallánico"),
                floraHighlights = listOf("Lenga (Nothofagus pumilio)", "Ñirre y coihue de Magallanes", "Calafate, notro y coirón"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Ruta Laguna Azul – Cascada Paine",
                        distanceKm = "7.2 km",
                        duration = "3 h 30 min",
                        difficulty = "Media",
                        description = "Transición estepa-bosque de lenga con bandadas de cachañas, caiquenes y cóndores sobre macizos graníticos."
                    ),
                    SuggestedRoute(
                        name = "Sendero Salto Grande – Mirador Cuernos",
                        distanceKm = "6.0 km",
                        duration = "2 h 30 min",
                        difficulty = "Fácil",
                        description = "Excelente para observar águila mora, colegial y patos cortacorrientes en rápidos glaciares."
                    )
                ),
                summary = "Zona Austral icónica donde convergen estepas subantárticas, bosques de Nothofagus y glaciares con avifauna patagónica."
            ),
            BirdHotspot(
                id = "tierra_del_fuego_cabo_hornos",
                name = "Tierra del Fuego y Archipiélago Cabo de Hornos",
                zone = ChileanZone.SUR,
                subzone = "Zona Austral",
                regionName = "Magallanes (Porvenir / Puerto Williams)",
                latitude = -54.9333,
                longitude = -67.6167,
                mapXFraction = 0.56f,
                mapYFraction = 0.94f,
                keyBirds = listOf("Pingüino rey", "Rayadito subantártico", "Caranca", "Albatros de ceja negra", "Quetru no volador"),
                faunaHighlights = listOf("Ballena jorobada y delfín austral", "Foca leopardo", "Nutria marina (Chungungo)"),
                floraHighlights = listOf("Coihue de Magallanes", "Canelo austral (Drimys winteri)", "Turberas de Sphagnum y líquenes subantárticos"),
                suggestedRoutes = listOf(
                    SuggestedRoute(
                        name = "Sendero Bahía Inútil – Pingüino Rey",
                        distanceKm = "2.4 km",
                        duration = "1 h 30 min",
                        difficulty = "Fácil",
                        description = "Pasarelas costeras hacia la única colonia continental estable de pingüino rey fuera de islas subantárticas."
                    ),
                    SuggestedRoute(
                        name = "Parque Etnobotánico Omora (Isla Navarino)",
                        distanceKm = "3.8 km",
                        duration = "2 h",
                        difficulty = "Media",
                        description = "Bosques en miniatura más australes del mundo; observación de picaflor chico, rayadito y comesebo grande."
                    )
                ),
                summary = "El confín sur de América: canales fueguinos, turberas milenarias y aves marinas subantárticas excepcionales."
            )
        )
    }
}
