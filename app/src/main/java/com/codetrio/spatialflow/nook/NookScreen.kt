package com.codetrio.spatialflow.nook

import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.foundation.shape.CircleShape
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.codetrio.spatialflow.model.SongItem
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.interaction.MutableInteractionSource

/**
 * Entry point of the Nook tab. [playerActive] should be true while a song is loaded so the
 * screen leaves room for the app's mini player.
 */
@Composable
fun NookScreen(
    viewModel: NookViewModel,
    /** Real height of everything drawn over the bottom of this screen (nav bar + mini player). */
    bottomOverlay: Dp,
    onPlaySong: (SongItem) -> Unit = {}
) {
    val themeId by viewModel.themeId.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val bgPath by viewModel.background.collectAsStateWithLifecycle()
    val bgDim by viewModel.bgDim.collectAsStateWithLifecycle()
    val bgBitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, bgPath) {
        value = bgPath?.let { path ->
            withContext(Dispatchers.IO) { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }
        }
    }

    NookTheme(themeId, darkMode) {
        val palette = LocalNook.current
        val room by viewModel.roomCode.collectAsStateWithLifecycle()

        val density = androidx.compose.ui.platform.LocalDensity.current
        val imeBottomPx = WindowInsets.ime.getBottom(density)
        val windowHeightPx = LocalWindowInfo.current.containerSize.height
        var rootBottomPx by remember { mutableFloatStateOf(0f) }
        // Keyboard up: lift the composer by exactly how far the keyboard covers this screen.
        // Keyboard down: keep it clear of the nav bar and the mini player, using their real heights.
        val bottomPad = if (imeBottomPx > 0) {
            val overlapPx = (rootBottomPx - (windowHeightPx - imeBottomPx)).coerceAtLeast(0f)
            with(density) { overlapPx.toDp() } + 8.dp
        } else {
            bottomOverlay + 8.dp
        }

        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { c ->
                    rootBottomPx = c.positionInWindow().y + c.size.height
                }
                .background(Brush.verticalGradient(listOf(palette.bg, palette.bg2)))
        ) {
            bgBitmap?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // A soft cover in the theme colour keeps the text readable on any picture.
                Box(Modifier.fillMaxSize().background(palette.bg.copy(alpha = bgDim)))
            }
            FloatingHearts()
            if (room.isBlank()) {
                PairingScreen(onJoin = { viewModel.joinRoom(it) })
            } else {
                NookMain(viewModel, bottomPad, onPlaySong)
            }
            BurstLayer(viewModel.bursts)
            ToastHost(viewModel.toasts, bottomPad)
        }
    }
}

// ---------------------------------------------------------------------------
// Pairing: both of you type the same secret code
// ---------------------------------------------------------------------------

@Composable
private fun PairingScreen(onJoin: (String) -> String?) {
    val p = LocalNook.current
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            CharacterAvatar("bunny", Modifier.size(72.dp))
            Text("💗", fontSize = 26.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp))
            CharacterAvatar("bear", Modifier.size(72.dp), phase = true)
        }
        Spacer(Modifier.height(8.dp))
        Text("Our Little Nook", color = p.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "One of you makes a secret code and sends it to the other. " +
                "Type the same code on both phones and you’re in 💕",
            color = p.soft, fontSize = 14.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))

        NookField(
            value = code,
            onValueChange = { code = it; error = null },
            placeholder = "Secret code (8+ letters or numbers)",
            maxLength = 40
        )
        error?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, color = p.pink2, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NookButton("✨ Make a code", background = p.soft) {
                code = UUID.randomUUID().toString().replace("-", "").take(12)
                error = null
            }
            NookButton("Join 💖") { error = onJoin(code) }
        }
        if (code.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            NookButton("📨 Send code to my love", background = p.pink) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "Join me in our little nook 💕 Open the app, tap Nook, and enter this code: ${code.trim().lowercase()}")
                }
                context.startActivity(Intent.createChooser(send, "Send code"))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Main screen
// ---------------------------------------------------------------------------

