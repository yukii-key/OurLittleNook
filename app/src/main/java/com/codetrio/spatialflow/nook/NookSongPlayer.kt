package com.codetrio.spatialflow.nook

import com.codetrio.spatialflow.data.innertube.SearchFilter
import com.codetrio.spatialflow.data.innertube.SearchItem
import com.codetrio.spatialflow.data.innertube.YouTubeMusic
import com.codetrio.spatialflow.data.innertube.toSongItem
import com.codetrio.spatialflow.model.SongItem

/**
 * Turns a song saved in the Nook (a "Title – Artist" label plus an optional YouTube Music link)
 * into something the app's player can play.
 */
object NookSongPlayer {

    private val idRegex = Regex("[?&]v=([A-Za-z0-9_-]{11})")

    suspend fun resolve(label: String, link: String): SongItem? {
        val id = idRegex.find(link)?.groupValues?.getOrNull(1)
        if (id != null) {
            val parts = label.split(" – ", limit = 2)
            val title = parts.firstOrNull()?.trim().orEmpty().ifEmpty { label }
            val artist = parts.getOrNull(1)?.trim()
            return SongItem.createOnlineSong(
                videoId = id,
                title = title,
                artist = artist,
                streamUrl = null,
                durationMs = 0L,
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
            )
        }
        // A song typed by hand: look it up on YouTube Music and use the first match.
        val result = YouTubeMusic.search(label, SearchFilter.SONGS).getOrNull() ?: return null
        val found = result.items.firstNotNullOfOrNull { (it as? SearchItem.Song)?.song } ?: return null
        return found.toSongItem()
    }
}
