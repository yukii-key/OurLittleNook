package com.codetrio.spatialflow.nook

import java.io.File
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.UUID

class NookViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("nook", Context.MODE_PRIVATE)

    // ---- look & feel (saved on this phone only) ----
    private val _themeId = MutableStateFlow(prefs.getString(KEY_THEME, "strawberry") ?: "strawberry")
    val themeId: StateFlow<String> = _themeId.asStateFlow()

    private val _darkMode = MutableStateFlow(prefs.getString(KEY_DARK, "auto") ?: "auto")
    val darkMode: StateFlow<String> = _darkMode.asStateFlow()

    private val _background = MutableStateFlow(prefs.getString(KEY_BG, null)?.takeIf { File(it).exists() })
    /** Path of the custom background picture, or null. */
    val background: StateFlow<String?> = _background.asStateFlow()

    private val _bgDim = MutableStateFlow(prefs.getFloat(KEY_BG_DIM, 0.55f))
    /** How strongly the theme colour covers the picture (higher = easier to read). */
    val bgDim: StateFlow<Float> = _bgDim.asStateFlow()

    private val _roomCode = MutableStateFlow(prefs.getString(KEY_ROOM, "") ?: "")
    val roomCode: StateFlow<String> = _roomCode.asStateFlow()

    private val _myId = MutableStateFlow(prefs.getString(KEY_ID, "") ?: "")
    val myId: StateFlow<String> = _myId.asStateFlow()

    private val _people = MutableStateFlow<Map<String, NookPerson>>(emptyMap())
    val people: StateFlow<Map<String, NookPerson>> = _people.asStateFlow()

    /** Oldest first. */
    private val _messages = MutableStateFlow<List<NookMessage>>(emptyList())
    val messages: StateFlow<List<NookMessage>> = _messages.asStateFlow()

    /** Newest first. */
    private val _memories = MutableStateFlow<List<NookMemory>>(emptyList())
    val memories: StateFlow<List<NookMemory>> = _memories.asStateFlow()

    /** Newest first. */
    private val _songs = MutableStateFlow<List<NookSong>>(emptyList())
    val songs: StateFlow<List<NookSong>> = _songs.asStateFlow()

    private val _roomInfo = MutableStateFlow(NookRoomInfo())
    val roomInfo: StateFlow<NookRoomInfo> = _roomInfo.asStateFlow()

    private val _daily = MutableStateFlow<List<NookDaily>>(emptyList())
    val daily: StateFlow<List<NookDaily>> = _daily.asStateFlow()

    private val _jar = MutableStateFlow<List<NookJarNote>>(emptyList())
    val jar: StateFlow<List<NookJarNote>> = _jar.asStateFlow()

    private var lastPulseSeen: Long? = null
    private var lastPulseSent = 0L

    private val _peopleLoaded = MutableStateFlow(false)
    val peopleLoaded: StateFlow<Boolean> = _peopleLoaded.asStateFlow()

    private val _shareListening = MutableStateFlow(prefs.getBoolean(KEY_SHARE, true))
    val shareListening: StateFlow<Boolean> = _shareListening.asStateFlow()

    /** Emoji lists for the heart/hug/kiss confetti. */
    private val _bursts = MutableSharedFlow<List<String>>(extraBufferCapacity = 8)
    val bursts: SharedFlow<List<String>> = _bursts.asSharedFlow()

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private var syncJob: Job? = null
    private var knownMessageIds: MutableSet<String>? = null
    private var lastPublished: Triple<String, String, Boolean>? = null
    private var latestNowPlaying: NowPlayingArgs? = null

    private data class NowPlayingArgs(val title: String?, val artist: String?, val videoId: String?, val playing: Boolean)

    val hasProfile: Boolean
        get() = _myId.value.isNotBlank() && _people.value.containsKey(_myId.value)

    init {
        if (_roomCode.value.isNotBlank()) connect()
    }

    // ---------- room ----------

    /** Returns an error message, or null if the code was accepted. */
    fun joinRoom(rawCode: String): String? {
        val code = rawCode.trim().lowercase()
        if (code.length < 8) return "Make the code at least 8 characters 🌷"
        if (!code.matches(Regex("[a-z0-9-]+"))) return "Use only letters, numbers and dashes 🌷"
        prefs.edit().putString(KEY_ROOM, code).apply()
        _roomCode.value = code
        resetData()
        connect()
        return null
    }

    fun leaveRoom() {
        syncJob?.cancel()
        prefs.edit().remove(KEY_ROOM).remove(KEY_ID).apply()
        _roomCode.value = ""
        _myId.value = ""
        resetData()
    }

    private fun resetData() {
        _people.value = emptyMap()
        _messages.value = emptyList()
        _memories.value = emptyList()
        _songs.value = emptyList()
        _roomInfo.value = NookRoomInfo()
        _daily.value = emptyList()
        _jar.value = emptyList()
        lastPulseSeen = null
        _peopleLoaded.value = false
        knownMessageIds = null
        lastPublished = null
    }

    private fun connect() {
        val code = _roomCode.value
        if (code.isBlank()) return
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                NookRepository.ensureSignedIn()
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t sign in 🥺 (is Anonymous sign-in enabled in Firebase?)")
                return@launch
            }

            launch {
                NookRepository.people(code)
                    .catch { _toasts.tryEmit("Lost connection 🥺") }
                    .collect { list ->
                        _people.value = list.associateBy { it.id }
                        checkIncomingPulse(list)
                        _peopleLoaded.value = true
                        // The player may have started before our profile existed: send it now.
                        if (lastPublished == null) {
                            latestNowPlaying?.let { publishNowPlaying(it.title, it.artist, it.videoId, it.playing) }
                        }
                    }
            }
            launch {
                NookRepository.memories(code)
                    .catch { _toasts.tryEmit("Lost connection 🥺") }
                    .collect { _memories.value = it }
            }
            launch {
                NookRepository.songs(code)
                    .catch { _toasts.tryEmit("Lost connection 🥺") }
                    .collect { _songs.value = it }
            }
            launch {
                NookRepository.daily(code)
                    .catch { _toasts.tryEmit("Lost connection 🥺") }
                    .collect { _daily.value = it }
            }
            launch {
                NookRepository.jar(code)
                    .catch { _toasts.tryEmit("Lost connection 🥺") }
                    .collect { _jar.value = it }
            }
            launch {
                NookRepository.roomInfo(code)
                    .catch { _toasts.tryEmit("Lost connection 🥺") }
                    .collect { _roomInfo.value = it }
            }
            launch {
                NookRepository.messages(code)
                    .catch { _toasts.tryEmit("Lost connection 🥺") }
                    .collect { newestFirst ->
                        val ordered = newestFirst.sortedBy { it.ts }
                        val known = knownMessageIds
                        if (known == null) {
                            knownMessageIds = ordered.map { it.id }.toMutableSet()
                        } else {
                            val me = _myId.value
                            val fresh = ordered.filter { it.id !in known && it.by != me }
                            known.addAll(ordered.map { it.id })
                            fresh.lastOrNull()?.let { _bursts.tryEmit(emojisFor(it.type)) }
                        }
                        _messages.value = ordered
                    }
            }
        }
    }

    // ---------- profile ----------

    fun saveProfile(name: String, character: String) {
        val code = _roomCode.value
        val cleanName = name.trim()
        if (code.isBlank() || cleanName.isEmpty()) return
        // The id comes from the name the first time, so reinstalling and typing the
        // same name again gets you back into your old profile.
        val id = _myId.value.ifBlank {
            UUID.nameUUIDFromBytes(cleanName.lowercase().toByteArray()).toString()
        }
        prefs.edit().putString(KEY_ID, id).apply()
        _myId.value = id
        viewModelScope.launch {
            try {
                NookRepository.saveProfile(code, id, cleanName, character)
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t save, try again 🥺")
            }
        }
    }

    // ---------- messages & memories ----------

    fun sendMessage(text: String, mood: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        send(NookMessage(newId(), _myId.value, clean, "msg", mood, System.currentTimeMillis()))
    }

    fun sendSticker(type: String) {
        send(NookMessage(newId(), _myId.value, "", type, "", System.currentTimeMillis()))
    }

    private fun send(message: NookMessage) {
        val code = _roomCode.value
        if (code.isBlank() || message.by.isBlank()) return
        // Make our own sends count as "known" so they don't trigger the incoming confetti.
        knownMessageIds?.add(message.id)
        _bursts.tryEmit(emojisFor(message.type))
        viewModelScope.launch {
            try {
                NookRepository.sendMessage(code, message)
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t send, try again 🥺")
            }
        }
    }

    /**
     * Saves a memory. Any picked photos are shrunk to small JPEGs first (off the main thread).
     * Returns after the work is started; [onDone] runs on the main thread when it finished or failed.
     */
    fun addMemory(
        title: String,
        date: String,
        note: String,
        emoji: String,
        photoUris: List<Uri> = emptyList(),
        song: String = "",
        songUrl: String = "",
        onDone: (Boolean) -> Unit = {}
    ) {
        val code = _roomCode.value
        val cleanTitle = title.trim()
        if (code.isBlank() || cleanTitle.isEmpty() || _myId.value.isBlank()) {
            _toasts.tryEmit("Set your name first (tap the bunny and bear) 🌷")
            onDone(false)
            return
        }
        viewModelScope.launch {
            try {
                val photos = withContext(Dispatchers.IO) {
                    photoUris.take(MAX_PHOTOS).mapNotNull {
                        NookImages.toBase64Jpeg(getApplication<Application>().contentResolver, it)
                    }
                }
                if (photoUris.isNotEmpty() && photos.isEmpty()) {
                    _toasts.tryEmit("Couldn’t read that picture 🥺")
                    onDone(false)
                    return@launch
                }
                val memory = NookMemory(
                    id = newId(),
                    by = _myId.value,
                    title = cleanTitle,
                    date = date,
                    note = note.trim(),
                    emoji = emoji,
                    ts = System.currentTimeMillis(),
                    photos = photos,
                    song = song.trim(),
                    songUrl = if (songUrl.startsWith("https://")) songUrl else ""
                )
                // Firestore documents are limited to 1 MB; stay well under it.
                if (photos.sumOf { it.length } > 800_000) {
                    _toasts.tryEmit("Those pictures are too big, try fewer or smaller ones 🥺")
                    onDone(false)
                    return@launch
                }
                _bursts.tryEmit(listOf("📸", "💖"))
                val confirmed = NookRepository.saveMemory(code, memory)
                if (!confirmed) {
                    _toasts.tryEmit("Saved on this phone 📴 It will upload when you’re back online")
                }
                onDone(true)
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t save, try again 🥺")
                onDone(false)
            }
        }
    }

    /** What the player is on right now, as (label, link), or null if nothing is playing/paused. */
    fun currentSongForMemory(): Pair<String, String>? {
        val np = latestNowPlaying ?: return null
        val label = songLabel(np.title, np.artist)
        if (label.isEmpty()) return null
        return label to songLink(np.videoId, label)
    }

    /** Give or take back a heart on a memory. */
    fun toggleHeart(memoryId: String, on: Boolean) {
        val code = _roomCode.value
        val me = _myId.value
        if (code.isBlank() || me.isBlank()) return
        viewModelScope.launch {
            try {
                NookRepository.setHeart(code, memoryId, me, on)
                if (on) _bursts.tryEmit(listOf("💗", "✨"))
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t send the heart 🥺")
            }
        }
    }

    // ---------- shared playlist ----------

    fun addPlaylistSong(label: String, link: String) {
        val code = _roomCode.value
        val clean = label.trim()
        if (code.isBlank() || clean.isEmpty() || _myId.value.isBlank()) return
        val song = NookSong(newId(), _myId.value, clean, if (link.startsWith("https://")) link else "", System.currentTimeMillis())
        viewModelScope.launch {
            try {
                NookRepository.saveSong(code, song)
                _toasts.tryEmit("Added to Our Playlist 🎵")
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t add the song 🥺")
            }
        }
    }

    fun addPlaylistSongFromPlayer() {
        val now = currentSongForMemory()
        if (now == null) _toasts.tryEmit("Nothing is playing right now 🎧") else addPlaylistSong(now.first, now.second)
    }

    fun deletePlaylistSong(id: String) {
        val code = _roomCode.value
        if (code.isBlank()) return
        viewModelScope.launch {
            try {
                NookRepository.deleteSong(code, id)
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t remove it 🥺")
            }
        }
    }

    // ---------- shared dates ----------

    /** [field] is "since" (anniversary) or "meet" (next meet-up); [date] is yyyy-MM-dd. */
    fun saveRoomDate(field: String, date: String) {
        val code = _roomCode.value
        if (code.isBlank() || (field != "since" && field != "meet")) return
        viewModelScope.launch {
            try {
                NookRepository.saveRoomInfo(code, mapOf(field to date))
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t save the date 🥺")
            }
        }
    }

    fun deleteMemory(id: String) {
        val code = _roomCode.value
        if (code.isBlank()) return
        viewModelScope.launch {
            try {
                NookRepository.deleteMemory(code, id)
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t delete 🥺")
            }
        }
    }

    // ---------- now playing ----------

    fun setShareListening(enabled: Boolean) {
        _shareListening.value = enabled
        prefs.edit().putBoolean(KEY_SHARE, enabled).apply()
        if (!enabled) publishNowPlaying(null, null, null, false)
    }

    /**
     * Called by [NowPlayingSync] whenever the player's song or play/pause state changes.
     * Passing a null title clears the shared song.
     */
    fun publishNowPlaying(title: String?, artist: String?, videoId: String?, playing: Boolean) {
        latestNowPlaying = NowPlayingArgs(title, artist, videoId, playing)
        val code = _roomCode.value
        val id = _myId.value
        if (code.isBlank() || id.isBlank() || !_people.value.containsKey(id)) return
        if (!_shareListening.value && title != null) return

        val song = songLabel(title, artist)
        val url = songLink(videoId, song)

        val state = Triple(song, url, playing)
        if (state == lastPublished) return
        lastPublished = state

        viewModelScope.launch {
            try {
                NookRepository.saveNowPlaying(code, id, song, url, playing)
            } catch (_: Exception) {
                lastPublished = null // try again on the next change
            }
        }
    }

    // ---------- look & feel ----------

    fun setTheme(id: String) {
        _themeId.value = id
        prefs.edit().putString(KEY_THEME, id).apply()
    }

    fun setDarkMode(mode: String) {
        _darkMode.value = mode
        prefs.edit().putString(KEY_DARK, mode).apply()
    }

    fun setBackgroundDim(value: Float) {
        _bgDim.value = value
        prefs.edit().putFloat(KEY_BG_DIM, value).apply()
    }

    fun setBackground(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val out = File(app.filesDir, "nook_bg_${System.currentTimeMillis()}.jpg")
            val ok = withContext(Dispatchers.IO) { NookImages.saveJpeg(app.contentResolver, uri, out) }
            if (!ok) {
                out.delete()
                _toasts.tryEmit("Couldn’t use that picture 🥺")
                return@launch
            }
            val old = _background.value
            prefs.edit().putString(KEY_BG, out.absolutePath).apply()
            _background.value = out.absolutePath
            if (old != null) withContext(Dispatchers.IO) { File(old).delete() }
        }
    }

    fun clearBackground() {
        val old = _background.value
        prefs.edit().remove(KEY_BG).apply()
        _background.value = null
        if (old != null) viewModelScope.launch(Dispatchers.IO) { File(old).delete() }
    }

    // ---------- used by the rest of the app (see NookBridge) ----------

    /** Adds the song that is playing to Our Playlist. Returns a short message to show. */
    fun addCurrentSongToPlaylist(): String {
        if (_roomCode.value.isBlank() || _myId.value.isBlank()) return "Join your Nook first 💌"
        val now = currentSongForMemory() ?: return "Nothing is playing right now 🎧"
        addPlaylistSong(now.first, now.second)
        return "Sent to Our Playlist 🎵"
    }

    // ---------- helpers ----------

    // ---------- fun stuff: daily question, love jar, heartbeat ----------

    fun answerDaily(text: String) {
        val code = _roomCode.value
        val me = _myId.value
        val clean = text.trim()
        if (code.isBlank() || me.isBlank() || clean.isEmpty()) return
        viewModelScope.launch {
            try {
                NookRepository.saveDailyAnswer(code, NookQuestions.todayId(), NookQuestions.todayIndex(), me, clean)
                _toasts.tryEmit("Answer locked in 🔒")
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t save your answer 🥺")
            }
        }
    }

    fun addJarNote(text: String) {
        val code = _roomCode.value
        val me = _myId.value
        val clean = text.trim()
        if (code.isBlank() || me.isBlank() || clean.isEmpty()) return
        val note = NookJarNote(newId(), me, clean, System.currentTimeMillis(), 0L)
        viewModelScope.launch {
            try {
                NookRepository.saveJarNote(code, note)
                _bursts.tryEmit(listOf("💌", "💗"))
                _toasts.tryEmit("Dropped in the jar 🫙")
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t add the note 🥺")
            }
        }
    }

    fun openJarNote(note: NookJarNote) {
        val code = _roomCode.value
        if (code.isBlank()) return
        _bursts.tryEmit(listOf("🎀", "✨"))
        viewModelScope.launch {
            try { NookRepository.markJarOpened(code, note.id) } catch (_: Exception) {}
        }
    }

    fun celebrate() {
        _bursts.tryEmit(listOf("💞", "✨", "🎉"))
    }

    /** Sends a little heartbeat to your person (their phone buzzes while the app is running). */
    fun sendPulse() {
        val code = _roomCode.value
        val me = _myId.value
        if (code.isBlank() || me.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - lastPulseSent < 4000) return
        lastPulseSent = now
        buzz()
        _bursts.tryEmit(listOf("💓", "💗"))
        viewModelScope.launch {
            try {
                NookRepository.sendPulse(code, me)
                _toasts.tryEmit("Heartbeat sent 💓")
            } catch (e: Exception) {
                _toasts.tryEmit("Couldn’t send it 🥺")
            }
        }
    }

    private fun checkIncomingPulse(list: List<NookPerson>) {
        val other = list.firstOrNull { it.id != _myId.value } ?: return
        val seen = lastPulseSeen
        if (seen == null) {
            lastPulseSeen = other.pulseTs   // first look: just remember, don't buzz for old pulses
            return
        }
        if (other.pulseTs > seen) {
            lastPulseSeen = other.pulseTs
            if (System.currentTimeMillis() - other.pulseTs < 10 * 60_000L) {
                buzz()
                _bursts.tryEmit(listOf("💓", "💗", "💞"))
                _toasts.tryEmit("💓 ${other.name.ifBlank { "Your person" }} is thinking of you")
            }
        }
    }

    /** Two quick beats, a pause, two more: like a heartbeat. */
    private fun buzz() {
        try {
            val app = getApplication<Application>()
            val pattern = longArrayOf(0, 70, 110, 70, 450, 70, 110, 70)
            if (Build.VERSION.SDK_INT >= 31) {
                val manager = app.getSystemService(VibratorManager::class.java)
                manager?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= 26) {
                    v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(pattern, -1)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun toast(text: String) {
        _toasts.tryEmit(text)
    }

    private fun newId() = UUID.randomUUID().toString()

    private fun songLabel(title: String?, artist: String?): String = when {
        title.isNullOrBlank() -> ""
        artist.isNullOrBlank() || artist == "Unknown Artist" -> title
        else -> "$title – $artist"
    }

    private fun songLink(videoId: String?, label: String): String =
        if (label.isNotEmpty() && !videoId.isNullOrBlank()) "https://music.youtube.com/watch?v=$videoId" else ""

    private fun emojisFor(type: String) = when (type) {
        "hug" -> listOf("🤗", "💗")
        "kiss" -> listOf("💋", "💕")
        "goodmorning" -> listOf("☀️", "🌷")
        "goodnight" -> listOf("🌙", "✨")
        "miss" -> listOf("🥺", "💗")
        else -> listOf("💌", "💗")
    }

    companion object {
        private const val KEY_ROOM = "room_code"
        private const val KEY_ID = "my_id"
        private const val KEY_SHARE = "share_listening"
        private const val KEY_THEME = "theme"
        private const val KEY_DARK = "dark_mode"
        private const val KEY_BG = "bg_path"
        private const val KEY_BG_DIM = "bg_dim"
        const val MAX_PHOTOS = 3
    }
}