@Composable
private fun NookMain(vm: NookViewModel, bottomPad: Dp, onPlaySong: (SongItem) -> Unit) {
    val people by vm.people.collectAsStateWithLifecycle()
    val myId by vm.myId.collectAsStateWithLifecycle()
    val loaded by vm.peopleLoaded.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val share by vm.shareListening.collectAsStateWithLifecycle()
    val room by vm.roomCode.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val daily by vm.daily.collectAsStateWithLifecycle()
    val jar by vm.jar.collectAsStateWithLifecycle()
    val roomInfo by vm.roomInfo.collectAsStateWithLifecycle()
    val playSong = rememberSongPlayer(vm, onPlaySong)

    val me = people[myId]
    val other = people.values.firstOrNull { it.id != myId }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSetup by rememberSaveable { mutableStateOf(false) }
    var showCustomize by rememberSaveable { mutableStateOf(false) }
    val needsProfile = loaded && me == null

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Header(me, other) { showSetup = true }
        NowPlayingRow(people.values.toList(), myId, share, onPlay = playSong, onCustomize = { showCustomize = true }) { vm.setShareListening(it) }
        TogetherRow(roomInfo) { field, date -> vm.saveRoomDate(field, date) }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TabButton("💌 Chat", tab == 0, Modifier) { tab = 0 }
            TabButton("📸 Memories", tab == 1, Modifier) { tab = 1 }
            TabButton("🎵 Playlist", tab == 2, Modifier) { tab = 2 }
            TabButton("✨ Fun", tab == 3, Modifier) { tab = 3 }
        }

        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> MessagesTab(vm, people, myId, messages, bottomPad)
                1 -> MemoriesTab(vm, people, myId, memories, bottomPad, playSong)
                2 -> PlaylistTab(vm, people, myId, songs, bottomPad, playSong)
                else -> FunTab(vm, people, myId, daily, jar, bottomPad)
            }
        }
    }

    if (showCustomize) {
        CustomizeDialog(vm) { showCustomize = false }
    }

    if (showSetup || needsProfile) {
        SetupDialog(
            initialName = me?.name ?: "",
            initialCharacter = me?.character ?: "bunny",
            roomCode = room,
            canDismiss = !needsProfile,
            onSave = { name, character ->
                vm.saveProfile(name, character)
                showSetup = false
            },
            onDismiss = { showSetup = false },
            onLeaveRoom = {
                showSetup = false
                vm.leaveRoom()
            }
        )
    }
}

