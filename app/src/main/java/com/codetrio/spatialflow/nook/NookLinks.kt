package com.codetrio.spatialflow.nook

import android.net.Uri
import com.codetrio.spatialflow.model.SongItem

/**
 * "Our Little Nook" song links.
 *
 *  - Without a web page:   ourlittlenook://song/VIDEOID?t=Title&a=Artist   (opens the app directly)
 *  - With a web page:      WEB_BASE/?v=VIDEOID&t=Title&a=Artist            (tappable in every chat app,
 *                          the page hands over to the app, or to YouTube Music if the app is missing)
 *
 * To use the web page, host share-page/index.html (see NOOK_SETUP.md) and put its address in WEB_BASE.
 */
object NookLinks {
    const val SCHEME = "ourlittlenook"

    /** e.g. "https://yourname.github.io/ourlittlenook/". Leave empty to use ourlittlenook:// links. */
    const val WEB_BASE = ""

    data class SongLink(val videoId: String, val title: String, val artist: String)

    private val ID_REGEX = Regex("[A-Za-z0-9_-]{6,20}")

    fun song(videoId: String, title: String, artist: String): String {
        val t = Uri.encode(title.take(80))
        val a = Uri.encode(artist.take(80))
        return if (WEB_BASE.isNotBlank()) {
            "${WEB_BASE.trimEnd('/')}/?v=$videoId&t=$t&a=$a"
        } else {
            "$SCHEME://song/$videoId?t=$t&a=$a"
        }
    }

    fun youtubeMusic(videoId: String) = "https://music.youtube.com/watch?v=$videoId"

    fun parse(uri: Uri?): SongLink? {
        if (uri == null || uri.scheme?.lowercase() != SCHEME || uri.host != "song") return null
        val id = uri.pathSegments.firstOrNull()?.takeIf { ID_REGEX.matches(it) } ?: return null
        return SongLink(id, uri.getQueryParameter("t").orEmpty(), uri.getQueryParameter("a").orEmpty())
    }

    /** Finds the video id inside any of our links or a YouTube link. */
    fun extractVideoId(url: String): String? =
        Regex("[?&]v=([A-Za-z0-9_-]{6,20})").find(url)?.groupValues?.get(1)
            ?: Regex("song/([A-Za-z0-9_-]{6,20})").find(url)?.groupValues?.get(1)

    fun toSong(link: SongLink): SongItem = SongItem.createOnlineSong(
        videoId = link.videoId,
        title = link.title.ifBlank { "Shared song" },
        artist = link.artist.ifBlank { null },
        streamUrl = null,
        durationMs = 0L,
        thumbnailUrl = "https://i.ytimg.com/vi/${link.videoId}/hqdefault.jpg"
    )
}
