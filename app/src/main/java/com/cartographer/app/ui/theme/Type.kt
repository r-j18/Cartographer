package com.cartographer.app.ui.theme

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Font family pair for Cartographer:
 * - [serif] for Field Note titles, headers, and poetic cues (EB Garamond when present, else system Serif)
 * - [mono] for hidden progress figures, timers, and numeric settings (JetBrains Mono when present, else system Monospace)
 */
data class CartographerFontFamilies(
    val serif: FontFamily,
    val mono: FontFamily
)

/**
 * Resolves `res/font/` TTFs dynamically if dropped into `app/src/main/res/font/`,
 * falling back cleanly to system Serif and Monospace when absent.
 */
fun resolveCartographerFonts(context: Context): CartographerFontFamilies {
    val res = context.resources
    val pkg = context.packageName

    val garamondRegularId = res.getIdentifier("eb_garamond_regular", "font", pkg)
    val garamondSemiBoldId = res.getIdentifier("eb_garamond_semibold", "font", pkg)
    val garamondItalicId = res.getIdentifier("eb_garamond_italic", "font", pkg)
    val jetbrainsMonoId = res.getIdentifier("jetbrains_mono_regular", "font", pkg)

    val serifFonts = buildList {
        if (garamondRegularId != 0) {
            add(Font(resId = garamondRegularId, weight = FontWeight.Normal, style = FontStyle.Normal))
        }
        if (garamondSemiBoldId != 0) {
            add(Font(resId = garamondSemiBoldId, weight = FontWeight.SemiBold, style = FontStyle.Normal))
        }
        if (garamondItalicId != 0) {
            add(Font(resId = garamondItalicId, weight = FontWeight.Normal, style = FontStyle.Italic))
        }
    }

    val serifFamily = if (serifFonts.isNotEmpty()) FontFamily(serifFonts) else FontFamily.Serif
    val monoFamily = if (jetbrainsMonoId != 0) {
        FontFamily(Font(resId = jetbrainsMonoId, weight = FontWeight.Normal))
    } else {
        FontFamily.Monospace
    }

    return CartographerFontFamilies(serif = serifFamily, mono = monoFamily)
}

fun buildCartographerTypography(fonts: CartographerFontFamilies): Typography {
    return Typography(
        headlineMedium = TextStyle(
            fontFamily = fonts.serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            color = CartographerColors.InkSepia
        ),
        titleLarge = TextStyle(
            fontFamily = fonts.serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            color = CartographerColors.InkSepia
        ),
        titleMedium = TextStyle(
            fontFamily = fonts.serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            color = CartographerColors.InkSepia
        ),
        bodyLarge = TextStyle(
            fontFamily = fonts.serif,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = CartographerColors.InkSepia
        ),
        bodyMedium = TextStyle(
            fontFamily = fonts.serif,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = CartographerColors.InkSepia
        ),
        bodySmall = TextStyle(
            fontFamily = fonts.serif,
            fontWeight = FontWeight.Normal,
            fontStyle = FontStyle.Italic,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = CartographerColors.PencilFaint
        ),
        labelLarge = TextStyle(
            fontFamily = fonts.serif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = CartographerColors.InkSepia
        ),
        labelMedium = TextStyle(
            fontFamily = fonts.mono,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = CartographerColors.InkSepia
        ),
        labelSmall = TextStyle(
            fontFamily = fonts.mono,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = CartographerColors.PencilFaint
        )
    )
}
