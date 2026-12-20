package com.cartographer.app.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import com.cartographer.app.assets.AssetResolver
import com.cartographer.app.assets.AssetResolver.Keys

/**
 * Native AGSL (`RuntimeShader`, API 33+) procedural shaders for Cartographer's
 * world-pinned parchment atlas and ragged watercolor landmark washes.
 *
 * When real textures (`tex_parchment_tile`, `tex_parchment_creases`, `tex_watercolor_mask`)
 * are dropped into `res/drawable-nodpi/`, the renderers automatically prefer them with
 * zero code changes.
 */
object ParchmentShaders {

    /**
     * World-pinned aged parchment shader:
     * - Base tone: `ParchmentBase` (#EFE3C6)
     * - Subtle multi-octave fiber grain & warm tonal mottling
     * - Soft atlas fold creases in `ParchmentCrease` (#D9C396) pinned to the 4000x4000 world
     * - Subtle border vignette around the virtual world perimeter
     */
    private const val PARCHMENT_WORLD_AGSL = """
        uniform float2 uWorldOffset;
        uniform float uInvZoom;
        uniform float uWorldSize;
        uniform float uHasTile;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + float2(1.0, 0.0));
            float c = hash21(i + float2(0.0, 1.0));
            float d = hash21(i + float2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float fbm(float2 p) {
            float v = 0.0;
            float amp = 0.5;
            v += amp * valueNoise(p);
            p *= 2.03;
            amp *= 0.5;
            v += amp * valueNoise(p);
            p *= 2.01;
            amp *= 0.5;
            v += amp * valueNoise(p);
            return v;
        }

        half4 main(float2 fragCoord) {
            float2 world = uWorldOffset + fragCoord * uInvZoom;
            float2 uv = world / uWorldSize;

            float3 baseColor = float3(0.937, 0.890, 0.776);    // #EFE3C6
            float3 creaseColor = float3(0.851, 0.765, 0.588);  // #D9C396
            float3 sepiaEdge = float3(0.680, 0.585, 0.435);    // warm aged edge

            // Broad aged paper mottling + fine tooth grain (world-pinned)
            float mottle = fbm(world * 0.0022);
            float fiber = valueNoise(float2(world.x * 0.09, world.y * 0.032)) * 0.5
                        + valueNoise(float2(world.x * 0.035, world.y * 0.095)) * 0.5;
            float fineGrain = hash21(floor(world * 0.75));

            float3 col = baseColor;
            if (uHasTile < 0.5) {
                col = mix(baseColor, creaseColor, smoothstep(0.45, 0.92, mottle) * 0.34);
                col += (fiber - 0.5) * 0.026;
                col += (fineGrain - 0.5) * 0.018;
            }

            // World-pinned atlas fold creases (subtle cross + gentle off-axis creases)
            float2 warped = world + (fbm(world * 0.004) - 0.5) * 28.0;
            float foldV = exp(-pow(abs(warped.x - uWorldSize * 0.5) / 26.0, 1.5));
            float foldH = exp(-pow(abs(warped.y - uWorldSize * 0.5) / 26.0, 1.5));
            float foldQ1 = exp(-pow(abs(warped.x - uWorldSize * 0.25) / 18.0, 1.7)) * 0.45;
            float foldQ2 = exp(-pow(abs(warped.x - uWorldSize * 0.75) / 18.0, 1.7)) * 0.45;
            float foldQ3 = exp(-pow(abs(warped.y - uWorldSize * 0.25) / 18.0, 1.7)) * 0.42;
            float foldQ4 = exp(-pow(abs(warped.y - uWorldSize * 0.75) / 18.0, 1.7)) * 0.42;
            float creaseMask = clamp((foldV + foldH) * 0.24 + (foldQ1 + foldQ2 + foldQ3 + foldQ4) * 0.20, 0.0, 0.35);

            // Tiny highlight just beside major center creases
            float highlightV = exp(-pow(abs(warped.x - uWorldSize * 0.5 - 12.0) / 14.0, 2.0)) * 0.04;
            float highlightH = exp(-pow(abs(warped.y - uWorldSize * 0.5 - 12.0) / 14.0, 2.0)) * 0.04;

            // Quiet foxing specks
            float speck = smoothstep(0.985, 1.0, valueNoise(world * 0.045));

            col = mix(col, creaseColor, creaseMask);
            col += highlightV + highlightH;
            col = mix(col, sepiaEdge, speck * 0.16);

            // Subtle vignette near the 4000x4000 outer borders
            float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
            float vignette = 1.0 - smoothstep(0.0, 0.22, edgeDist);
            col = mix(col, sepiaEdge, vignette * 0.32);

            // Soft cartographic double-margin border right inside the world edge
            float outerLine = smoothstep(0.004, 0.001, abs(edgeDist - 0.025));
            float innerLine = smoothstep(0.003, 0.001, abs(edgeDist - 0.032));
            col = mix(col, float3(0.45, 0.36, 0.26), (outerLine * 0.35 + innerLine * 0.22));

            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    /**
     * Ragged bottom-to-top watercolor wash shader for partial landmark fills.
     * Adds an organic wobbly edge plus a faint dried pigment rim at the fill line.
     */
    private const val WATERCOLOR_WASH_AGSL = """
        uniform float4 uBounds;
        uniform float uFillFraction;
        uniform float uSeed;
        uniform float4 uWashColor;

