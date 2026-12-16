package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.model.EqPreset
import com.example.model.FavoriteTrackDoc
import com.example.model.HistoryEntryDoc
import com.example.model.PlaylistTrackDoc
import com.example.model.Track
import com.example.model.UserPlaylistDoc
import com.example.model.UserProfileDoc
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreUserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("L'utilisateur doit être connecté avec Google.")
    }

    private fun safeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }

    private fun <T> wrapFirestoreErrors(
        uid: String,
        path: String,
        flow: Flow<T>
    ): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    fun observeUserProfile(userId: String): Flow<UserProfileDoc?> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid"
        emitAll(
            wrapFirestoreErrors(
                uid,
                path,
                db.collection("users").document(uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObject(
                            UserProfileDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeFavorites(userId: String): Flow<List<FavoriteTrackDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/favorites"
        emitAll(
            wrapFirestoreErrors(
                uid,
                path,
                db.collection("users").document(uid).collection("favorites")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            FavoriteTrackDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observePlaylists(userId: String): Flow<List<UserPlaylistDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/playlists"
        emitAll(
            wrapFirestoreErrors(
                uid,
                path,
                db.collection("users").document(uid).collection("playlists")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            UserPlaylistDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observePlaylistTracks(userId: String, playlistId: String): Flow<List<PlaylistTrackDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val safePlId = safeDocId(playlistId)
        val path = "users/$uid/playlists/$safePlId/tracks"
        emitAll(
            wrapFirestoreErrors(
                uid,
                path,
                db.collection("users").document(uid)
                    .collection("playlists").document(safePlId)
                    .collection("tracks")
                    .orderBy("orderIndex", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            PlaylistTrackDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    fun observeHistory(userId: String): Flow<List<HistoryEntryDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/history"
        emitAll(
            wrapFirestoreErrors(
                uid,
                path,
                db.collection("users").document(uid).collection("history")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(60)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            HistoryEntryDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
            )
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid)
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val name = (user.displayName?.takeIf { it.isNotBlank() } ?: "Auditeur Dustø").take(80)
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to name,
                    "email" to user.email?.take(160),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "preferredGenres" to listOf("Electronic", "House"),
                    "totalListeningMs" to 0L,
                    "tracksPlayedCount" to 0L,
                    "equalizerPreset" to EqPreset.FLAT.label.take(40),
                    "djMood" to "Énergie Nocturne",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to name,
                    "email" to user.email?.take(160),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredGenres(genres: List<String>): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val bounded = genres.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredGenres" to bounded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateEqualizerPreset(presetLabel: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "equalizerPreset" to presetLabel.take(40).ifBlank { EqPreset.FLAT.label },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDjMood(mood: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "djMood" to mood.trim().take(80).ifBlank { "Énergie Nocturne" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(track: Track, currentlyFavorite: Boolean): Result<Boolean> {
        val safeTrackId = safeDocId(track.id)
        var path = "users/favorites/$safeTrackId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("favorites").document(safeTrackId)
            path = docRef.path
            if (currentlyFavorite) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "trackId" to safeTrackId,
                    "title" to track.title.take(200).ifBlank { "Titre" },
                    "artistName" to track.artistName.take(120).ifBlank { "Artiste" },
                    "artistId" to safeDocId(track.artistId.ifBlank { "unknown" }),
                    "artworkUrl" to track.artworkUrl.take(600).takeIf { it.isNotBlank() },
                    "streamUrl" to track.streamUrl.take(600).takeIf { it.isNotBlank() },
                    "genre" to track.genre.take(60).takeIf { it.isNotBlank() },
                    "durationSec" to track.durationSec.coerceIn(0, 86400).toLong(),
                    "downloadable" to track.isDownloadable,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createPlaylist(name: String, description: String): Result<String> {
        var path = "users/playlists"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Le nom de la playlist ne peut pas être vide." }
            val plId = "pl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val docRef = db.collection("users").document(uid)
                .collection("playlists").document(plId)
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "description" to description.trim().take(300).takeIf { it.isNotBlank() },
                "trackCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(plId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renamePlaylist(playlistId: String, newName: String, newDescription: String): Result<Unit> {
        val safePlId = safeDocId(playlistId)
        var path = "users/playlists/$safePlId"
        return try {
            val uid = requireUserId()
            val cleanName = newName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Le nom ne peut pas être vide." }
            val docRef = db.collection("users").document(uid)
                .collection("playlists").document(safePlId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "name" to cleanName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newDescription.trim().isNotEmpty()) {
                updates["description"] = newDescription.trim().take(300)
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> {
        val safePlId = safeDocId(playlistId)
        var path = "users/playlists/$safePlId"
        return try {
            val uid = requireUserId()
            val plRef = db.collection("users").document(uid)
                .collection("playlists").document(safePlId)
            path = plRef.path
            val tracksSnap = plRef.collection("tracks").get().await()
            for (doc in tracksSnap.documents) {
                doc.reference.delete().await()
            }
            plRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track): Result<Unit> {
        val safePlId = safeDocId(playlistId)
        val itemId = "item_${safeDocId(track.id)}_${System.currentTimeMillis()}"
        var path = "users/playlists/$safePlId/tracks/$itemId"
        return try {
            val uid = requireUserId()
            val plRef = db.collection("users").document(uid)
                .collection("playlists").document(safePlId)
            val trackRef = plRef.collection("tracks").document(itemId)
            path = trackRef.path

            val existingSnap = plRef.get().await()
            val currentCount = existingSnap.getLong("trackCount") ?: 0L
            val existingCover = existingSnap.getString("coverUrl").orEmpty()

            val payload = mapOf(
                "userId" to uid,
                "playlistId" to safePlId,
                "trackId" to safeDocId(track.id),
                "title" to track.title.take(200).ifBlank { "Titre" },
                "artistName" to track.artistName.take(120).ifBlank { "Artiste" },
                "artistId" to safeDocId(track.artistId.ifBlank { "unknown" }),
                "artworkUrl" to track.artworkUrl.take(600).takeIf { it.isNotBlank() },
                "streamUrl" to track.streamUrl.take(600).takeIf { it.isNotBlank() },
                "genre" to track.genre.take(60).takeIf { it.isNotBlank() },
                "durationSec" to track.durationSec.coerceIn(0, 86400).toLong(),
                "downloadable" to track.isDownloadable,
                "orderIndex" to currentCount.coerceIn(0L, 10000L),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val plUpdates = mutableMapOf<String, Any>(
                "trackCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingCover.isBlank() && track.artworkUrl.isNotBlank()) {
                plUpdates["coverUrl"] = track.artworkUrl.take(600)
            }

            db.runBatch { batch ->
                batch.set(trackRef, payload)
                batch.update(plRef, plUpdates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, itemId: String): Result<Unit> {
        val safePlId = safeDocId(playlistId)
        val safeItemId = safeDocId(itemId)
        var path = "users/playlists/$safePlId/tracks/$safeItemId"
        return try {
            val uid = requireUserId()
            val plRef = db.collection("users").document(uid)
                .collection("playlists").document(safePlId)
            val trackRef = plRef.collection("tracks").document(safeItemId)
            path = trackRef.path

            val plSnap = plRef.get().await()
            val currentCount = plSnap.getLong("trackCount") ?: 0L
            val nextCount = (currentCount - 1L).coerceAtLeast(0L)

            db.runBatch { batch ->
                batch.delete(trackRef)
                batch.update(
                    plRef,
                    mapOf(
                        "trackCount" to nextCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordListeningHistory(track: Track, playedMs: Long): Result<Unit> {
        val entryId = "hist_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        var path = "users/history/$entryId"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val histRef = userRef.collection("history").document(entryId)
            path = histRef.path

            val safePlayed = playedMs.coerceIn(0L, 86_400_000L)
            val payload = mapOf(
                "userId" to uid,
                "trackId" to safeDocId(track.id),
                "title" to track.title.take(200).ifBlank { "Titre" },
                "artistName" to track.artistName.take(120).ifBlank { "Artiste" },
                "artistId" to safeDocId(track.artistId.ifBlank { "unknown" }),
                "artworkUrl" to track.artworkUrl.take(600).takeIf { it.isNotBlank() },
                "streamUrl" to track.streamUrl.take(600).takeIf { it.isNotBlank() },
                "genre" to track.genre.take(60).takeIf { it.isNotBlank() },
                "durationSec" to track.durationSec.coerceIn(0, 86400).toLong(),
                "downloadable" to track.isDownloadable,
                "playedMs" to safePlayed,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.runBatch { batch ->
                batch.set(histRef, payload)
                batch.update(
                    userRef,
                    mapOf(
                        "totalListeningMs" to FieldValue.increment(safePlayed),
                        "tracksPlayedCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearHistory(): Result<Unit> {
        var path = "users/history"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("history")
            path = colRef.path
            val snap = colRef.get().await()
            val docs = snap.documents
            docs.chunked(400).forEach { chunk ->
                db.runBatch { batch ->
                    chunk.forEach { batch.delete(it.reference) }
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
