package com.cartographer.app.engine.spen

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushCoat
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.ExperimentalInkCustomBrushApi
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.TextureBitmapStore
import com.cartographer.app.ui.theme.CartographerColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class DraftingTool(
    val label: String,
    val shortLabel: String,
    val defaultSize: Float,
    val minSize: Float,
    val maxSize: Float,
    val defaultOpacity: Float,
    val isEraser: Boolean = false
) {
    GRAPHITE_PENCIL(
        label = "Graphite Pencil",
        shortLabel = "Pencil",
        defaultSize = 5.5f,
        minSize = 1.5f,
        maxSize = 32f,
        defaultOpacity = 0.88f
    ),
    INK_PEN(
        label = "Ink Pen",
        shortLabel = "Ink",
        defaultSize = 4.2f,
        minSize = 1.0f,
        maxSize = 24f,
        defaultOpacity = 1.0f
    ),
    MONOLINE_GUIDE(
        label = "Monoline Guide",
        shortLabel = "Guide",
        defaultSize = 2.6f,
        minSize = 1.0f,
        maxSize = 16f,
        defaultOpacity = 0.65f
    ),
    FLAT_WASH(
        label = "Flat / Wash",
        shortLabel = "Wash",
        defaultSize = 22f,
        minSize = 6f,
        maxSize = 72f,
        defaultOpacity = 0.36f
    ),
    AREA_ERASER(
        label = "Area Eraser",
        shortLabel = "Area",
        defaultSize = 26f,
        minSize = 6f,
        maxSize = 90f,
        defaultOpacity = 1.0f,
        isEraser = true
    ),
    STROKE_ERASER(
        label = "Stroke Eraser",
        shortLabel = "Stroke",
        defaultSize = 14f,
        minSize = 4f,
        maxSize = 40f,
        defaultOpacity = 1.0f,
        isEraser = true
    )
}

enum class EraserMode {
    AREA,
    STROKE;

    fun toTool(): DraftingTool = when (this) {
        AREA -> DraftingTool.AREA_ERASER
        STROKE -> DraftingTool.STROKE_ERASER
    }
}

data class InkSwatch(
    val name: String,
    val color: Color
)

/**
 * 5 pinned paper-friendly inks strictly inside Cartographer's palette.
 */
val PaperInkSwatches: List<InkSwatch> = listOf(
    InkSwatch("Graphite", CartographerColors.InkGraphite),
    InkSwatch("Sepia", CartographerColors.InkSepia),
    InkSwatch("Pencil Faint", CartographerColors.PencilFaint),
    InkSwatch("Sage", CartographerColors.AccentSage),
    InkSwatch("Sienna", CartographerColors.AccentSienna)
)

/**
 * Quick size steps shown inside the hover-tap Radial Wheel inner ring.
 */
val RadialQuickSizes: List<Float> = listOf(2.5f, 6f, 14f)

/**
 * Procedural texture store for `androidx.ink` brushes (zero external PNG assets).
 * Generates a tileable graphite tooth mask bitmap in memory for the Graphite Pencil.
 */
class ProceduralBrushTextureStore : TextureBitmapStore {

    companion object {
        const val GRAPHITE_TOOTH_ID = "cartographer_graphite_tooth_v1"
        private const val TILE_SIZE = 128
    }

    private val graphiteToothBitmap: Bitmap by lazy { generateGraphiteToothBitmap() }

    override fun get(clientTextureId: String): Bitmap? = when (clientTextureId) {
        GRAPHITE_TOOTH_ID -> graphiteToothBitmap
        else -> null
    }

