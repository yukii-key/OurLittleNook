package com.codetrio.spatialflow.nook

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * All Firestore access for the Nook lives here.
 *
 * Data layout (the room code is the "secret" that keeps your data private):
 *   rooms/{roomCode}/people/{personId}
 *   rooms/{roomCode}/messages/{messageId}
 *   rooms/{roomCode}/memories/{memoryId}
 *   rooms/{roomCode}/songs/{songId}
 *   rooms/{roomCode}/info/main   (anniversary + next meet-up dates)
 */
object NookRepository {

    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private fun room(code: String): DocumentReference = db.collection("rooms").document(code)

    /** Anonymous sign-in: no email/password, just lets Firestore rules say "signed-in devices only". */
    suspend fun ensureSignedIn() {
        if (auth.currentUser == null) {
            auth.signInAnonymously().awaitResult()
        }
    }

    // ---------- live data ----------

    fun people(code: String): Flow<List<NookPerson>> =
        listen(room(code).collection("people"), NookPerson::class.java)

    fun messages(code: String): Flow<List<NookMessage>> =
        listen(
            room(code).collection("messages")
                .orderBy("ts", Query.Direction.DESCENDING)
                .limit(300),
            NookMessage::class.java
        )

    fun memories(code: String): Flow<List<NookMemory>> =
        listen(
            room(code).collection("memories").orderBy("ts", Query.Direction.DESCENDING),
            NookMemory::class.java
        )

    fun songs(code: String): Flow<List<NookSong>> =
        listen(
            room(code).collection("songs").orderBy("ts", Query.Direction.DESCENDING),
            NookSong::class.java
        )

    fun daily(code: String): Flow<List<NookDaily>> =
        listen(
            room(code).collection("daily").orderBy("id", Query.Direction.DESCENDING).limit(30),
            NookDaily::class.java
        )

    fun jar(code: String): Flow<List<NookJarNote>> =
        listen(
            room(code).collection("jar").orderBy("ts", Query.Direction.DESCENDING).limit(200),
            NookJarNote::class.java
        )

    fun roomInfo(code: String): Flow<NookRoomInfo> = callbackFlow {
        val registration = room(code).collection("info").document("main")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toObject(NookRoomInfo::class.java) ?: NookRoomInfo())
            }
        awaitClose { registration.remove() }
    }

    private fun <T : Any> listen(query: Query, clazz: Class<T>): Flow<List<T>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                trySend(snapshot.toObjects(clazz))
            }
        }
        awaitClose { registration.remove() }
    }

    // ---------- writes ----------

    suspend fun saveProfile(code: String, id: String, name: String, character: String) {
        val data = mapOf("id" to id, "name" to name, "character" to character)
        room(code).collection("people").document(id).set(data, SetOptions.merge()).awaitResult()
    }

    suspend fun saveNowPlaying(
        code: String,
        id: String,
        song: String,
        songUrl: String,
        playing: Boolean
    ) {
        val data = mapOf(
            "song" to song,
            "songUrl" to songUrl,
            "songPlaying" to playing,
            "songTs" to System.currentTimeMillis()
        )
        room(code).collection("people").document(id).set(data, SetOptions.merge()).awaitResult()
    }

    suspend fun sendMessage(code: String, message: NookMessage) {
        room(code).collection("messages").document(message.id).set(message).awaitResult()
    }

    /**
     * Returns true when the server confirmed the save, false when it is only stored on this phone
     * so far (no internet): Firestore keeps it and uploads it by itself later.
     */
    suspend fun saveMemory(code: String, memory: NookMemory): Boolean {
        val task = room(code).collection("memories").document(memory.id).set(memory)
        return kotlinx.coroutines.withTimeoutOrNull(10_000L) { task.awaitResult(); true } ?: false
    }

    suspend fun saveSong(code: String, song: NookSong) {
        room(code).collection("songs").document(song.id).set(song).awaitResult()
    }

    suspend fun deleteSong(code: String, id: String) {
        room(code).collection("songs").document(id).delete().awaitResult()
    }

    suspend fun saveDailyAnswer(code: String, date: String, q: Int, personId: String, text: String) {
        val data = mapOf("id" to date, "q" to q, "answers" to mapOf(personId to text))
        room(code).collection("daily").document(date).set(data, SetOptions.merge()).awaitResult()
    }

    suspend fun saveJarNote(code: String, note: NookJarNote) {
        room(code).collection("jar").document(note.id).set(note).awaitResult()
    }

    suspend fun markJarOpened(code: String, id: String) {
        room(code).collection("jar").document(id).update("openedTs", System.currentTimeMillis()).awaitResult()
    }

    suspend fun sendPulse(code: String, id: String) {
        val data = mapOf("id" to id, "pulseTs" to System.currentTimeMillis())
        room(code).collection("people").document(id).set(data, SetOptions.merge()).awaitResult()
    }

    suspend fun saveRoomInfo(code: String, data: Map<String, Any>) {
        room(code).collection("info").document("main").set(data, SetOptions.merge()).awaitResult()
    }

    suspend fun setHeart(code: String, memoryId: String, personId: String, on: Boolean) {
        val value = if (on) FieldValue.arrayUnion(personId) else FieldValue.arrayRemove(personId)
        room(code).collection("memories").document(memoryId).update("hearts", value).awaitResult()
    }

    suspend fun deleteMemory(code: String, id: String) {
        room(code).collection("memories").document(id).delete().awaitResult()
    }
}

/** Tiny replacement for kotlinx-coroutines-play-services so we need no extra dependency. */
private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
}
