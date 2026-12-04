package com.sixchan.client.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * App theme, built on **Material 3 Expressive**.
 *
 * Two layers of "automatically right on every device":
 *  - *Expressive motion*: [MaterialExpressiveTheme] with the expressive
 *    [MotionScheme] ships inside the app (Compose library), so springy,
 *    physics-based transitions and components like the wavy LoadingIndicator
 *    work identically on every supported Android version - no OS update
 *    needed. On devices or library versions without the expressive APIs the
 *    theme quietly behaves like the classic Material 3 theme.
 *  - *Color*: on Android 12+ the entire palette (and the Glance widget) is
 *    derived from the user's wallpaper - Material You dynamic color. Older
 *    versions fall back to the built-in teal palettes in [Color.kt], so the
 *    app still lights up dark mode correctly everywhere.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SixChanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = Typography,
        content = content,
    )
}
