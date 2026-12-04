package dev.konzumik.moeclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache

/**
 * Decoded digits of a theme. Animated GIFs are sampled on a 100 ms grid — the step of the widget's ViewFlipper —
 * and identical neighbouring samples are merged into one longer frame.
 */
object Digits {
    const val STEP_MS = 100

    class Frame(val bitmap: Bitmap, val ms: Int)

    class Theme(val name: String, val digits: List<List<Frame>>) {
        val animated = digits.any { it.size > 1 }
        val height = digits.maxOf { d -> d.maxOf { it.bitmap.height } }
        internal val scaled = HashMap<String, Bitmap>()
    }

    private val cache = object : LruCache<String, Theme>(24 shl 20) {
        override fun sizeOf(key: String, value: Theme) = value.digits.sumOf { d -> d.sumOf { it.bitmap.byteCount } }
    }

    /** Null until the theme is downloaded. [animate] false: first frames only (the theme picker's previews). */
    fun load(context: Context, name: String, animate: Boolean = true): Theme? {
        val key = "$name/$animate"
        cache.get(key)?.let { return it }
        if (!Themes.isReady(context, name)) return null
        val digits = (0..9).map { d ->
            val bytes = runCatching { Themes.file(context, name, d).readBytes() }.getOrNull() ?: return null
            decode(bytes, animate) ?: return null
        }
        return Theme(name, digits).also { cache.put(key, it) }
    }

    private fun decode(bytes: ByteArray, animate: Boolean): List<Frame>? {
        val first = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val gif = bytes.size > 6 && String(bytes, 0, 3, Charsets.US_ASCII) == "GIF"
        if (!animate || !gif) return listOf(Frame(first, 0))
        // Movie is deprecated but is still the only public API that renders a GIF at a chosen time.
        @Suppress("DEPRECATION")
        val movie = Movie.decodeByteArray(bytes, 0, bytes.size) ?: return listOf(Frame(first, 0))
        val total = movie.duration()
        if (total <= 0 || movie.width() <= 0 || movie.height() <= 0) return listOf(Frame(first, 0))
        val frames = ArrayList<Frame>()
        var t = 0
        while (t < total) {
            val b = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
            // mid-step: Movie switches frames at the end of a boundary, sampling at t itself lags one step
            movie.setTime(minOf(t + STEP_MS / 2, total - 1))
            movie.draw(Canvas(b), 0f, 0f)
            val last = frames.lastOrNull()
            if (last != null && last.bitmap.sameAs(b)) {
                frames[frames.lastIndex] = Frame(last.bitmap, last.ms + STEP_MS)
                b.recycle()
            } else {
                frames += Frame(b, STEP_MS)
            }
            t += STEP_MS
        }
        return if (frames.size == 1) listOf(Frame(frames[0].bitmap, 0)) else frames
    }

    /** What the widget shows for one time: frames per position, plus the colon. */
    class WidgetFrames(val positions: List<List<Frame>>, val colon: Bitmap)

    private const val TARGET_HEIGHT = 300
    /** RemoteViews sends every distinct Bitmap; this keeps one update well inside what launchers accept. */
    private const val BUDGET_BYTES = 10L shl 20

    /**
     * Frames for the digits of [time] ("HHmm"): upscaled by a whole factor without smoothing, so pixel art stays
     * sharp (the ImageView only scales down). If the animation is too heavy, the factor goes down first, then
     * every other frame is dropped.
     */
    fun forWidget(theme: Theme, time: String): WidgetFrames = synchronized(theme) {
        val used = time.map { it - '0' }.distinct()
        fun bytes(scale: Int, stride: Int) = used.sumOf { d ->
            theme.digits[d].withIndex().filter { it.index % stride == 0 }
                .sumOf { 4L * it.value.bitmap.width * scale * it.value.bitmap.height * scale }
        }
        var scale = maxOf(1, TARGET_HEIGHT / theme.height)
        var stride = 1
        while (bytes(scale, stride) > BUDGET_BYTES) {
            if (scale > 1) scale-- else if (stride < 64) stride *= 2 else break
        }
        val positions = time.map { c ->
            val d = c - '0'
            theme.digits[d].chunked(stride).mapIndexed { i, group ->
                val bitmap = theme.scaled.getOrPut("$d/${i * stride}/$scale") {
                    val src = group[0].bitmap
                    if (scale == 1) src else Bitmap.createScaledBitmap(src, src.width * scale, src.height * scale, false)
                }
                Frame(bitmap, group.sumOf { it.ms })
            }
        }
        val colon = theme.scaled.getOrPut("colon/$scale") { colon(theme.height * scale, scale) }
        // keep only what this minute shows: the next minute usually reuses most of it, the rest is garbage
        val keep = positions.flatten().map { it.bitmap }.toSet() + colon
        theme.scaled.values.retainAll { it in keep }
        WidgetFrames(positions, colon)
    }

    /** Pixel colon: white squares with a dark rim, readable over any wallpaper. */
    fun colon(height: Int, scale: Int): Bitmap {
        val dot = maxOf(2, Math.round(height * 0.11f))
        val pad = 2 * scale
        val b = Bitmap.createBitmap(dot * 2 + pad * 2, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val shade = Paint().apply { color = Color.argb(170, 0, 0, 0) }
        val white = Paint().apply { color = Color.WHITE }
        val l = dot / 2 + pad
        for (y in listOf(Math.round(height * 0.33f), Math.round(height * 0.62f))) {
            c.drawRect(Rect(l - pad, y - pad, l + dot + pad, y + dot + pad), shade)
            c.drawRect(Rect(l, y, l + dot, y + dot), white)
        }
        return b
    }
}
