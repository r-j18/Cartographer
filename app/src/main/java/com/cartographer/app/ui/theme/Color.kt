package com.cartographer.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Vintage cartographer's field atlas color palette.
 * Zero neon; strictly parchment, sepia, sage, and sienna tones.
 */
object CartographerColors {
    val ParchmentBase = Color(0xFFEFE3C6)
    val ParchmentCrease = Color(0xFFD9C396)
    val DraftingSheet = Color(0xFFF7F2E7)
    val InkSepia = Color(0xFF2B2118)
    val InkGraphite = Color(0xFF262421)
    val PencilFaint = Color(0xFF9C8B74)
    val AccentSage = Color(0xFF5A7562)
    val AccentSienna = Color(0xFFA14A36)

    // Derived surface/overlay tones strictly within the palette
    val ParchmentElevated = Color(0xFFF4EAD5)
    val ParchmentScrim = Color(0x992B2118)
    val SageWash = Color(0x555A7562)
    val SiennaWash = Color(0x33A14A36)
}

/**
 * 24dp bezel safety inset on all interactive HUD controls, toolbar docks, and drill targets
 * to avoid magnetic folio case interference along the Galaxy Tab S10 Lite bezel.
 */
val BezelSafetyMargin = 24.dp
