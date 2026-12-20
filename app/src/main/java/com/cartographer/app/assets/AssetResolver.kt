package com.cartographer.app.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves exact `lowercase_snake_case` resource keys from `Assets.md` at runtime.
 * Returns `0` / `null` cleanly when a real file has not been dropped into `res/` yet,
 * allowing procedural Compose / AGSL / silent-audio fallbacks to run without code changes.
 */
class AssetResolver(private val context: Context) {

    private val res = context.resources
    private val pkg = context.packageName

    private val idCache = ConcurrentHashMap<String, Int>()
    private val bitmapCache = ConcurrentHashMap<String, ImageBitmap>()
    private val missingBitmaps = ConcurrentHashMap.newKeySet<String>()

    private val soundPool: SoundPool by lazy {
        SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
    }
    private val loadedSounds = ConcurrentHashMap<String, Int>()

    @DrawableRes
    fun resolveDrawableId(name: String): Int =
        idCache.getOrPut("drawable:$name") {
            res.getIdentifier(name, "drawable", pkg)
        }

    @RawRes
    fun resolveRawId(name: String): Int =
        idCache.getOrPut("raw:$name") {
            res.getIdentifier(name, "raw", pkg)
        }

    fun resolveFontId(name: String): Int =
        idCache.getOrPut("font:$name") {
            res.getIdentifier(name, "font", pkg)
        }

    fun hasDrawable(name: String): Boolean = resolveDrawableId(name) != 0

    /**
     * Loads a raster drawable (`drawable-nodpi/` PNG) as [ImageBitmap] if present in `res/`.
     * Returns `null` when absent so callers fall back to procedural Compose drawing.
     */
    fun loadImageBitmap(name: String): ImageBitmap? {
        bitmapCache[name]?.let { return it }
        if (missingBitmaps.contains(name)) return null
        val resId = resolveDrawableId(name)
        if (resId == 0) {
            missingBitmaps.add(name)
            return null
        }
        val decoded: Bitmap? = BitmapFactory.decodeResource(res, resId)
        val imageBitmap = decoded?.asImageBitmap()
        if (imageBitmap != null) {
            bitmapCache[name] = imageBitmap
        } else {
            missingBitmaps.add(name)
        }
        return imageBitmap
    }

    /**
     * Plays a short tactile SFX from `res/raw/` if present and [enabled] is true.
     * Silently no-ops when the `.ogg` file is not yet in `res/raw/`.
     */
    fun playSfx(sfxKey: String, enabled: Boolean = true, volume: Float = 0.65f) {
        if (!enabled) return
        val rawId = resolveRawId(sfxKey)
        if (rawId == 0) return

        val soundId = loadedSounds[sfxKey]
        if (soundId != null) {
            soundPool.play(soundId, volume, volume, 1, 0, 1f)
        } else {
            soundPool.setOnLoadCompleteListener { pool, sampleId, status ->
                if (status == 0) {
                    pool.play(sampleId, volume, volume, 1, 0, 1f)
                }
            }
            val loaded = soundPool.load(context, rawId, 1)
            loadedSounds[sfxKey] = loaded
        }
    }

    fun release() {
        soundPool.release()
        loadedSounds.clear()
        bitmapCache.clear()
        missingBitmaps.clear()
    }

    /**
     * Canonical asset key catalog matching `Assets.md`.
     */
    object Keys {
        // §3 Paper & Surface Textures (res/drawable-nodpi/)
        const val TEX_PARCHMENT_TILE = "tex_parchment_tile"
        const val TEX_PARCHMENT_CREASES = "tex_parchment_creases"
        const val TEX_DRAFTING_GRAIN = "tex_drafting_grain"
        const val TEX_WATERCOLOR_MASK = "tex_watercolor_mask"

        val ALL_TEXTURES = listOf(
            TEX_PARCHMENT_TILE,
            TEX_PARCHMENT_CREASES,
            TEX_DRAFTING_GRAIN,
            TEX_WATERCOLOR_MASK
        )

