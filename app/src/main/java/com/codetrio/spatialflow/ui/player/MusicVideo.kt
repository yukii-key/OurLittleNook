package com.codetrio.spatialflow.ui.player

import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.codetrio.spatialflow.data.innertube.NewPipeStreamExtractor
import com.codetrio.spatialflow.model.SongItem
import com.codetrio.spatialflow.viewmodel.PlayerSharedViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import kotlin.math.abs

/** Whether the player is in "Video" mode (true) or normal "Song" mode (false). */
object MusicVideoState {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    fun set(on: Boolean) {
        _enabled.value = on
    }

    /** True while the video is shown full screen (landscape). */
    private val _fullscreen = MutableStateFlow(false)
    val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()
    fun setFullscreen(on: Boolean) {
        _fullscreen.value = on
    }
}

private object MusicVideoNet {
    val dataSourceFactory: OkHttpDataSource.Factory by lazy {
        val client = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val request = chain.request()
                val profiled = com.codetrio.spatialflow.util.StreamClientUtils
                    .applyRequestProfile(request.newBuilder(), request).build()
                var response = chain.proceed(profiled)
                if (request.url.host.contains("googlevideo.com") && response.code == 403) {
                    response.close()
                    val retry = request.newBuilder()
                        .header("User-Agent", com.codetrio.spatialflow.util.StreamClientUtils.USER_AGENT_ANDROID_VR)
                        .removeHeader("Origin")
                        .removeHeader("Referer")
                        .build()
                    response = chain.proceed(retry)
                }
                response
            }
            .build()
        OkHttpDataSource.Factory(client)
    }
}

/**
 * Shows the song's video on top of the album art. The video is played silently (no audio track)
 * and kept in step with the app's normal audio player, so all sound effects still apply.
 * Draws nothing until the first video frame is ready, so the album art stays visible meanwhile.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun MusicVideoLayer(
    viewModel: PlayerSharedViewModel,
    song: SongItem,
    modifier: Modifier = Modifier,
    showFullscreenButton: Boolean = true
) {
    val context = LocalContext.current
    val videoId = song.videoId
    var videoUrl by remember(videoId) { mutableStateOf<String?>(null) }
    var failed by remember(videoId) { mutableStateOf(false) }
    var ready by remember(videoId) { mutableStateOf(false) }

    LaunchedEffect(videoId) {
        if (videoId.isNullOrBlank()) {
            failed = true
            return@LaunchedEffect
        }
        val url = NewPipeStreamExtractor.getVideoOnlyUrl(videoId)
        if (url == null) failed = true else videoUrl = url
    }
    LaunchedEffect(failed) {
        if (failed) Toast.makeText(context, "No video available for this song", Toast.LENGTH_SHORT).show()
    }

    val url = videoUrl ?: return

    val exo = remember(url) {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(MusicVideoNet.dataSourceFactory))
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                volume = 0f
                repeatMode = Player.REPEAT_MODE_OFF
                setMediaItem(MediaItem.fromUri(url))
                prepare()
            }
    }

    DisposableEffect(exo) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                ready = true
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                failed = true
                videoUrl = null
            }
        }
        exo.addListener(listener)
        onDispose {
            exo.removeListener(listener)
            exo.release()
        }
    }

    // Keep the silent video in step with the real audio player.
    LaunchedEffect(exo) {
        var seeded = false
        while (isActive) {
            val master = runCatching { viewModel.audioService?.player }.getOrNull()
            if (master != null) {
                val target = master.currentPosition
                val speed = master.playbackParameters.speed
                if (exo.playbackParameters.speed != speed) {
                    exo.playbackParameters = PlaybackParameters(speed)
                }
                if (exo.playbackState == Player.STATE_READY) {
                    val drift = abs(exo.currentPosition - target)
                    val limit = if (master.isPlaying) 700L else 250L
                    if (!seeded || drift > limit) {
                        exo.seekTo(target)
                        seeded = true
                    }
                }
                exo.playWhenReady = master.isPlaying
            }
            delay(400)
        }
    }

    val fade by animateFloatAsState(
        targetValue = if (ready) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "musicVideoFade"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer { alpha = fade }
            .background(Color.Black)
    ) {
        ContentFrame(
            player = exo,
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
            contentScale = ContentScale.Fit,
            keepContentOnReset = false,
            shutter = {},
            modifier = Modifier.fillMaxSize()
        )
        if (showFullscreenButton) {
            IconButton(
                onClick = { MusicVideoState.setFullscreen(true) },
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            ) {
                Icon(Icons.Rounded.Fullscreen, contentDescription = "Full screen", tint = Color.White)
            }
        }
    }
}

private fun android.content.Context.findActivity(): Activity? {
    var c: android.content.Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * The music video full screen: rotates to landscape, shows the video big on black, and gives you
 * play/pause, a seek bar and a close button (tap the picture to show or hide them).
 * It reuses [MusicVideoLayer], so the video stays in step with the normal audio player.
 */
@Composable
fun MusicVideoFullscreen(
    viewModel: PlayerSharedViewModel,
    song: SongItem,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val previous = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = previous }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { w ->
                WindowCompat.setDecorFitsSystemWindows(w, false)
                WindowInsetsControllerCompat(w, view).apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }

        val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
        val position by viewModel.currentPosition.collectAsStateWithLifecycle()
        val duration by viewModel.duration.collectAsStateWithLifecycle()
        var controls by remember { mutableStateOf(true) }
        var dragging by remember { mutableStateOf<Float?>(null) }
        LaunchedEffect(controls, dragging) {
            if (controls && dragging == null) {
                delay(3500)
                controls = false
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    controls = !controls
                }
        ) {
            MusicVideoLayer(viewModel, song, Modifier.fillMaxSize(), showFullscreenButton = false)

            if (controls) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(song.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (isPlaying) viewModel.pauseAudio() else viewModel.playAudio() }) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White
                        )
                    }
                    Slider(
                        value = dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                        onValueChange = { dragging = it },
                        onValueChangeFinished = {
                            dragging?.let { viewModel.seekTo((it * duration).toInt()) }
                            dragging = null
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
