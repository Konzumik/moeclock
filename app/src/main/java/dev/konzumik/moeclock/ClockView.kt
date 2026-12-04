package dev.konzumik.moeclock

import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale

/** "HHmm" now, in the phone's 12/24-hour setting, updated at the start of every minute. */
@Composable
fun rememberTime(): String {
    val context = LocalContext.current
    fun now() = DateFormat.format(if (DateFormat.is24HourFormat(context)) "HHmm" else "hhmm", System.currentTimeMillis())
        .toString()
    val time by produceState(now()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
            value = now()
        }
    }
    return time
}

/** "Fri, 5 Dec" in the phone's locale, the same as the widget's date line. */
@Composable
fun rememberDate(time: String): String {
    return remember(time) {
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM")
        DateFormat.format(pattern, System.currentTimeMillis()).toString()
    }
}

/**
 * The digits of [time] in [theme], as large as fits, pixel art kept sharp (no filtering). Animated themes play on
 * the same 100 ms grid as the widget. [colon] after the second digit.
 */
@Composable
fun Clock(theme: Digits.Theme, time: String, modifier: Modifier = Modifier, limit: Dp = 160.dp, animate: Boolean = true) {
    val tick by produceState(0L, theme, animate) {
        if (!animate || !theme.animated) return@produceState
        while (true) {
            delay(Digits.STEP_MS.toLong())
            value++
        }
    }
    val colon = remember(theme) { Digits.colon(theme.height, 1) }
    val chars = time.toList()
    val withColon = time.length == 4
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // width of the row per 1 px of theme height; the height is then whatever fits both ways
        val unit = chars.sumOf { c -> theme.digits[c - '0'][0].bitmap.width.toDouble() } / theme.height +
            (if (withColon) colon.width.toDouble() / theme.height else 0.0)
        val byWidth = maxWidth / unit.toFloat()
        val height = minOf(limit, byWidth, if (constraints.hasBoundedHeight) maxHeight else limit)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            chars.forEachIndexed { i, c ->
                if (withColon && i == 2) Pixels(colon, height * (colon.height.toFloat() / theme.height))
                val frames = theme.digits[c - '0']
                val bitmap = frameAt(frames, tick).bitmap
                Pixels(bitmap, height * (bitmap.height.toFloat() / theme.height))
            }
        }
    }
}

@Composable
private fun Pixels(bitmap: android.graphics.Bitmap, height: Dp) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(
        bitmap = image,
        contentDescription = null,
        modifier = Modifier.size(width = height * (bitmap.width.toFloat() / bitmap.height), height = height),
        contentScale = ContentScale.FillBounds,
        filterQuality = FilterQuality.None,
    )
}

private fun frameAt(frames: List<Digits.Frame>, tick: Long): Digits.Frame {
    if (frames.size == 1) return frames[0]
    val total = frames.sumOf { maxOf(it.ms, Digits.STEP_MS) }
    var t = ((tick * Digits.STEP_MS) % total).toInt()
    for (f in frames) {
        t -= maxOf(f.ms, Digits.STEP_MS)
        if (t < 0) return f
    }
    return frames.last()
}