        // §4 v1 Playable Basics Courtyard Landmarks (each has <key>_line and <key>_wash)
        const val LM_T1_1_SURVEYOR_POST = "lm_t1_1_surveyor_post"
        const val LM_T1_2_STONE_ARCH = "lm_t1_2_stone_arch"
        const val LM_T1_3_TIMBER_BRIDGE = "lm_t1_3_timber_bridge"
        const val LM_T1_4_COURTYARD_FOUNTAIN = "lm_t1_4_courtyard_fountain"
        const val LM_T2_1_REED_SHRINE = "lm_t2_1_reed_shrine"
        const val LM_T2_2_INK_WELLHOUSE = "lm_t2_2_ink_wellhouse"
        const val LM_T2_3_DRAFTSMAN_CABIN = "lm_t2_3_draftsman_cabin"
        const val LM_T3_1_SUNDIAL_PLINTH = "lm_t3_1_sundial_plinth"
        const val LM_T3_2_CLOCK_TOWER = "lm_t3_2_clock_tower"
        const val LM_T3_3_STONE_WINDMILL = "lm_t3_3_stone_windmill"
        const val LM_T3_4_GRAND_OBSERVATORY = "lm_t3_4_grand_observatory"

        // §4 v2 Outer District Stubs (<key>_line)
        const val LM_STUB_ANATOMY = "lm_stub_anatomy"
        const val LM_STUB_SKETCHING = "lm_stub_sketching"
        const val LM_STUB_COLOURING = "lm_stub_colouring"
        const val LM_STUB_OBJECTS = "lm_stub_objects"
        const val LM_STUB_ENVIRONMENTS = "lm_stub_environments"
        const val LM_STUB_CAPSTONE_BRIDGE = "lm_stub_capstone_bridge"

        val ALL_LANDMARKS = listOf(
            LM_T1_1_SURVEYOR_POST,
            LM_T1_2_STONE_ARCH,
            LM_T1_3_TIMBER_BRIDGE,
            LM_T1_4_COURTYARD_FOUNTAIN,
            LM_T2_1_REED_SHRINE,
            LM_T2_2_INK_WELLHOUSE,
            LM_T2_3_DRAFTSMAN_CABIN,
            LM_T3_1_SUNDIAL_PLINTH,
            LM_T3_2_CLOCK_TOWER,
            LM_T3_3_STONE_WINDMILL,
            LM_T3_4_GRAND_OBSERVATORY,
            LM_STUB_ANATOMY,
            LM_STUB_SKETCHING,
            LM_STUB_COLOURING,
            LM_STUB_OBJECTS,
            LM_STUB_ENVIRONMENTS,
            LM_STUB_CAPSTONE_BRIDGE
        )

        // §5 Owl Mascot, Stamps & Ambient Town Props
        const val OWL_PERCH_IDLE = "owl_perch_idle"
        const val OWL_PERCH_BLINK = "owl_perch_blink"
        const val OWL_GLIDE = "owl_glide"
        const val OWL_SPRITESHEET = "owl_spritesheet"
        const val STAMP_WAX_SEAL = "stamp_wax_seal"
        const val MAP_COMPASS_ROSE = "map_compass_rose"
        const val PROP_TREE_01 = "prop_tree_01"
        const val PROP_TREE_02 = "prop_tree_02"
        const val PROP_HEDGE_01 = "prop_hedge_01"
        const val PROP_LAMPPOST = "prop_lamppost"
        const val PROP_HILLS_FAINT = "prop_hills_faint"

        val ALL_PROPS_AND_OWL = listOf(
            OWL_PERCH_IDLE,
            OWL_PERCH_BLINK,
            OWL_GLIDE,
            STAMP_WAX_SEAL,
            MAP_COMPASS_ROSE,
            PROP_TREE_01,
            PROP_TREE_02,
            PROP_HEDGE_01,
            PROP_LAMPPOST,
            PROP_HILLS_FAINT
        )