@Composable
private fun Header(me: NookPerson?, other: NookPerson?, onEditProfile: () -> Unit) {
    val p = LocalNook.current
    val lines = remember {
        listOf(
            "I miss you 💕", "You’re my favorite 🌸", "Sending you a hug 🤗",
            "Tell me about your day ☁️", "Love you lots 💖", "You make me smile 🌷", "Thinking of you ✨"
        )
    }
    var lineIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(6000)
            lineIndex = (lineIndex + 1) % lines.size
        }
    }
    val beat by rememberInfiniteTransition(label = "beat").animateFloat(
        initialValue = 1f, targetValue = 1.3f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "beatScale"
    )

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onEditProfile
            ),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CharacterAvatar(me?.character ?: "bunny", Modifier.size(64.dp))
            Text(
                "💗", fontSize = 26.sp,
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .graphicsLayer { scaleX = beat; scaleY = beat }
            )
            CharacterAvatar(other?.character ?: "bear", Modifier.size(64.dp), phase = true)
        }
        Text("Our Little Nook", color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(
            if (other != null) "You and ${other.name}, together 💕" else "Waiting for your person to join 🌷",
            color = p.soft, fontSize = 13.sp
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(p.card)
                .border(2.dp, p.line, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 3.dp)
        ) {
            Crossfade(targetState = lineIndex, label = "say") { i ->
                Text(lines[i], color = p.ink, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun NowPlayingRow(
    people: List<NookPerson>,
    myId: String,
    share: Boolean,
    onPlay: (String, String) -> Unit,
    onCustomize: () -> Unit,
    onToggleShare: (Boolean) -> Unit
) {
    val p = LocalNook.current
    val uriHandler = LocalUriHandler.current
    val now = System.currentTimeMillis()
    val listening = people.filter { it.song.isNotBlank() && now - it.songTs < 6 * 3600_000L }

    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Pill(onClick = onCustomize) {
            Text("🎨 Customize", color = p.ink, fontSize = 12.sp)
        }
        listening.forEach { person ->
            val who = if (person.id == myId) "You" else person.name
            val icon = if (person.songPlaying) "🎵" else "⏸"
            Pill {
                Text("$icon $who: ${person.song}", color = p.ink, fontSize = 12.sp)
                Text(
                    "  🎧 play",
                    color = p.pink2, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onPlay(person.song, person.songUrl) }
                )
                if (person.songUrl.startsWith("https://")) {
                    Text(
                        "  ▶ open",
                        color = p.pink2,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            try { uriHandler.openUri(person.songUrl) } catch (_: Exception) {}
                        }
                    )
                }
            }
        }
        Pill(onClick = { onToggleShare(!share) }) {
            Text(
                if (share) "🎧 Sharing what I play: on" else "🎧 Sharing what I play: off",
                color = p.ink, fontSize = 12.sp
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Messages
// ---------------------------------------------------------------------------

private val MoodOptions = listOf("🥰", "😊", "🥺", "😢", "😤", "😴")
private val dateTimeFormat = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())

@Composable
private fun MessagesTab(
    vm: NookViewModel,
    people: Map<String, NookPerson>,
    myId: String,
    messages: List<NookMessage>,
    bottomPad: Dp
) {
    val p = LocalNook.current
    var text by rememberSaveable { mutableStateOf("") }
    var mood by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val newestFirst = remember(messages) { messages.asReversed() }

    val newestId = newestFirst.firstOrNull()?.id
    LaunchedEffect(newestId) {
        if (newestId != null &&
            (listState.firstVisibleItemIndex <= 2 || newestFirst.first().by == myId)
        ) {
            listState.animateScrollToItem(0)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            if (messages.isEmpty()) {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CharacterAvatar("bunny", Modifier.size(80.dp))
                    Text("No messages yet… say hi! 💕", color = p.soft, fontSize = 14.sp)
                }
            }
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(newestFirst, key = { it.id }) { m ->
                    MessageItem(m, mine = m.by == myId, person = people[m.by])
                }
            }
        }

        // composer
        val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(p.card)
                .border(2.dp, p.line, shape)
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MoodOptions.forEach { m ->
                        EmojiChip(m, selected = mood == m) { mood = if (mood == m) "" else m }
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NookStickers.all.forEach { sticker ->
                    Text(
                        sticker.chip, color = p.pink2, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { vm.sendSticker(sticker.type) }
                            .padding(6.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NookField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "Tell them how you feel…",
                    modifier = Modifier.weight(1f),
                    minLines = 2,
                    maxLines = 5,
                    maxLength = 1000
                )
                NookButton("Send 💌") {
                    if (text.isNotBlank()) {
                        vm.sendMessage(text, mood)
                        text = ""
                        mood = ""
                    }
                }
            }
            Spacer(Modifier.height(bottomPad))
        }
    }
}

@Composable
private fun MessageItem(m: NookMessage, mine: Boolean, person: NookPerson?) {
    val p = LocalNook.current
    val name = if (mine) "You" else person?.name ?: "Someone"

    val sticker = NookStickers.byType(m.type)
    if (sticker != null) {
        val wiggle by rememberInfiniteTransition(label = "wiggle").animateFloat(
            initialValue = -8f, targetValue = 8f,
            animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "wiggleAngle"
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                sticker.emoji,
                fontSize = 44.sp,
                modifier = Modifier.graphicsLayer { rotationZ = wiggle }
            )
            Text("$name sent ${sticker.phrase}", color = p.soft, fontSize = 13.sp)
        }
        return
    }

    val shape = if (mine) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp)
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!mine) {
            CharacterAvatar(person?.character ?: "bunny", Modifier.size(36.dp), animate = false)
            Spacer(Modifier.width(8.dp))
        }
        Column(
            Modifier
                .widthIn(max = 280.dp)
                .clip(shape)
                .background(if (mine) p.mine else p.theirs)
                .border(2.dp, p.line, shape)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text("$name · ${dateTimeFormat.format(Date(m.ts))}", color = p.soft, fontSize = 11.sp)
            Text(m.text, color = p.ink, fontSize = 15.sp)
            if (m.mood.isNotEmpty()) {
                Text(
                    m.mood, fontSize = 12.sp,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.bg)
                        .padding(horizontal = 8.dp)
                )
            }
        }
        if (mine) {
            Spacer(Modifier.width(8.dp))
            CharacterAvatar(person?.character ?: "bunny", Modifier.size(36.dp), animate = false)
        }
    }
}

// ---------------------------------------------------------------------------
// Memories
// ---------------------------------------------------------------------------

private val MemoryEmojis = listOf("💖", "📸", "🍜", "🌅", "🎬", "🧸")
private val isoDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)

