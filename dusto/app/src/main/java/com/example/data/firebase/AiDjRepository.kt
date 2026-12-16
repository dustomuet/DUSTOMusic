package com.example.data.firebase

import android.util.Log
import com.example.data.remote.MusicCatalogRepository
import com.example.model.AiDjSession
import com.example.model.Track
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiDjRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiDjRepository(
    private val catalogRepository: MusicCatalogRepository
) {
    private val djSchema = Schema.obj(
        properties = mapOf(
            "djTitle" to Schema.string(description = "Titre stylisé de la session DJ en français (ex: 'Session Nuit Électro')"),
            "djIntro" to Schema.string(description = "Courte intro chaleureuse et stylée du DJ DUSTØ en français (2 phrases max)"),
            "vibeDescription" to Schema.string(description = "Description courte de l'ambiance sonore (ex: 'Basses profondes, synthés nocturnes, 124 BPM')"),
            "searchQueries" to Schema.array(
                items = Schema.string(),
                description = "4 requêtes de recherche musicale précises (genres, styles ou noms d'artistes célèbres/indépendants) pour trouver de vrais morceaux dans le catalogue mondial"
            ),
            "recommendedGenres" to Schema.array(
                items = Schema.string(),
                description = "3 genres musicaux recommandés (ex: 'Electronic', 'House', 'Pop')"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "Tu es DUSTØ DJ, un curateur musical intelligent expert en musique mondiale (pop, rap, électro, R&B, afrobeats, rock) et scène indépendante. " +
                "À partir des goûts, favoris et historique d'écoute de l'utilisateur, génère des recommandations personnalisées " +
                "et des requêtes de recherche pertinentes pour notre catalogue multi-sources. Réponds en JSON strict."
        )
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = djSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generatePersonalizedDjSession(
        mood: String,
        preferredGenres: List<String>,
        recentFavorites: List<Track>,
        recentHistory: List<Track>
    ): Result<AiDjSession> {
        return try {
            val favSummary = recentFavorites.take(8).joinToString(", ") {
                "${it.title} (${it.artistName} - ${it.genre})"
            }.ifBlank { "Aucun favori enregistré pour l'instant" }

            val histSummary = recentHistory.take(8).joinToString(", ") {
                "${it.title} (${it.genre})"
            }.ifBlank { "Nouvelle session d'écoute" }

            val genresText = preferredGenres.joinToString(", ").ifBlank { "Electronic, House, Pop" }

            val prompt = """
                Humeur demandée par l'auditeur : $mood
                Genres préférés : $genresText
                Morceaux favoris récents : $favSummary
                Historique récent : $histSummary

                Crée une session DJ DUSTØ sur mesure avec 4 requêtes de recherche concises (1-3 mots chacune : artistes ou ambiances)
                adaptées pour découvrir de vrais morceaux audio dans le catalogue mondial et indépendant.
            """.trimIndent()

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Le DJ IA a renvoyé une réponse vide."))
            }

            val json = JSONObject(jsonString)
            val djTitle = json.optString("djTitle", "DUSTØ Mix • $mood")
            val djIntro = json.optString("djIntro", "Bienvenue dans votre mix personnalisé Dustø.")
            val vibeDescription = json.optString("vibeDescription", mood)

            val queriesJson = json.optJSONArray("searchQueries")
            val queries = buildList {
                if (queriesJson != null) {
                    for (i in 0 until queriesJson.length()) {
                        val q = queriesJson.optString(i).trim()
                        if (q.isNotBlank()) add(q)
                    }
                }
            }.ifEmpty { listOf(mood, preferredGenres.firstOrNull() ?: "Electronic") }

            val genresJson = json.optJSONArray("recommendedGenres")
            val recGenres = buildList {
                if (genresJson != null) {
                    for (i in 0 until genresJson.length()) {
                        val g = genresJson.optString(i).trim()
                        if (g.isNotBlank()) add(g)
                    }
                }
            }

            // Resolve real tracks from Audius matching the AI DJ's queries
            val fetchedTracks = coroutineScope {
                queries.take(4).map { q ->
                    async {
                        catalogRepository.searchTracksOnly(q, limit = 6).getOrDefault(emptyList())
                    }
                }.awaitAll().flatten().distinctBy { it.id }.take(18)
            }

            Result.success(
                AiDjSession(
                    djTitle = djTitle,
                    djIntro = djIntro,
                    vibeDescription = vibeDescription,
                    searchQueries = queries,
                    recommendedGenres = recGenres,
                    tracks = fetchedTracks
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI DJ timed out", e)
            Result.failure(IllegalStateException("Le DJ IA a expiré. Vérifiez votre connexion et réessayez."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI DJ failed", e)
            Result.failure(e)
        }
    }
}