        // §6 UI & Drawing Toolbar Icons (res/drawable/*.xml)
        const val IC_LEDGER_BOOK = "ic_ledger_book"
        const val IC_PENCIL_PEEK = "ic_pencil_peek"
        const val IC_COMPASS_RECENTER = "ic_compass_recenter"
        const val IC_SETTINGS_GEAR = "ic_settings_gear"
        const val IC_STAGE_PIP_EMPTY = "ic_stage_pip_empty"
        const val IC_STAGE_PIP_FILLED = "ic_stage_pip_filled"

        const val IC_BRUSH_GRAPHITE = "ic_brush_graphite"
        const val IC_BRUSH_INK = "ic_brush_ink"
        const val IC_BRUSH_MONOLINE = "ic_brush_monoline"
        const val IC_BRUSH_WASH = "ic_brush_wash"
        const val IC_ERASER_AREA = "ic_eraser_area"
        const val IC_ERASER_STROKE = "ic_eraser_stroke"
        const val IC_UNDO = "ic_undo"
        const val IC_REDO = "ic_redo"
        const val IC_CANVAS_LOCK = "ic_canvas_lock"
        const val IC_GRAYSCALE_CHECK = "ic_grayscale_check"
        const val IC_FLIP_HORIZONTAL = "ic_flip_horizontal"
        const val IC_GUIDE_OPACITY = "ic_guide_opacity"
        const val IC_LAYERS = "ic_layers"
        const val IC_TOOLBAR_GRIP = "ic_toolbar_grip"
        const val IC_NIB_COLLAPSE = "ic_nib_collapse"
        const val IC_SPLIT_SWAP = "ic_split_swap"
        const val IC_CHECK_DONE = "ic_check_done"
        const val IC_RETRY_LOOP = "ic_retry_loop"

        val ALL_ICONS = listOf(
            IC_LEDGER_BOOK, IC_PENCIL_PEEK, IC_COMPASS_RECENTER, IC_SETTINGS_GEAR,
            IC_STAGE_PIP_EMPTY, IC_STAGE_PIP_FILLED,
            IC_BRUSH_GRAPHITE, IC_BRUSH_INK, IC_BRUSH_MONOLINE, IC_BRUSH_WASH,
            IC_ERASER_AREA, IC_ERASER_STROKE, IC_UNDO, IC_REDO,
            IC_CANVAS_LOCK, IC_GRAYSCALE_CHECK, IC_FLIP_HORIZONTAL, IC_GUIDE_OPACITY,
            IC_LAYERS, IC_TOOLBAR_GRIP, IC_NIB_COLLAPSE, IC_SPLIT_SWAP,
            IC_CHECK_DONE, IC_RETRY_LOOP
        )

        // §7 Fonts (res/font/*.ttf)
        const val FONT_EB_GARAMOND_REGULAR = "eb_garamond_regular"
        const val FONT_EB_GARAMOND_SEMIBOLD = "eb_garamond_semibold"
        const val FONT_EB_GARAMOND_ITALIC = "eb_garamond_italic"
        const val FONT_JETBRAINS_MONO_REGULAR = "jetbrains_mono_regular"

        // §8 Audio SFX (res/raw/*.ogg)
        const val SFX_PAPER_TAP = "sfx_paper_tap"
        const val SFX_PENCIL_TICK = "sfx_pencil_tick"
        const val SFX_WATERCOLOR_FILL = "sfx_watercolor_fill"
        const val SFX_WAX_STAMP = "sfx_wax_stamp"
        const val SFX_OWL_HOP = "sfx_owl_hop"

        val ALL_SFX = listOf(
            SFX_PAPER_TAP,
            SFX_PENCIL_TICK,
            SFX_WATERCOLOR_FILL,
            SFX_WAX_STAMP,
            SFX_OWL_HOP
        )
    }
}
