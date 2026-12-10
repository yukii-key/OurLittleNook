package com.codetrio.spatialflow.nook

import com.codetrio.spatialflow.viewmodel.PlayerSharedViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Watches the music player and tells the Nook what's playing, so your person can see it.
 * This is what the web version could not do: the app itself plays the music, so it knows.
 */
object NowPlayingSync {

    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope, nook: NookViewModel, player: PlayerSharedViewModel) {
        scope.launch {
            combine(player.currentSong, player.isPlaying) { song, playing -> song to playing }
                .distinctUntilChanged()
                // Skipping through tracks quickly only posts the song you land on.
                .debounce(1500)
                .collect { (song, playing) ->
                    nook.publishNowPlaying(
                        title = song?.title,
                        artist = song?.artist,
                        videoId = song?.videoId,
                        playing = playing
                    )
                }
        }
    }
}
