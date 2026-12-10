package com.codetrio.spatialflow.nook

/**
 * Plain data classes stored in Firestore. Every field has a default value so
 * Firestore can build them with its no-argument constructor.
 */
data class NookPerson(
    val id: String = "",
    val name: String = "",
    val character: String = "bunny",
    val song: String = "",
    val songUrl: String = "",
    val songTs: Long = 0L,
    val songPlaying: Boolean = false,
    /** Time of the last "thinking of you" heartbeat this person sent. */
    val pulseTs: Long = 0L
)

data class NookMessage(
    val id: String = "",
    val by: String = "",
    val text: String = "",
    /** "msg", "hug" or "kiss" */
    val type: String = "msg",
    val mood: String = "",
    val ts: Long = 0L
)

data class NookMemory(
    val id: String = "",
    val by: String = "",
    val title: String = "",
    val date: String = "",
    val note: String = "",
    val emoji: String = "💖",
    val ts: Long = 0L,
    /** Up to 3 small JPEGs, each Base64-encoded (kept tiny so the Firestore document stays under 1 MB). */
    val photos: List<String> = emptyList(),
    /** Song attached to the picture / album, e.g. "Title – Artist". Empty if none. */
    val song: String = "",
    /** Optional https link to play the song (only set for songs played from YouTube Music). */
    val songUrl: String = "",
    /** Ids of the people who gave this memory a heart. */
    val hearts: List<String> = emptyList()
)

/** A song in the shared "Our Playlist". */
data class NookSong(
    val id: String = "",
    val by: String = "",
    /** "Title – Artist" */
    val song: String = "",
    val songUrl: String = "",
    val ts: Long = 0L
)

/** Dates you both see on the top of the Nook (yyyy-MM-dd, empty if not set). */
data class NookRoomInfo(
    val since: String = "",
    val meet: String = ""
)

/** One day of the "Daily Question" game. [id] is the date (yyyy-MM-dd), [answers] maps person id to answer. */
data class NookDaily(
    val id: String = "",
    val q: Int = 0,
    val answers: Map<String, String> = emptyMap()
)

/** A little note in the Love Jar. [openedTs] is 0 until your person pulls it out. */
data class NookJarNote(
    val id: String = "",
    val by: String = "",
    val text: String = "",
    val ts: Long = 0L,
    val openedTs: Long = 0L
)
