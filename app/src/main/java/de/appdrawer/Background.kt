package de.appdrawer

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import java.io.File

/**
 * Background image that the app blurs itself. Samsung does not grant cross-window
 * blur to third-party apps, so the system blur cannot be relied on.
 *
 * Source order: image picked by the user > system wallpaper (needs all-files access
 * since Android 13) > none (window then shows the wallpaper unblurred).
 */
object Background {
    // Blurred anyway, so a small bitmap is enough and keeps blurring cheap
    private const val MAX_SIDE = 720

    private fun file(ctx: Context) = File(ctx.filesDir, "background.png")

    fun canReadWallpaper(): Boolean = Environment.isExternalStorageManager()

    /** Blocking; call off the main thread. */
    fun load(ctx: Context): Bitmap? {
        val f = file(ctx)
        if (f.exists()) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)).shrink()
        if (!canReadWallpaper()) return null
        return try {
            WallpaperManager.getInstance(ctx).drawable?.let { d ->
                val w = d.intrinsicWidth.coerceAtLeast(1)
                val h = d.intrinsicHeight.coerceAtLeast(1)
                val s = minOf(1f, MAX_SIDE.toFloat() / maxOf(w, h))
                d.toBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1))
            }
        } catch (e: SecurityException) {
            null
        }
    }

    /** Copies a picked image into app storage, downscaled. Blocking. */
    fun savePicked(ctx: Context, uri: Uri) {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, _, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }.shrink()
        file(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun clearPicked(ctx: Context) { file(ctx).delete() }

    fun hasPicked(ctx: Context) = file(ctx).exists()

    private fun Bitmap.shrink(): Bitmap {
        val s = MAX_SIDE.toFloat() / maxOf(width, height)
        val b = if (s >= 1f) this else scale((width * s).toInt(), (height * s).toInt())
        // Hardware bitmaps cannot be drawn into software layers used by blur on some paths
        return if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
    }
}
