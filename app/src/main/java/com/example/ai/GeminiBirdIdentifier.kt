package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.BirdCatalogRepository
import com.example.model.AudioIdentificationResult
import com.example.model.AudioSpeciesCandidate
import com.example.model.BirdIdentificationResult
import com.example.model.BirdRarity
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class GeminiBirdIdentifier(
    private val context: Context,
    private val catalogRepository: BirdCatalogRepository
) {
    private fun ensureFirebaseReady(): Boolean {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(appContext) }
        }
        return FirebaseApp.getApps(appContext).isNotEmpty()
    }

    private fun missingFirebaseMessage(): String =
        "La identificación con IA requiere inicializar Firebase (app/google-services.json). " +
            "Si compilaste en GitHub Actions, agrega el secreto GOOGLE_SERVICES_JSON o compila el proyecto desde AI Studio / Kiro con google-services.json."
    private val birdSchema = Schema.obj(
        properties = mapOf(
            "isBirdDetected" to Schema.boolean(description = "True if a wild bird or bird photograph is visible."),
            "commonNameEs" to Schema.string(description = "Common bird name in Spanish used in Chile (e.g. Chincol, Chucao, Cóndor andino)."),
            "scientificName" to Schema.string(description = "Binomial Latin scientific name (e.g. Zonotrichia capensis)."),
            "confidence" to Schema.integer(description = "Confidence percentage between 0 and 100."),
            "zone" to Schema.enumeration(
                values = listOf("Zona Norte", "Zona Centro", "Zona Sur"),
                description = "Primary Chilean biogeographic zone."
            ),
            "subzone" to Schema.string(description = "Chilean subzone (Costera Litoral, Montaña, Valles, Cordillera, Costa, Selva Valdiviana, Zona Austral)."),
            "rarity" to Schema.enumeration(
                values = listOf("COMUN", "MODERADA", "DIFICIL", "RARA", "MITICA"),
                description = "Sighting difficulty rarity in Chile."
            ),
            "plumageNotes" to Schema.string(description = "Concise Spanish visual notes on plumage, beak, and markings seen in the photo."),
            "behaviorNotes" to Schema.string(description = "Concise Spanish field behavior and vocalization tip.")
        )
    )

    private val audioSchema = Schema.obj(
        properties = mapOf(
            "isBirdSoundDetected" to Schema.boolean(description = "True if bird vocalizations or calls are audible in the recording."),
            "acousticSummary" to Schema.string(description = "Brief Spanish bioacoustic description of pitch, syllables, rhythm, and background."),
            "candidates" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "commonNameEs" to Schema.string(description = "Chilean common bird name in Spanish."),
                        "scientificName" to Schema.string(description = "Latin binomial scientific name."),
                        "confidence" to Schema.integer(description = "Acoustic match confidence from 0 to 100."),
                        "acousticMatchNotes" to Schema.string(description = "Short Spanish explanation matching the call cadence and frequency.")
                    )
                ),
                description = "Top 1 to 3 candidate bird species present in Chile."
            )
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = birdSchema
            }
        )
    }

    private val audioModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = audioSchema
            }
        )
    }

    suspend fun identifyBird(
        bitmap: Bitmap,
        audioPeakHz: Int = 0,
        locationHint: String = ""
    ): Result<BirdIdentificationResult> {
        if (!ensureFirebaseReady()) {
            return Result.failure(IllegalStateException(missingFirebaseMessage()))
        }
        return try {
            val scaledBitmap = withContext(Dispatchers.Default) {
                scaleBitmap(bitmap, maxDim = 960)
            }
            val audioContext = if (audioPeakHz > 0) {
                "Frecuencia acústica captada por micrófono en terreno: ~$audioPeakHz Hz."
            } else {
                "Sin audio de micrófono adjunto."
            }
            val geoContext = if (locationHint.isNotBlank()) {
                "Ubicación estimada del observador: $locationHint."
            } else {
                "Ubicación: Chile."
            }

            val promptText = """
                Eres un ornitólogo experto en aves silvestres de Chile (más de 500 especies).
                Analiza esta fotografía y determina si aparece un ave.
                Si es un ave presente en Chile (nativa, endémica, residente, migratoria o asilvestrada), identifica la especie exacta con su nombre común chileno en español y su nombre científico en latín.
                $audioContext
                $geoContext
                Responde únicamente en el esquema JSON solicitado con notas útiles en español.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                model.generateContent(
                    content {
                        image(scaledBitmap)
                        text(promptText)
                    }
                )
            }

            val rawJson = response.text?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("El modelo no devolvió resultados."))

            val json = JSONObject(rawJson)
            val isBird = json.optBoolean("isBirdDetected", false)
            val commonEs = json.optString("commonNameEs", "Ave no identificada")
            val scientific = json.optString("scientificName", "")
            val confidence = json.optInt("confidence", 0).coerceIn(0, 100)
            val zone = json.optString("zone", "Zona Centro")
            val subzone = json.optString("subzone", "Valles")
            val rarity = BirdRarity.fromId(json.optString("rarity", "COMUN"))
            val plumageNotes = json.optString("plumageNotes", "")
            val behaviorNotes = json.optString("behaviorNotes", "")

            val matched = if (isBird) {
                catalogRepository.findBestMatch("", scientific, commonEs)
            } else {
                null
            }

            val result = BirdIdentificationResult(
                commonNameEs = matched?.commonName ?: commonEs,
                scientificName = matched?.scientificName ?: scientific,
                confidence = confidence,
                matchedSpeciesId = matched?.id ?: normalizeId(scientific, commonEs),
                zone = matched?.zones?.firstOrNull() ?: zone,
                subzone = matched?.subzones?.firstOrNull() ?: subzone,
                rarity = matched?.rarity ?: rarity,
                plumageNotes = plumageNotes,
                behaviorNotes = behaviorNotes.ifBlank { matched?.fieldDescription.orEmpty() },
                isBirdDetected = isBird
            )
            Result.success(result)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini identification timed out", e)
            Result.failure(IllegalStateException("La identificación tardó más de 60 segundos. Intenta nuevamente."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini identification failed", e)
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("FirebaseApp", ignoreCase = true)) {
                Result.failure(IllegalStateException(missingFirebaseMessage()))
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun identifyBirdFromAudio(
        wavBytes: ByteArray,
        peakHz: Int,
        zoneLabel: String,
        biomeLabel: String
    ): Result<AudioIdentificationResult> {
        if (!ensureFirebaseReady()) {
            return Result.failure(IllegalStateException(missingFirebaseMessage()))
        }
        return try {
            val promptText = """
                Eres un especialista en bioacústica de aves silvestres de Chile.
                Escucha este audio de campo grabado en $zoneLabel (bioma $biomeLabel). Frecuencia dominante estimada: ${if (peakHz > 0) "$peakHz Hz" else "no medida"}.
                Determina si se escuchan cantos o reclamos de aves y propone hasta 3 posibles especies presentes en Chile ordenadas por probabilidad, con explicación concisa en español.
                Responde únicamente en el esquema JSON solicitado.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                audioModel.generateContent(
                    content {
                        inlineData(wavBytes, "audio/wav")
                        text(promptText)
                    }
                )
            }

            val rawJson = response.text?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("La IA no devolvió resultados acústicos."))

            val json = JSONObject(rawJson)
            val isBirdSound = json.optBoolean("isBirdSoundDetected", false)
            val summary = json.optString("acousticSummary", "")
            val arr = json.optJSONArray("candidates")
            val candidates = mutableListOf<AudioSpeciesCandidate>()
            if (arr != null) {
                for (i in 0 until minOf(arr.length(), 3)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val commonEs = item.optString("commonNameEs", "").trim()
                    val sci = item.optString("scientificName", "").trim()
                    val conf = item.optInt("confidence", 0).coerceIn(0, 100)
                    val notes = item.optString("acousticMatchNotes", "").trim()
                    if (commonEs.isBlank() && sci.isBlank()) continue
                    val matched = catalogRepository.findBestMatch("", sci, commonEs)
                    candidates.add(
                        AudioSpeciesCandidate(
                            commonNameEs = matched?.commonName ?: commonEs,
                            scientificName = matched?.scientificName ?: sci,
                            confidence = conf,
                            matchedSpecies = matched,
                            acousticMatchNotes = notes
                        )
                    )
                }
            }
            Result.success(
                AudioIdentificationResult(
                    isBirdSoundDetected = isBirdSound,
                    acousticSummary = summary,
                    peakHz = peakHz,
                    candidates = candidates
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini audio identification timed out", e)
            Result.failure(IllegalStateException("El análisis de audio tardó demasiado. Intenta con un clip más corto."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini audio identification failed", e)
            val msg = e.localizedMessage.orEmpty()
            if (msg.contains("FirebaseApp", ignoreCase = true)) {
                Result.failure(IllegalStateException(missingFirebaseMessage()))
            } else {
                Result.failure(e)
            }
        }
    }

    private fun normalizeId(scientific: String, commonEs: String): String {
        val base = (scientific.ifBlank { commonEs }).lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return base.ifBlank { "ave_chile" }.take(64)
    }

    companion object {
        private const val TAG = "GeminiBirdIdentifier"

        fun scaleBitmap(source: Bitmap, maxDim: Int): Bitmap {
            val width = source.width
            val height = source.height
            if (width <= maxDim && height <= maxDim) return source
            val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
            val targetW = (width * ratio).toInt().coerceAtLeast(1)
            val targetH = (height * ratio).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }

        fun encodeThumbnailBase64(bitmap: Bitmap): String {
            val scaled = scaleBitmap(bitmap, maxDim = 420)
            var quality = 78
            var encoded: String
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                quality -= 12
            } while (encoded.length > 140_000 && quality >= 25)
            return encoded.take(148_000)
        }
    }
}