    private fun generateGraphiteToothBitmap(): Bitmap {
        val pixels = IntArray(TILE_SIZE * TILE_SIZE)
        for (y in 0 until TILE_SIZE) {
            for (x in 0 until TILE_SIZE) {
                // Tileable multi-frequency tooth grain resembling cold-press drafting paper
                val u = x.toFloat() / TILE_SIZE
                val v = y.toFloat() / TILE_SIZE
                val wave1 = sin(u * 2f * PI * 7f).toFloat() * sin(v * 2f * PI * 9f).toFloat()
                val wave2 = sin((u + v) * 2f * PI * 13f).toFloat()
                val hash = (((x * 374761393 + y * 668265263) xor (x * 1274126177)) and 0xFF) / 255f
                val tooth = (0.64f + 0.24f * hash + 0.08f * wave1 + 0.05f * wave2).coerceIn(0.28f, 1.0f)
                val alpha = (tooth * 255f).toInt().coerceIn(0, 255)
                pixels[y * TILE_SIZE + x] = AndroidColor.argb(alpha, 255, 255, 255)
            }
        }
        return Bitmap.createBitmap(pixels, TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    }
}

/**
 * Factory producing stable `androidx.ink` 1.0.0 [Brush] objects for each [DraftingTool].
 */
class DraftingBrushFactory {

    private val graphiteFamily: BrushFamily by lazy { buildGraphitePencilFamily() }
    private val inkPenFamily: BrushFamily by lazy { StockBrushes.pressurePen() }
    private val monolineFamily: BrushFamily by lazy { StockBrushes.marker() }
    private val washFamily: BrushFamily by lazy { StockBrushes.highlighter(SelfOverlap.DISCARD) }
    private val areaEraserFamily: BrushFamily by lazy { StockBrushes.marker() }

    @OptIn(ExperimentalInkCustomBrushApi::class)
    private fun buildGraphitePencilFamily(): BrushFamily {
        // Pressure gently modulates both opacity and stroke size.
        val pressureToOpacity = BrushBehavior.TargetNode(
            target = BrushBehavior.Target.OPACITY_MULTIPLIER,
            targetModifierRangeStart = 0.28f,
            targetModifierRangeEnd = 1.0f,
            input = BrushBehavior.SourceNode(
                source = BrushBehavior.Source.NORMALIZED_PRESSURE,
                sourceValueRangeStart = 0.05f,
                sourceValueRangeEnd = 1.0f,
                sourceOutOfRangeBehavior = BrushBehavior.OutOfRange.CLAMP
            )
        )
        val pressureToSize = BrushBehavior.TargetNode(
            target = BrushBehavior.Target.SIZE_MULTIPLIER,
            targetModifierRangeStart = 0.72f,
            targetModifierRangeEnd = 1.25f,
            input = BrushBehavior.SourceNode(
                source = BrushBehavior.Source.NORMALIZED_PRESSURE,
                sourceValueRangeStart = 0.0f,
                sourceValueRangeEnd = 1.0f,
                sourceOutOfRangeBehavior = BrushBehavior.OutOfRange.CLAMP
            )
        )
        // S Pen tilt widens the stroke side and softens graphite shading naturally.
        val tiltToWidth = BrushBehavior.TargetNode(
            target = BrushBehavior.Target.WIDTH_MULTIPLIER,
            targetModifierRangeStart = 1.0f,
            targetModifierRangeEnd = 2.65f,
            input = BrushBehavior.SourceNode(
                source = BrushBehavior.Source.TILT_IN_RADIANS,
                sourceValueRangeStart = 0.28f,
                sourceValueRangeEnd = 1.18f,
                sourceOutOfRangeBehavior = BrushBehavior.OutOfRange.CLAMP
            )
        )
        val tiltToOpacity = BrushBehavior.TargetNode(
            target = BrushBehavior.Target.OPACITY_MULTIPLIER,
            targetModifierRangeStart = 1.0f,
            targetModifierRangeEnd = 0.48f,
            input = BrushBehavior.SourceNode(
                source = BrushBehavior.Source.TILT_IN_RADIANS,
                sourceValueRangeStart = 0.35f,
                sourceValueRangeEnd = 1.2f,
                sourceOutOfRangeBehavior = BrushBehavior.OutOfRange.CLAMP
            )
        )
        val tiltToSlant = BrushBehavior.TargetNode(
            target = BrushBehavior.Target.SLANT_OFFSET_IN_RADIANS,
            targetModifierRangeStart = 0f,
            targetModifierRangeEnd = 0.32f,
            input = BrushBehavior.SourceNode(
                source = BrushBehavior.Source.TILT_IN_RADIANS,
                sourceValueRangeStart = 0.2f,
                sourceValueRangeEnd = 1.1f,
                sourceOutOfRangeBehavior = BrushBehavior.OutOfRange.CLAMP
            )
        )

        val behaviors = listOf(
            BrushBehavior(
                listOf(
                    pressureToOpacity,
                    pressureToSize,
                    tiltToWidth,
                    tiltToOpacity,
                    tiltToSlant
                )
            )
        )

        val tip = BrushTip(
            scaleX = 1.0f,
            scaleY = 0.85f,
            cornerRounding = 0.8f,
            slantDegrees = 0f,
            pinch = 0.08f,
            rotationDegrees = 0f,
            particleGapDistanceScale = 0f,
            particleGapDurationMillis = 0L,
            behaviors = behaviors
        )

        val toothLayer = BrushPaint.TextureLayer
            .builder(
                clientTextureId = ProceduralBrushTextureStore.GRAPHITE_TOOTH_ID,
                sizeX = 48f,
                sizeY = 48f
            )
            .setSizeUnit(BrushPaint.TextureSizeUnit.STROKE_COORDINATES)
            .setOrigin(BrushPaint.TextureOrigin.STROKE_SPACE_ORIGIN)
            .setMapping(BrushPaint.TextureMapping.TILING)
            .setWrapX(BrushPaint.TextureWrap.REPEAT)
            .setWrapY(BrushPaint.TextureWrap.REPEAT)
            .setBlendMode(BrushPaint.BlendMode.MODULATE)
            .setOpacity(0.85f)
            .build()

        val paint = BrushPaint(
            textureLayers = listOf(toothLayer),
            colorFunctions = emptyList(),
            selfOverlap = SelfOverlap.ACCUMULATE
        )

        return BrushFamily(listOf(BrushCoat(tip, paint)))
    }

