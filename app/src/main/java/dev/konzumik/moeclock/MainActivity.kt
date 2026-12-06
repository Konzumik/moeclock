package dev.konzumik.moeclock

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Opened as the widget's "Customize": the settings are shared by every widget, so the answer is always OK.
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            // Before Android 12 this screen also opens when the widget is added, and then the launcher doesn't
            // send the first update: the app has to draw the new widget itself.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) thread(name = "moe-widget") { MoeWidget.refreshAll(this) }
        }
        setContent { MoeTheme { Home() } }
    }
}

/** Material 3 Expressive with the wallpaper's dynamic colours, or a fixed pink scheme before Android 12. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MoeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    MaterialExpressiveTheme(
        colorScheme = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> PinkDark
            else -> PinkLight
        },
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}

/** Android 8–11 have no dynamic colours: a Material 3 scheme around the pink of the launcher icon. */
private val PinkLight = lightColorScheme(
    primary = Color(0xFF8B4A62), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E3), onPrimaryContainer = Color(0xFF6F334A),
    inversePrimary = Color(0xFFFFB0C9),
    secondary = Color(0xFF74565F), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFD9E2), onSecondaryContainer = Color(0xFF5A3F47),
    tertiary = Color(0xFF7C5635), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC2), onTertiaryContainer = Color(0xFF613F20),
    background = Color(0xFFFFF8F8), onBackground = Color(0xFF22191C),
    surface = Color(0xFFFFF8F8), onSurface = Color(0xFF22191C),
    surfaceVariant = Color(0xFFF2DDE2), onSurfaceVariant = Color(0xFF514347),
    surfaceTint = Color(0xFF8B4A62),
    inverseSurface = Color(0xFF372E30), inverseOnSurface = Color(0xFFFDEDEF),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A),
    outline = Color(0xFF837377), outlineVariant = Color(0xFFD5C2C6),
    surfaceBright = Color(0xFFFFF8F8), surfaceDim = Color(0xFFE6D6D9),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF0F3),
    surfaceContainer = Color(0xFFFAEAED), surfaceContainerHigh = Color(0xFFF4E4E7),
    surfaceContainerHighest = Color(0xFFEEDFE1),
)

private val PinkDark = darkColorScheme(
    primary = Color(0xFFFFB0C9), onPrimary = Color(0xFF541D33),
    primaryContainer = Color(0xFF6F334A), onPrimaryContainer = Color(0xFFFFD9E3),
    inversePrimary = Color(0xFF8B4A62),
    secondary = Color(0xFFE2BDC6), onSecondary = Color(0xFF422931),
    secondaryContainer = Color(0xFF5A3F47), onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = Color(0xFFEFBD94), onTertiary = Color(0xFF48290B),
    tertiaryContainer = Color(0xFF613F20), onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF191113), onBackground = Color(0xFFEFDFE1),
    surface = Color(0xFF191113), onSurface = Color(0xFFEFDFE1),
    surfaceVariant = Color(0xFF514347), onSurfaceVariant = Color(0xFFD5C2C6),
    surfaceTint = Color(0xFFFFB0C9),
    inverseSurface = Color(0xFFEFDFE1), inverseOnSurface = Color(0xFF372E30),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF9E8C90), outlineVariant = Color(0xFF514347),
    surfaceBright = Color(0xFF413738), surfaceDim = Color(0xFF191113),
    surfaceContainerLowest = Color(0xFF140C0E), surfaceContainerLow = Color(0xFF22191C),
    surfaceContainer = Color(0xFF261D20), surfaceContainerHigh = Color(0xFF31282A),
    surfaceContainerHighest = Color(0xFF3C3235),
)
