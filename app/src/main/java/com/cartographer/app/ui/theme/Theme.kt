package com.cartographer.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

private val CartographerColorScheme = lightColorScheme(
    primary = CartographerColors.AccentSage,
    onPrimary = CartographerColors.DraftingSheet,
    primaryContainer = CartographerColors.ParchmentElevated,
    onPrimaryContainer = CartographerColors.InkSepia,
    secondary = CartographerColors.AccentSienna,
    onSecondary = CartographerColors.DraftingSheet,
    secondaryContainer = CartographerColors.ParchmentCrease,
    onSecondaryContainer = CartographerColors.InkSepia,
    tertiary = CartographerColors.PencilFaint,
    onTertiary = CartographerColors.DraftingSheet,
    background = CartographerColors.ParchmentBase,
    onBackground = CartographerColors.InkSepia,
    surface = CartographerColors.DraftingSheet,
    onSurface = CartographerColors.InkSepia,
    surfaceVariant = CartographerColors.ParchmentElevated,
    onSurfaceVariant = CartographerColors.InkGraphite,
    outline = CartographerColors.ParchmentCrease,
    outlineVariant = CartographerColors.PencilFaint,
    error = CartographerColors.AccentSienna,
    onError = CartographerColors.DraftingSheet
)

val LocalCartographerFonts = staticCompositionLocalOf {
    CartographerFontFamilies(
        serif = androidx.compose.ui.text.font.FontFamily.Serif,
        mono = androidx.compose.ui.text.font.FontFamily.Monospace
    )
}

@Composable
fun CartographerTheme(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val fonts = remember(context) { resolveCartographerFonts(context) }
    val typography = remember(fonts) { buildCartographerTypography(fonts) }

    CompositionLocalProvider(LocalCartographerFonts provides fonts) {
        MaterialTheme(
            colorScheme = CartographerColorScheme,
            typography = typography,
            content = content
        )
    }
}
