package com.codetrio.spatialflow.util

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.collection.LruCache
import com.codetrio.spatialflow.data.innertube.SearchFilter
import com.codetrio.spatialflow.data.innertube.SearchItem
import com.codetrio.spatialflow.data.innertube.YouTubeMusic
import com.codetrio.spatialflow.data.repository.CreateShareRequest
import com.codetrio.spatialflow.data.repository.SharedSongRepository
import com.codetrio.spatialflow.domain.error.onFailure
import com.codetrio.spatialflow.domain.error.onSuccess
import com.codetrio.spatialflow.model.SongItem
import com.codetrio.spatialflow.nook.NookLinks
import com.codetrio.spatialflow.ui.SnackbarController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates sharing a SongItem via the Cloudflare Worker API
 * and presenting the native Android share sheet.
 */
object SongShareHelper {

    private const val TAG = "SongShareHelper"
    private val repository = SharedSongRepository()
    private val shareUrlCache = LruCache<String, String>(64)
    private val appShareScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    fun shareSong(
        context: Context,
        song: SongItem?,
        coroutineScope: CoroutineScope = appShareScope
    ) {
        if (song == null) {
            SnackbarController.showMessage("No song currently selected to share")
            return
        }

        SnackbarController.showMessage("Creating share link...")

        coroutineScope.launch {
            shareSongDirect(context, song)
        }
    }

    suspend fun shareSongDirect(context: Context, song: SongItem) {
        launchShareSheet(context, song, getOrGenerateShareUrl(song))
    }

    private suspend fun resolveProviderInfo(song: SongItem): Pair<String, String> {
        val existingVideoId = song.videoId
            ?: song.contentUri.takeIf { it.scheme == "innertube" }?.host

        if (!existingVideoId.isNullOrBlank()) {
            return "youtube" to existingVideoId
        }

        // If local song or song without videoId, find matching YouTube stream so recipients can play it
        try {
            val query = "${song.title} ${song.artist}".trim()
            if (query.isNotBlank()) {
                val searchResult = YouTubeMusic.search(query, SearchFilter.SONGS).getOrNull()
                    ?: YouTubeMusic.search(query).getOrNull()

                val matchedVideoId = searchResult?.items
                    ?.filterIsInstance<SearchItem.Song>()?.firstOrNull()?.song?.videoId
                    ?: searchResult?.items?.filterIsInstance<SearchItem.TopResult>()?.firstOrNull()?.song?.videoId

                if (!matchedVideoId.isNullOrBlank()) {
                    return "youtube" to matchedVideoId
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error resolving YouTube provider for share", e)
        }

        // Fallback to spatialflow internal ID
        return "spatialflow" to song.id.toString()
    }

    /** Which kind of link the share sheet hands out. */
    enum class LinkType { YOUTUBE_MUSIC, NOOK }

    @Volatile
    var linkType: LinkType = LinkType.NOOK

    private fun buildLink(type: LinkType, song: SongItem, videoId: String?): String {
        if (videoId.isNullOrBlank()) return "${song.title} - ${song.artist}"
        return when (type) {
            LinkType.YOUTUBE_MUSIC -> NookLinks.youtubeMusic(videoId)
            LinkType.NOOK -> NookLinks.song(videoId, song.title, song.artist)
        }
    }

    /** Link for the currently selected [linkType], using the song's own video id (no lookup). */
    fun getFallbackShareUrl(song: SongItem?): String {
        if (song == null) return NookLinks.youtubeMusic("")
        val id = song.videoId ?: song.contentUri.takeIf { it.scheme == "innertube" }?.host
        return buildLink(linkType, song, id)
    }

    /** Link for the selected [linkType]. Local songs are matched to a YouTube song first. */
    suspend fun getOrGenerateShareUrl(song: SongItem): String {
        val type = linkType
        val cacheKey = "${type.name}_${song.id}_${song.videoId ?: ""}"
        shareUrlCache[cacheKey]?.let { return it }
        val id = try {
            withContext(Dispatchers.IO) {
                resolveProviderInfo(song).takeIf { it.first == "youtube" }?.second
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve a YouTube id for sharing", e)
            null
        }
        val url = buildLink(type, song, id)
        shareUrlCache.put(cacheKey, url)
        return url
    }

    private fun shareText(song: SongItem, url: String): String {
        val head = "🎵 ${song.title} - ${song.artist}"
        val isNook = url.startsWith("${NookLinks.SCHEME}://") ||
            (NookLinks.WEB_BASE.isNotBlank() && url.startsWith(NookLinks.WEB_BASE))
        if (!isNook) return if (url.startsWith("http")) "$head\n$url" else head
        val yt = NookLinks.extractVideoId(url)?.let { NookLinks.youtubeMusic(it) }
        return buildString {
            append(head).append("\nOpen in Our Little Nook:\n").append(url)
            if (yt != null) append("\n\nOr on YouTube Music:\n").append(yt)
        }
    }

    fun shareToInstagramStory(context: Context, imageUri: android.net.Uri, shareUrl: String) {
        try {
            val intent = Intent("com.instagram.share.ADD_TO_STORY").apply {
                setDataAndType(imageUri, "image/png")
                putExtra("interactive_asset_uri", imageUri)
                putExtra("content_url", shareUrl)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                // Fallback to generic image share if Instagram app is not installed
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, imageUri)
                    putExtra(Intent.EXTRA_TEXT, shareUrl)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Song Story").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error launching Instagram story", e)
            SnackbarController.showMessage("Instagram is not installed")
        }
    }

    fun shareStoryImage(context: Context, imageUri: android.net.Uri, song: SongItem?, shareUrl: String) {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                putExtra(Intent.EXTRA_SUBJECT, "${song?.title} - ${song?.artist}")
                putExtra(Intent.EXTRA_TEXT, if (song != null) shareText(song, shareUrl) else shareUrl)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Song Story").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Log.e(TAG, "Error sharing story image", e)
            SnackbarController.showMessage("Could not share image")
        }
    }

    fun copyShareLink(context: Context, shareUrl: String) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            val clip = android.content.ClipData.newPlainText("SpatialFlow Song Link", shareUrl)
            clipboard?.setPrimaryClip(clip)
            SnackbarController.showMessage("Link copied to clipboard")
        } catch (e: Exception) {
            Log.e(TAG, "Error copying link", e)
        }
    }

    fun shareLink(context: Context, song: SongItem, shareUrl: String) {
        launchShareSheet(context, song, shareUrl)
    }

    private fun launchShareSheet(context: Context, song: SongItem, shareUrl: String) {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "${song.title} - ${song.artist}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    shareText(song, shareUrl)
                )
            }
            val chooser = Intent.createChooser(shareIntent, "Share Song").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Log.e(TAG, "Error launching share sheet", e)
            SnackbarController.showMessage("Could not open share dialog")
        }
    }
}