    fun createBrush(
        tool: DraftingTool,
        colorArgb: Int,
        size: Float,
        opacity: Float
    ): Brush {
        val clampedSize = size.coerceIn(tool.minSize, tool.maxSize)
        val epsilon = (clampedSize * 0.045f).coerceIn(0.08f, 0.55f)
        val effectiveColor = if (tool == DraftingTool.AREA_ERASER) {
            // During wet preview over the cream drafting sheet, preview cleanly in drafting sheet color.
            // On commit, DryInkLayerView renders this stroke with DST_OUT so tooth grain shows through.
            CartographerColors.DraftingSheet.toArgb()
        } else {
            val a = (opacity.coerceIn(0.05f, 1.0f) * 255f).toInt().coerceIn(1, 255)
            AndroidColor.argb(
                a,
                AndroidColor.red(colorArgb),
                AndroidColor.green(colorArgb),
                AndroidColor.blue(colorArgb)
            )
        }

        val family = when (tool) {
            DraftingTool.GRAPHITE_PENCIL -> graphiteFamily
            DraftingTool.INK_PEN -> inkPenFamily
            DraftingTool.MONOLINE_GUIDE -> monolineFamily
            DraftingTool.FLAT_WASH -> washFamily
            DraftingTool.AREA_ERASER -> areaEraserFamily
            DraftingTool.STROKE_ERASER -> monolineFamily
        }

        return Brush.createWithColorIntArgb(
            family = family,
            colorIntArgb = effectiveColor,
            size = clampedSize,
            epsilon = epsilon
        )
    }
}

/**
 * Helper to derive a subtle brush preview color while respecting swatch alpha.
 */
fun Color.withOpacity(opacity: Float): Color = copy(alpha = opacity.coerceIn(0.05f, 1f))

/**
 * Computes effective brush visual diameter considering hover distance and tilt (pure helper).
 */
fun computeHoverRingRadius(brushSizePx: Float, zoom: Float, tiltRadians: Float): Float {
    val tiltStretch = 1f + (abs(tiltRadians) / 1.2f).coerceIn(0f, 1f) * 0.65f
    return (brushSizePx * 0.5f * zoom * tiltStretch).coerceAtLeast(4f)
}