        float hash21(float2 p) {
            p = fract(p * float2(234.34, 435.345));
            p += dot(p, p + 34.23);
            return fract(p.x * p.y);
        }

        float noise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(hash21(i), hash21(i + float2(1.0, 0.0)), u.x),
                mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), u.x),
                u.y
            );
        }

        half4 main(float2 fragCoord) {
            float w = max(1.0, uBounds.z - uBounds.x);
            float h = max(1.0, uBounds.w - uBounds.y);
            float2 uv = float2((fragCoord.x - uBounds.x) / w, (fragCoord.y - uBounds.y) / h);

            // Height from bottom (0 at bottom, 1 at top)
            float fromBottom = 1.0 - uv.y;

            // Organic ragged edge along fill line
            float n1 = noise(float2(uv.x * 7.5 + uSeed, uv.y * 4.5 + uSeed * 0.7));
            float n2 = noise(float2(uv.x * 16.0 - uSeed * 0.5, uv.y * 12.0));
            float ragged = (n1 - 0.5) * 0.14 + (n2 - 0.5) * 0.06;

            float threshold = uFillFraction + ragged * (uFillFraction < 0.99 && uFillFraction > 0.01 ? 1.0 : 0.18);
            float alphaMask = 1.0 - smoothstep(threshold - 0.035, threshold + 0.025, fromBottom);

            // Subtle internal pigment mottling + darker wet meniscus along the ragged edge
            float granulation = 0.80 + 0.35 * n1;
            float edgeBand = exp(-pow((fromBottom - threshold) / 0.045, 2.0)) * (uFillFraction < 0.98 ? 0.38 : 0.0);

            float outAlpha = clamp(uWashColor.a * alphaMask * granulation + edgeBand * 0.18, 0.0, 0.65);
            float3 darkened = uWashColor.rgb * (1.0 - edgeBand * 0.25);

            // Premultiplied alpha required by AGSL
            return half4(darkened * outAlpha, outAlpha);
        }
    """

    /**
     * Soft vignette/crease overlay shader drawn on top of a real `tex_parchment_tile` when present
     * and `tex_parchment_creases` is absent.
     */
    private const val CREASE_OVERLAY_AGSL = """
        uniform float2 uWorldOffset;
        uniform float uInvZoom;
        uniform float uWorldSize;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float valueNoise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(hash21(i), hash21(i + float2(1.0, 0.0)), u.x),
                mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), u.x),
                u.y
            );
        }

        half4 main(float2 fragCoord) {
            float2 world = uWorldOffset + fragCoord * uInvZoom;
            float2 uv = world / uWorldSize;
            float2 warped = world + (valueNoise(world * 0.004) - 0.5) * 24.0;

            float foldV = exp(-pow(abs(warped.x - uWorldSize * 0.5) / 24.0, 1.5));
            float foldH = exp(-pow(abs(warped.y - uWorldSize * 0.5) / 24.0, 1.5));
            float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
            float vignette = 1.0 - smoothstep(0.0, 0.22, edgeDist);

            float alpha = clamp((foldV + foldH) * 0.14 + vignette * 0.26, 0.0, 0.42);
            float3 tint = float3(0.60, 0.50, 0.36);
            return half4(tint * alpha, alpha);
        }
    """

    /**
     * Clean cream drafting sheet shader (#F7F2E7) with faint procedural tooth grain,
     * free of heavy map creases. Falls back cleanly when `tex_drafting_grain` is absent.
     */
    private const val DRAFTING_SHEET_AGSL = """
        uniform float2 uOffset;
        uniform float uInvZoom;
        uniform float uHasGrainTile;

        float hash21(float2 p) {
            p = fract(p * float2(127.1, 311.7));
            p += dot(p, p + 34.5);
            return fract(p.x * p.y);
        }

        float valueNoise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            return mix(
                mix(hash21(i), hash21(i + float2(1.0, 0.0)), u.x),
                mix(hash21(i + float2(0.0, 1.0)), hash21(i + float2(1.0, 1.0)), u.x),
                u.y
            );
        }

        half4 main(float2 fragCoord) {
            float2 sheet = uOffset + fragCoord * uInvZoom;
            float3 cream = float3(0.969, 0.949, 0.906); // #F7F2E7

            if (uHasGrainTile > 0.5) {
                return half4(cream, 1.0);
            }

            // Subtle cold-press cotton tooth grain pinned to the sheet
            float toothFine = hash21(floor(sheet * 0.9)) - 0.5;
            float toothSoft = valueNoise(sheet * 0.28) - 0.5;
            float fiberH = valueNoise(float2(sheet.x * 0.06, sheet.y * 0.24)) - 0.5;
            float mottle = valueNoise(sheet * 0.008) - 0.5;

            float3 col = cream;
            col += toothFine * 0.015;
            col += toothSoft * 0.018;
            col += fiberH * 0.010;
            col += mottle * 0.012;

            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    /**
     * 1-tap AGSL luminance grayscale value-check shader applied via RenderEffect.
     */
    private const val GRAYSCALE_VALUE_CHECK_AGSL = """
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            half4 c = uContent.eval(fragCoord);
            float lum = dot(float3(c.rgb), float3(0.299, 0.587, 0.114));
            return half4(half3(lum, lum, lum), c.a);
        }
    """

    fun createParchmentWorldShader(): RuntimeShader = RuntimeShader(PARCHMENT_WORLD_AGSL)

    fun createCreaseOverlayShader(): RuntimeShader = RuntimeShader(CREASE_OVERLAY_AGSL)

    fun createWatercolorWashShader(): RuntimeShader = RuntimeShader(WATERCOLOR_WASH_AGSL)

    fun createDraftingSheetShader(): RuntimeShader = RuntimeShader(DRAFTING_SHEET_AGSL)

    fun createGrayscaleValueCheckShader(): RuntimeShader = RuntimeShader(GRAYSCALE_VALUE_CHECK_AGSL)

    fun configureDraftingSheetShader(
        shader: RuntimeShader,
        offsetX: Float,
        offsetY: Float,
        zoom: Float,
        hasGrainTile: Boolean = false
    ) {
        shader.setFloatUniform("uOffset", offsetX, offsetY)
        shader.setFloatUniform("uInvZoom", 1f / zoom.coerceAtLeast(0.05f))
        shader.setFloatUniform("uHasGrainTile", if (hasGrainTile) 1f else 0f)
    }

    fun loadDraftingGrainTileShader(resolver: AssetResolver?): BitmapShader? {
        val imageBitmap = resolver?.loadImageBitmap(Keys.TEX_DRAFTING_GRAIN) ?: return null
        val bitmap: Bitmap = imageBitmap.asAndroidBitmap()
        return BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
    }

    fun configureParchmentWorldShader(
        shader: RuntimeShader,
        worldOffsetX: Float,
        worldOffsetY: Float,
        zoom: Float,
        worldSize: Float,
        hasTile: Boolean = false
    ) {
        shader.setFloatUniform("uWorldOffset", worldOffsetX, worldOffsetY)
        shader.setFloatUniform("uInvZoom", 1f / zoom.coerceAtLeast(0.01f))
        shader.setFloatUniform("uWorldSize", worldSize)
        shader.setFloatUniform("uHasTile", if (hasTile) 1f else 0f)
    }

    fun configureCreaseOverlayShader(
        shader: RuntimeShader,
        worldOffsetX: Float,
        worldOffsetY: Float,
        zoom: Float,
        worldSize: Float
    ) {
        shader.setFloatUniform("uWorldOffset", worldOffsetX, worldOffsetY)
        shader.setFloatUniform("uInvZoom", 1f / zoom.coerceAtLeast(0.01f))
        shader.setFloatUniform("uWorldSize", worldSize)
    }

    fun configureWatercolorWashShader(
        shader: RuntimeShader,
        bounds: Rect,
        fillFraction: Float,
        seed: Float,
        washColor: Color = CartographerColors.AccentSage.copy(alpha = 0.40f)
    ) {
        shader.setFloatUniform("uBounds", bounds.left, bounds.top, bounds.right, bounds.bottom)
        shader.setFloatUniform("uFillFraction", fillFraction.coerceIn(0f, 1f))
        shader.setFloatUniform("uSeed", seed)
        val argb = washColor.toArgb()
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        shader.setFloatUniform("uWashColor", r, g, b, washColor.alpha)
    }

    /**
     * Loads a world-pinned mirrored [BitmapShader] for `tex_parchment_tile` when present in `res/drawable-nodpi/`.
     */
    fun loadParchmentTileShader(resolver: AssetResolver?): BitmapShader? {
        val imageBitmap = resolver?.loadImageBitmap(Keys.TEX_PARCHMENT_TILE) ?: return null
        val bitmap: Bitmap = imageBitmap.asAndroidBitmap()
        return BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
    }

    /**
     * Loads a non-tiling [BitmapShader] for `tex_parchment_creases` stretched once across [worldSize]x[worldSize]
     * using [Shader.TileMode.CLAMP].
     */
    fun loadParchmentCreasesShader(resolver: AssetResolver?, worldSize: Float): BitmapShader? {
        val imageBitmap = resolver?.loadImageBitmap(Keys.TEX_PARCHMENT_CREASES) ?: return null
        val bitmap: Bitmap = imageBitmap.asAndroidBitmap()
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        if (bitmap.width > 0 && bitmap.height > 0) {
            val matrix = Matrix().apply {
                setScale(worldSize / bitmap.width.toFloat(), worldSize / bitmap.height.toFloat())
            }
            shader.setLocalMatrix(matrix)
        }
        return shader
    }

    fun updateTileShaderMatrix(
        shader: BitmapShader,
        worldOffsetX: Float,
        worldOffsetY: Float,
        zoom: Float,
        matrix: Matrix
    ) {
        matrix.reset()
        matrix.setTranslate(-worldOffsetX, -worldOffsetY)
        matrix.postScale(zoom, zoom)
        shader.setLocalMatrix(matrix)
    }
}