@Composable
private fun MemoriesTab(
    vm: NookViewModel,
    people: Map<String, NookPerson>,
    myId: String,
    memories: List<NookMemory>,
    bottomPad: Dp,
    playSong: (String, String) -> Unit
) {
    val p = LocalNook.current
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var emoji by rememberSaveable { mutableStateOf("💖") }
    var date by rememberSaveable { mutableStateOf(isoDate.format(Date())) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val photoUris = remember { mutableStateListOf<Uri>() }
    var songText by rememberSaveable { mutableStateOf("") }
    var songLink by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var viewingPhoto by remember { mutableStateOf<String?>(null) }

    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(NookViewModel.MAX_PHOTOS)
    ) { uris ->
        photoUris.clear()
        photoUris.addAll(uris.take(NookViewModel.MAX_PHOTOS))
    }

    viewingPhoto?.let { PhotoViewer(it) { viewingPhoto = null } }

    val sorted = remember(memories) {
        memories.sortedWith(compareByDescending<NookMemory> { it.date }.thenByDescending { it.ts })
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = bottomPad + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(p.card)
                    .border(2.dp, p.line, shape)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NookField(title, { title = it }, "Memory title (our first date…)", maxLength = 60)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "📅 $date", color = p.ink, fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.bg)
                            .border(2.dp, p.line, RoundedCornerShape(16.dp))
                            .clickable {
                                val cal = Calendar.getInstance()
                                runCatching { isoDate.parse(date) }.getOrNull()?.let { cal.time = it }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d -> date = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d) },
                                    cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    Row(
                        Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MemoryEmojis.forEach { e -> EmojiChip(e, emoji == e) { emoji = e } }
                    }
                }
                NookField(note, { note = it }, "What do you remember?", minLines = 2, maxLines = 6, maxLength = 600)
                // ---- pictures ----
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NookButton(if (photoUris.isEmpty()) "🖼 Add pictures" else "🖼 Change pictures") {
                        pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    if (photoUris.isNotEmpty()) {
                        Text("${photoUris.size} selected", color = p.ink, fontSize = 13.sp)
                        Text(
                            "✕ clear", color = p.soft, fontSize = 13.sp,
                            modifier = Modifier.clickable { photoUris.clear() }.padding(6.dp)
                        )
                    }
                }
                Text("Up to ${NookViewModel.MAX_PHOTOS} pictures per memory", color = p.soft, fontSize = 11.sp)

                // ---- song for the picture / album ----
                NookField(songText, { songText = it; songLink = "" }, "🎵 Song for this memory (optional)", maxLength = 100)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(onClick = {
                        val now = vm.currentSongForMemory()
                        if (now == null) {
                            vm.toast("Nothing is playing right now 🎧")
                        } else {
                            songText = now.first
                            songLink = now.second
                        }
                    }) {
                        Text("🎵 Use what’s playing", color = p.ink, fontSize = 12.sp)
                    }
                    if (songText.isNotEmpty()) {
                        Text(
                            "✕ remove song", color = p.soft, fontSize = 12.sp,
                            modifier = Modifier.clickable { songText = ""; songLink = "" }.padding(6.dp)
                        )
                    }
                }

                NookButton(if (saving) "Saving… 📸" else "Save memory 📸") {
                    if (saving) return@NookButton
                    if (title.isBlank()) {
                        vm.toast("Give it a title first 💭")
                    } else {
                        saving = true
                        vm.addMemory(
                            title, date, note, emoji,
                            photoUris.toList(), songText, songLink
                        ) { ok ->
                            saving = false
                            if (ok) {
                                title = ""
                                note = ""
                                photoUris.clear()
                                songText = ""
                                songLink = ""
                            }
                        }
                    }
                }
            }
        }

        if (sorted.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CharacterAvatar("bear", Modifier.size(80.dp))
                    Text("Your scrapbook is empty. Add your first memory! 🧸", color = p.soft, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            }
        }

        items(sorted, key = { it.id }) { m ->
            val tilt = (Math.floorMod(m.id.hashCode(), 5) - 2).toFloat()
            val author = if (m.by == myId) "you" else people[m.by]?.name ?: "someone"
            val shape = RoundedCornerShape(12.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = tilt }
                    .clip(shape)
                    .background(p.card)
                    .border(2.dp, p.line, shape)
                    .padding(12.dp)
            ) {
                Column {
                    Text(m.emoji, fontSize = 30.sp)
                    Text(m.title, color = p.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${m.date} · by $author", color = p.soft, fontSize = 12.sp)
                    if (m.note.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(m.note, color = p.ink, fontSize = 14.sp)
                    }
                    if (m.photos.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            m.photos.forEach { photo ->
                                MemoryPhoto(
                                    data = photo,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp)),
                                    onClick = {
                                        if (m.song.isNotBlank()) playSong(m.song, m.songUrl)
                                        viewingPhoto = photo
                                    }
                                )
                            }
                            // keep thumbnails the same size when there are fewer than 3
                            repeat(NookViewModel.MAX_PHOTOS - m.photos.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (m.song.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Pill(onClick = { playSong(m.song, m.songUrl) }) {
                            Text("🎵 ${m.song}", color = p.ink, fontSize = 12.sp)
                            Text(
                                "  ▶ play",
                                color = p.pink2,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val liked = myId in m.hearts
                    Pill(onClick = { vm.toggleHeart(m.id, !liked) }) {
                        Text(
                            (if (liked) "❤️" else "🤍") + if (m.hearts.isNotEmpty()) " ${m.hearts.size}" else "",
                            color = p.ink, fontSize = 13.sp
                        )
                    }
                }
                if (m.by == myId) {
                    Text(
                        "✕", color = p.ink.copy(alpha = 0.6f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clickable {
                                if (pendingDelete == m.id) {
                                    vm.deleteMemory(m.id)
                                    pendingDelete = null
                                } else {
                                    pendingDelete = m.id
                                    vm.toast("Tap ✕ again to delete")
                                }
                            }
                            .padding(4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryPhoto(data: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val p = LocalNook.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, data) {
        value = withContext(Dispatchers.Default) { NookImages.decodeBase64(data) }
    }
    val base = modifier.background(p.bg)
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = if (onClick != null) base.clickable(onClick = onClick) else base
        )
    } ?: Box(base)
}

@Composable
private fun PhotoViewer(data: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, data) {
            value = withContext(Dispatchers.Default) { NookImages.decodeBase64(data) }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            bitmap?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(16.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Playlist, dates and song playback helpers
// ---------------------------------------------------------------------------

/** Returns a function that plays a Nook song (label + link) in the app's own player. */
@Composable
private fun rememberSongPlayer(vm: NookViewModel, onPlaySong: (SongItem) -> Unit): (String, String) -> Unit {
    val scope = rememberCoroutineScope()
    val latestOnPlay by rememberUpdatedState(onPlaySong)
    return remember(vm) {
        { label: String, link: String ->
            scope.launch {
                val song = try { NookSongPlayer.resolve(label, link) } catch (_: Exception) { null }
                if (song == null) {
                    vm.toast("Couldn’t find that song 🥺")
                } else {
                    vm.toast("▶ $label")
                    latestOnPlay(song)
                }
            }
            Unit
        }
    }
}

@Composable
private fun PlaylistTab(
    vm: NookViewModel,
    people: Map<String, NookPerson>,
    myId: String,
    songs: List<NookSong>,
    bottomPad: Dp,
    playSong: (String, String) -> Unit
) {
    val p = LocalNook.current
    var typed by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = bottomPad + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            val shape = RoundedCornerShape(20.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(p.card)
                    .border(2.dp, p.line, shape)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Songs we love together 💞", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                NookButton("🎵 Add what I’m playing") { vm.addPlaylistSongFromPlayer() }
                NookField(typed, { typed = it }, "Or type a song name…", maxLength = 100)
                NookButton("➕ Add this song") {
                    if (typed.isBlank()) {
                        vm.toast("Type a song name first 🎶")
                    } else {
                        vm.addPlaylistSong(typed, "")
                        typed = ""
                    }
                }
            }
        }

        if (songs.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CharacterAvatar("bunny", Modifier.size(80.dp))
                    Text("No songs yet. Add the first one! 🎶", color = p.soft, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            }
        }

        items(songs, key = { it.id }) { s ->
            val who = if (s.by == myId) "you" else people[s.by]?.name ?: "someone"
            val shape = RoundedCornerShape(16.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(p.card)
                    .border(2.dp, p.line, shape)
                    .clickable { playSong(s.song, s.songUrl) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("▶", color = p.pink2, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.song, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("added by $who", color = p.soft, fontSize = 12.sp)
                }
                if (s.by == myId) {
                    Text(
                        "✕", color = p.ink.copy(alpha = 0.6f),
                        modifier = Modifier
                            .clickable {
                                if (pendingDelete == s.id) {
                                    vm.deletePlaylistSong(s.id)
                                    pendingDelete = null
                                } else {
                                    pendingDelete = s.id
                                    vm.toast("Tap ✕ again to remove")
                                }
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

private fun dayDiff(from: Long, to: Long): Int = Math.round((to - from) / 86_400_000.0).toInt()

private fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** "Day N together" and "N days until we meet" chips, shared by both of you. */
@Composable
private fun TogetherRow(info: NookRoomInfo, onPick: (field: String, date: String) -> Unit) {
    val p = LocalNook.current
    val context = LocalContext.current
    val today = remember { startOfToday() }

    fun pick(field: String, current: String) {
        val cal = Calendar.getInstance()
        runCatching { isoDate.parse(current) }.getOrNull()?.let { cal.time = it }
        DatePickerDialog(
            context,
            { _, y, m, d -> onPick(field, String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)) },
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val sinceMillis = runCatching { isoDate.parse(info.since)?.time }.getOrNull()
    val meetMillis = runCatching { isoDate.parse(info.meet)?.time }.getOrNull()
    val daysTogether = sinceMillis?.let { dayDiff(it, today).coerceAtLeast(0) }
    val daysToMeet = meetMillis?.let { dayDiff(today, it) }

    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Pill(onClick = { pick("since", info.since) }) {
            Text(
                if (daysTogether == null) "💞 Set our anniversary" else "💞 $daysTogether days together",
                color = p.ink, fontSize = 12.sp
            )
        }
        Pill(onClick = { pick("meet", info.meet) }) {
            Text(
                when {
                    daysToMeet == null || daysToMeet < 0 -> "🗓 Set next meet-up"
                    daysToMeet == 0 -> "🗓 We meet today!! 🎉"
                    daysToMeet == 1 -> "🗓 1 day until we meet 🥹"
                    else -> "🗓 $daysToMeet days until we meet 🥹"
                },
                color = p.ink, fontSize = 12.sp
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Profile dialog
// ---------------------------------------------------------------------------

@Composable
private fun SetupDialog(
    initialName: String,
    initialCharacter: String,
    roomCode: String,
    canDismiss: Boolean,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onLeaveRoom: () -> Unit
) {
    val p = LocalNook.current
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialName) }
    var character by remember { mutableStateOf(initialCharacter) }
    var confirmLeave by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = canDismiss, dismissOnClickOutside = canDismiss)
    ) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier
                .clip(shape)
                .background(p.card)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Hi, cutie! 🌷", color = p.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "What should your love call you, and who are you today?",
                color = p.soft, fontSize = 14.sp, textAlign = TextAlign.Center
            )
            NookField(name, { name = it }, "Your name or nickname", maxLength = 20)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NookCharacterKinds.forEach { kind ->
                    val selected = character == kind
                    val boxShape = RoundedCornerShape(20.dp)
                    Box(
                        Modifier
                            .graphicsLayer { scaleX = if (selected) 1.1f else 1f; scaleY = if (selected) 1.1f else 1f }
                            .clip(boxShape)
                            .background(if (selected) p.mine else p.bg)
                            .border(3.dp, if (selected) p.pink2 else p.line, boxShape)
                            .clickable { character = kind }
                            .padding(6.dp)
                    ) {
                        CharacterAvatar(kind, Modifier.size(60.dp), animate = false)
                    }
                }
            }
            NookButton("Let’s go 💖") {
                if (name.isNotBlank()) onSave(name, character)
            }

            Text(
                "Room code: $roomCode  ·  copy",
                color = p.soft, fontSize = 12.sp,
                modifier = Modifier
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Nook code", roomCode))
                    }
                    .padding(4.dp)
            )
            Text(
                if (confirmLeave) "Tap again to leave this room" else "Switch room",
                color = p.soft, fontSize = 12.sp,
                modifier = Modifier
                    .clickable { if (confirmLeave) onLeaveRoom() else confirmLeave = true }
                    .padding(4.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Customize: themes and background picture (saved on this phone only)
// ---------------------------------------------------------------------------

@Composable
private fun CustomizeDialog(vm: NookViewModel, onDismiss: () -> Unit) {
    val p = LocalNook.current
    val themeId by vm.themeId.collectAsStateWithLifecycle()
    val darkMode by vm.darkMode.collectAsStateWithLifecycle()
    val bgPath by vm.background.collectAsStateWithLifecycle()
    val bgDim by vm.bgDim.collectAsStateWithLifecycle()
    val pickBackground = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) vm.setBackground(uri) }

    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier
                .clip(shape)
                .background(p.card)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Make it yours 🎨", color = p.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("These choices are only on your phone.", color = p.soft, fontSize = 12.sp)

            Text("Theme", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NookThemes.all.forEach { def ->
                    ThemeSwatch(def, selected = def.id == themeId) { vm.setTheme(def.id) }
                }
            }

            Text("Light or dark", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to "🌗 Auto", "light" to "☀️ Light", "dark" to "🌙 Dark").forEach { (key, label) ->
                    val chipShape = RoundedCornerShape(14.dp)
                    Text(
                        label,
                        color = if (darkMode == key) Color.White else p.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(chipShape)
                            .background(if (darkMode == key) p.pink2 else p.bg)
                            .border(2.dp, if (darkMode == key) p.pink2 else p.line, chipShape)
                            .clickable { vm.setDarkMode(key) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Text("Background picture", color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NookButton(if (bgPath == null) "🖼 Choose picture" else "🖼 Change") {
                    pickBackground.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (bgPath != null) {
                    NookButton("✕ Remove", background = p.soft) { vm.clearBackground() }
                }
            }
            if (bgPath != null) {
                Text("Cover (higher = easier to read)", color = p.soft, fontSize = 12.sp)
                Slider(
                    value = bgDim,
                    onValueChange = { vm.setBackgroundDim(it) },
                    valueRange = 0.15f..0.9f,
                    colors = SliderDefaults.colors(
                        thumbColor = p.pink2,
                        activeTrackColor = p.pink2,
                        inactiveTrackColor = p.line
                    )
                )
            }

            NookButton("Done 💖", onClick = onDismiss)
        }
    }
}

@Composable
private fun ThemeSwatch(def: NookThemeDef, selected: Boolean, onClick: () -> Unit) {
    val p = LocalNook.current
    val pal = def.light
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(pal.bg2, pal.pink2)))
                .border(if (selected) 3.dp else 1.dp, if (selected) p.pink2 else p.line, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(def.emoji, fontSize = 22.sp)
        }
        Text(def.label, color = p.ink, fontSize = 11.sp, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------
// Small shared pieces
// ---------------------------------------------------------------------------

@Composable
internal fun NookField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    maxLines: Int = 1,
    maxLength: Int = Int.MAX_VALUE
) {
    val p = LocalNook.current
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value = value,
        onValueChange = { if (it.length <= maxLength) onValueChange(it) },
        textStyle = TextStyle(color = p.ink, fontSize = 15.sp),
        cursorBrush = SolidColor(p.pink2),
        minLines = minLines,
        maxLines = maxLines,
        modifier = modifier,
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(p.bg)
                    .border(2.dp, p.line, shape)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                if (value.isEmpty()) Text(placeholder, color = p.soft, fontSize = 15.sp)
                inner()
            }
        }
    )
}

@Composable
internal fun NookButton(label: String, background: Color = LocalNook.current.pink2, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun TabButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalNook.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) p.pink else p.card)
            .border(2.dp, if (selected) p.pink else p.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Color.White else p.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun EmojiChip(emoji: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalNook.current
    val shape = RoundedCornerShape(14.dp)
    Text(
        emoji, fontSize = 17.sp,
        modifier = Modifier
            .graphicsLayer { scaleX = if (selected) 1.1f else 1f; scaleY = if (selected) 1.1f else 1f }
            .clip(shape)
            .background(if (selected) p.mine else p.bg)
            .border(2.dp, if (selected) p.pink2 else p.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

@Composable
internal fun Pill(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val p = LocalNook.current
    val shape = RoundedCornerShape(16.dp)
    var mod = Modifier
        .clip(shape)
        .background(p.card)
        .border(2.dp, p.line, shape)
    if (onClick != null) mod = mod.clickable(onClick = onClick)
    Row(mod.padding(horizontal = 12.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
private fun ToastHost(toasts: Flow<String>, bottomPad: Dp) {
    val p = LocalNook.current
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toasts) {
        toasts.collect {
            message = it
            delay(2500)
            if (message == it) message = null
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        message?.let {
            Text(
                it, color = p.bg, fontSize = 14.sp,
                modifier = Modifier
                    .padding(bottom = bottomPad + 90.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(p.ink)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
