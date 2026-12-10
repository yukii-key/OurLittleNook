package com.codetrio.spatialflow.nook

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

/**
 * Turns a picked photo into a small Base64 JPEG that fits inside a Firestore document
 * (limit 1 MB per document, up to 3 photos per memory), so no Firebase Storage / paid plan is needed.
 */
object NookImages {

    private const val MAX_SIDE = 800
    private const val MAX_BYTES = 150_000 // per photo, before Base64 (adds ~33%)

    /** Returns the Base64 text, or null if the picture couldn't be read. Call off the main thread. */
    fun toBase64Jpeg(resolver: ContentResolver, uri: Uri): String? = try {
        val bitmap = decode(resolver, uri) ?: return null
        val oriented = rotate(bitmap, readRotation(resolver, uri))
        val bytes = compress(oriented)
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Throwable) {
        null
    }

    /** Saves a picked picture (shrunk, upright) as a JPEG file for use as a background. Off the main thread. */
    fun saveJpeg(resolver: ContentResolver, uri: Uri, out: java.io.File, maxSide: Int = 1600): Boolean = try {
        val bitmap = decode(resolver, uri, maxSide) ?: return false
        val oriented = rotate(bitmap, readRotation(resolver, uri))
        out.outputStream().use { oriented.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    } catch (_: Throwable) {
        false
    }

    fun decodeBase64(data: String): Bitmap? = try {
        val bytes = Base64.decode(data, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Throwable) {
        null
    }

    private fun decode(resolver: ContentResolver, uri: Uri, maxSide: Int = MAX_SIDE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= maxSide) return decoded
        val scale = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true
        )
    }

    private fun readRotation(resolver: ContentResolver, uri: Uri): Int = try {
        resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (_: Throwable) {
        0
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    /** Lowers JPEG quality until the picture is small enough. */
    private fun compress(bitmap: Bitmap): ByteArray {
        var quality = 85
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 10
        } while (bytes.size > MAX_BYTES && quality >= 25)
        return bytes
    }
}
