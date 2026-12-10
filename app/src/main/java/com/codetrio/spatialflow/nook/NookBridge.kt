package com.codetrio.spatialflow.nook

import android.content.Context
import android.widget.Toast

/**
 * Lets other parts of the app (like the player's options menu) talk to the Nook
 * without knowing about its screens.
 */
object NookBridge {
    @Volatile
    var viewModel: NookViewModel? = null

    /** "Send to our Nook": puts the song that is playing into Our Playlist. */
    fun addCurrentSong(context: Context) {
        val message = viewModel?.addCurrentSongToPlaylist() ?: "Open the Nook tab first 💌"
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}

/** The one-tap stickers you can send in the chat. */
object NookStickers {
    class Sticker(val type: String, val emoji: String, val chip: String, val phrase: String)

    val all = listOf(
        Sticker("hug", "🤗", "🤗 hug", "a hug"),
        Sticker("kiss", "💋", "💋 kiss", "a kiss"),
        Sticker("goodmorning", "☀️", "☀️ morning", "a good morning"),
        Sticker("goodnight", "🌙", "🌙 goodnight", "a good night"),
        Sticker("miss", "🥺", "🥺 miss you", "a “miss you”")
    )

    fun byType(type: String): Sticker? = all.firstOrNull { it.type == type }
}
