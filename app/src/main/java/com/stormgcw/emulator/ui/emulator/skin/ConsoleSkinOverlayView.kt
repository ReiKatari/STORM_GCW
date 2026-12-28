package com.stormgcw.emulator.ui.emulator.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import com.stormgcw.emulator.R
import com.stormgcw.emulator.StormGcwApplication
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.ScreenRectConfig

internal object Skin3DRepository {
    private val STYLES = listOf(
        "classic_3d",
        "pearl_white_3d",
        "cobalt_matte_3d",
        "obsidian_3d",
        "atomic_smoke_3d",
    )

    internal class RefCountedBitmap(val bitmap: Bitmap) {
        private val refs = AtomicInteger(1)

        fun tryAcquire(): Boolean {
            while (true) {
                val cur = refs.get()
                if (cur <= 0 || bitmap.isRecycled) return false
                if (refs.compareAndSet(cur, cur + 1)) return true
            }
        }

        fun release() {
            if (refs.decrementAndGet() == 0 && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    internal class BitmapLease(
        val imageBitmap: ImageBitmap,
        private val entry: RefCountedBitmap,
    ) : AutoCloseable {
        @Volatile private var closed = false
        override fun close() {
            if (!closed) {
                closed = true
                entry.release()
            }
        }
    }

    data class Skin3DCutout(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    )

    private data class Skin3DManifestEntry(
        val portraitAsset: String,
        val landscapeAsset: String,
        val portraitCutout: Skin3DCutout,
        val landscapeCutout: Skin3DCutout,
    )

    private val skinCache = object : LruCache<String, RefCountedBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: RefCountedBitmap): Int =
            value.bitmap.allocationByteCount.coerceAtLeast(1)

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: RefCountedBitmap, newValue: RefCountedBitmap?) {
            oldValue.release()
        }
    }

    @Volatile
    private var manifestEntries: Map<String, Skin3DManifestEntry>? = null

    private fun parseCutoutArray(
        arr: org.json.JSONArray?,
        obj: JSONObject,
        prefix: String,
        defL: Double,
        defT: Double,
        defR: Double,
        defB: Double,
    ): Skin3DCutout {
        val c0 = arr?.optJSONObject(0)
        val l = c0?.optDouble("left", defL) ?: obj.optDouble("${prefix}Left", defL)
        val t = c0?.optDouble("top", defT) ?: obj.optDouble("${prefix}Top", defT)
        val r = c0?.optDouble("right", defR) ?: obj.optDouble("${prefix}Right", defR)
        val b = c0?.optDouble("bottom", defB) ?: obj.optDouble("${prefix}Bottom", defB)
        return Skin3DCutout(
            left = l.toFloat().coerceIn(0.01f, 0.45f),
            top = t.toFloat().coerceIn(0.01f, 0.45f),
            right = r.toFloat().coerceIn(0.55f, 0.99f),
            bottom = b.toFloat().coerceIn(0.25f, 0.98f),
        )
    }

    private fun getManifestEntries(context: Context): Map<String, Skin3DManifestEntry> {
        manifestEntries?.let { return it }
        synchronized(this) {
            manifestEntries?.let { return it }
            val parsed = runCatching {
                val raw = context.assets.open("skins3d/skins3d_manifest.json").bufferedReader().use { it.readText() }
                val root = JSONObject(raw)
                val arr = root.optJSONArray("skins") ?: return@runCatching emptyMap()
                val map = HashMap<String, Skin3DManifestEntry>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val plat = obj.optString("platform").trim().lowercase()
                    val style = obj.optString("style").trim().lowercase()
                    val assetFile = obj.optString("assetFile").trim()
                    if (plat.isEmpty() || style.isEmpty() || assetFile.isEmpty()) continue
                    val pFile = obj.optString("portraitAssetFile", obj.optString("portraitFile", assetFile)).trim()
                    val lFile = obj.optString("landscapeAssetFile", obj.optString("file", assetFile)).trim()
                    map["${plat}__${style}"] = Skin3DManifestEntry(
                        portraitAsset = "skins3d/${pFile.ifEmpty { assetFile }}",
                        landscapeAsset = "skins3d/${lFile.ifEmpty { assetFile }}",
                        portraitCutout = parseCutoutArray(obj.optJSONArray("cutouts"), obj, "portraitCutout", 0.0597, 0.1125, 0.9403, 0.41),
                        landscapeCutout = parseCutoutArray(obj.optJSONArray("landscapeCutouts"), obj, "cutout", 0.185, 0.08, 0.815, 0.92),
                    )
                }
                map.toMap()
            }.getOrDefault(emptyMap())
            if (parsed.isNotEmpty()) {
                manifestEntries = parsed
            }
            return parsed
        }
    }

    fun resolveStyleKey(skinId: GcwSkinId): String {
        val k = skinId.key.lowercase()
        return when {
            k.contains("white") || k.contains("platinum") || k.contains("silver") || k.contains("chrome") || k.contains("family") -> "pearl_white_3d"
            k.contains("blue") || k.contains("cobalt") || k.contains("emerald") || k.contains("aurora") || k.contains("cyber") -> "cobalt_matte_3d"
            k.contains("black") || k.contains("obsidian") || k.contains("carbon") || k.contains("steel") || k.contains("tigers") -> "obsidian_3d"
            k.contains("crystal") || k.contains("smoke") || k.contains("oled") || k.contains("indigo") || k.contains("style") -> "atomic_smoke_3d"
            else -> {
                val list = skinId.system?.let { GcwSkinId.forSystem(it).filter { s -> s != GcwSkinId.NONE } }.orEmpty()
                val idx = list.indexOf(skinId).coerceAtLeast(0)
                STYLES[idx % STYLES.size]
            }
        }
    }

    fun getCutout(context: Context, system: ConsoleSystem?, skinId: GcwSkinId, isLandscape: Boolean): Skin3DCutout {
        val targetSys = skinId.system ?: system ?: ConsoleSystem.GAMECUBE
        val platKey = targetSys.name.lowercase()
        val styleKey = resolveStyleKey(skinId)
        val entry = getManifestEntries(context)["${platKey}__${styleKey}"]
        return if (isLandscape) {
            entry?.landscapeCutout ?: Skin3DCutout(0.185f, 0.08f, 0.815f, 0.92f)
        } else {
            entry?.portraitCutout ?: Skin3DCutout(0.0597f, 0.1125f, 0.9403f, 0.41f)
        }
    }

    fun acquire3DSkinLease(
        context: Context,
        system: ConsoleSystem?,
        skinId: GcwSkinId,
        isLandscape: Boolean,
        maxW: Int,
        maxH: Int,
    ): BitmapLease? {
        if (skinId == GcwSkinId.NONE) return null
        val targetSys = skinId.system ?: system ?: ConsoleSystem.GAMECUBE
        val platKey = targetSys.name.lowercase()
        val styleKey = resolveStyleKey(skinId)
        val orient = if (isLandscape) "L" else "P"
        val cacheKey = "${platKey}_${styleKey}_${orient}_${maxW.coerceAtLeast(64)}x${maxH.coerceAtLeast(64)}"
        skinCache.get(cacheKey)?.let { existing ->
            if (existing.tryAcquire()) return BitmapLease(existing.bitmap.asImageBitmap(), existing)
        }

        val entry = getManifestEntries(context)["${platKey}__${styleKey}"]
        val candidates = if (isLandscape) {
            listOfNotNull(
                entry?.landscapeAsset,
                "skins3d/${platKey}/${styleKey}_landscape.webp",
                entry?.portraitAsset,
                "skins3d/${platKey}/${styleKey}.webp",
            ).distinct()
        } else {
            listOfNotNull(
                entry?.portraitAsset,
                "skins3d/${platKey}/${styleKey}.webp",
            ).distinct()
        }

        for (rel in candidates) {
            val rawBmp = runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.assets.open(rel).use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                val targetMax = maxOf(maxW, maxH).coerceIn(256, 2400)
                var sample = 1
                while ((bounds.outWidth / sample) > targetMax || (bounds.outHeight / sample) > targetMax) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.assets.open(rel).use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
            if (rawBmp != null) {
                val rc = RefCountedBitmap(rawBmp)
                if (rc.tryAcquire()) {
                    skinCache.put(cacheKey, rc)
                    return BitmapLease(rawBmp.asImageBitmap(), rc)
                }
                rc.release()
            }
        }
        return null
    }

    fun loadPortrait3DSkinBitmap(
        context: Context,
        system: ConsoleSystem?,
        skinId: GcwSkinId,
        maxW: Int,
        maxH: Int,
    ): ImageBitmap? = acquire3DSkinLease(context, system, skinId, isLandscape = false, maxW = maxW, maxH = maxH)?.imageBitmap
}

private fun DrawScope.drawSkin3DWebpFrame(
    bmp: ImageBitmap,
    cw: Int,
    ch: Int,
    screenRect: Rect,
    cutout: Skin3DRepository.Skin3DCutout,
    dimFactor: Float,
) {
    val bw = bmp.width.coerceAtLeast(4)
    val bh = bmp.height.coerceAtLeast(4)
    val cutL = cutout.left.coerceIn(0.01f, 0.45f)
    val cutR = cutout.right.coerceIn(0.55f, 0.99f)
    val cutT = cutout.top.coerceIn(0.01f, 0.45f)
    val cutB = cutout.bottom.coerceIn(0.25f, 0.98f)

    val srcCutL = (bw * cutL).roundToInt().coerceIn(4, bw / 2 - 4)
    val srcCutR = (bw * cutR).roundToInt().coerceIn(bw / 2 + 4, bw - 4)
    val srcCutT = (bh * cutT).roundToInt().coerceIn(4, bh / 2)
    val srcCutB = (bh * cutB).roundToInt().coerceIn(srcCutT + 4, bh - 4)

    val dstL = screenRect.left.roundToInt().coerceIn(0, cw)
    val dstR = screenRect.right.roundToInt().coerceIn(dstL, cw)
    val dstT = screenRect.top.roundToInt().coerceIn(0, ch)
    val dstB = screenRect.bottom.roundToInt().coerceIn(dstT, ch)
    val dstRightW = (cw - dstR).coerceAtLeast(0)
    val dstBotH = (ch - dstB).coerceAtLeast(0)
    val midDstW = (dstR - dstL).coerceAtLeast(0)
    val midSrcW = (srcCutR - srcCutL).coerceAtLeast(1)
    val midDstH = (dstB - dstT).coerceAtLeast(0)
    val midSrcH = (srcCutB - srcCutT).coerceAtLeast(1)

    val dimFilter = if (dimFactor < 0.999f) {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(dimFactor, dimFactor, dimFactor, 1f) })
    } else null

    drawRect(color = Color(0xFF06080E), size = Size(cw.toFloat(), ch.toFloat()))
    if (dstL > 0 && dstT > 0) drawImage(bmp, IntOffset.Zero, IntSize(srcCutL, srcCutT), IntOffset.Zero, IntSize(dstL, dstT), colorFilter = dimFilter)
    if (midDstW > 0 && dstT > 0) drawImage(bmp, IntOffset(srcCutL, 0), IntSize(midSrcW, srcCutT), IntOffset(dstL, 0), IntSize(midDstW, dstT), colorFilter = dimFilter)
    if (dstRightW > 0 && dstT > 0) drawImage(bmp, IntOffset(srcCutR, 0), IntSize((bw - srcCutR).coerceAtLeast(1), srcCutT), IntOffset(dstR, 0), IntSize(dstRightW, dstT), colorFilter = dimFilter)
    if (dstL > 0 && midDstH > 0) drawImage(bmp, IntOffset(0, srcCutT), IntSize(srcCutL, midSrcH), IntOffset(0, dstT), IntSize(dstL, midDstH), colorFilter = dimFilter)
    if (dstRightW > 0 && midDstH > 0) drawImage(bmp, IntOffset(srcCutR, srcCutT), IntSize((bw - srcCutR).coerceAtLeast(1), midSrcH), IntOffset(dstR, dstT), IntSize(dstRightW, midDstH), colorFilter = dimFilter)
    if (dstL > 0 && dstBotH > 0) drawImage(bmp, IntOffset(0, srcCutB), IntSize(srcCutL, (bh - srcCutB).coerceAtLeast(1)), IntOffset(0, dstB), IntSize(dstL, dstBotH), colorFilter = dimFilter)
    if (midDstW > 0 && dstBotH > 0) drawImage(bmp, IntOffset(srcCutL, srcCutB), IntSize(midSrcW, (bh - srcCutB).coerceAtLeast(1)), IntOffset(dstL, dstB), IntSize(midDstW, dstBotH), colorFilter = dimFilter)
    if (dstRightW > 0 && dstBotH > 0) drawImage(bmp, IntOffset(srcCutR, srcCutB), IntSize((bw - srcCutR).coerceAtLeast(1), (bh - srcCutB).coerceAtLeast(1)), IntOffset(dstR, dstB), IntSize(dstRightW, dstBotH), colorFilter = dimFilter)
    if (cw > ch && bw > bh * 1.3f && dstL > 16 && dstRightW > 16) {
        // Landscape 3D studio frames bake placeholder controls inside the rounded wing rails.
        // Mask only the interior with the clean brushed strip from the same wing (keeping outer borders, title plate, and bevel intact).
        val inOuter = (18f / 1600f)
        val inInner = (264f / 1600f)
        val srcStripT = (bh * 0.216f).roundToInt().coerceIn(0, bh - 2)
        val srcStripB = (bh * 0.283f).roundToInt().coerceIn(srcStripT + 2, bh)
        val srcStripH = (srcStripB - srcStripT).coerceAtLeast(1)
        val dstInT = ch * (22f / 900f)
        val dstInB = ch * (878f / 900f)
        val dstInH = dstInB - dstInT
        val dstInHInt = dstInH.roundToInt().coerceAtLeast(1)
        val dstInTInt = dstInT.roundToInt()
        val ry = ch * (36f / 900f)

        val lSrc0 = (bw * inOuter).roundToInt().coerceIn(0, srcCutL - 2)
        val lSrc1 = (bw * inInner).roundToInt().coerceIn(lSrc0 + 2, srcCutL)
        val lDst0 = dstL * (lSrc0.toFloat() / srcCutL.toFloat())
        val lDst1 = dstL * (lSrc1.toFloat() / srcCutL.toFloat())
        val lDstW = lDst1 - lDst0
        val lRx = dstL * ((36f / 1600f) * bw / srcCutL.toFloat())
        if (lDstW > 4f && dstInH > 4f && lSrc1 > lSrc0) {
            val lPath = Path().apply {
                addRoundRect(RoundRect(left = lDst0, top = dstInT, right = lDst1, bottom = dstInB, cornerRadius = CornerRadius(lRx, ry)))
            }
            clipPath(lPath) {
                drawImage(
                    bmp,
                    IntOffset(lSrc0, srcStripT),
                    IntSize(lSrc1 - lSrc0, srcStripH),
                    IntOffset(lDst0.roundToInt(), dstInTInt),
                    IntSize(lDstW.roundToInt().coerceAtLeast(1), dstInHInt),
                    colorFilter = dimFilter,
                )
            }
        }

        val srcRw = (bw - srcCutR).coerceAtLeast(1)
        val rSrc0 = (bw * (1f - inInner)).roundToInt().coerceIn(srcCutR, bw - 2)
        val rSrc1 = (bw * (1f - inOuter)).roundToInt().coerceIn(rSrc0 + 2, bw)
        val rDst0 = dstR + dstRightW * ((rSrc0 - srcCutR).toFloat() / srcRw.toFloat())
        val rDst1 = dstR + dstRightW * ((rSrc1 - srcCutR).toFloat() / srcRw.toFloat())
        val rDstW = rDst1 - rDst0
        val rRx = dstRightW * ((36f / 1600f) * bw / srcRw.toFloat())
        if (rDstW > 4f && dstInH > 4f && rSrc1 > rSrc0) {
            val rPath = Path().apply {
                addRoundRect(RoundRect(left = rDst0, top = dstInT, right = rDst1, bottom = dstInB, cornerRadius = CornerRadius(rRx, ry)))
            }
            clipPath(rPath) {
                drawImage(
                    bmp,
                    IntOffset(rSrc0, srcStripT),
                    IntSize(rSrc1 - rSrc0, srcStripH),
                    IntOffset(rDst0.roundToInt(), dstInTInt),
                    IntSize(rDstW.roundToInt().coerceAtLeast(1), dstInHInt),
                    colorFilter = dimFilter,
                )
            }
        }
    }
}

enum class GcwSkinId(
    val key: String,
    val system: ConsoleSystem?,
    @StringRes val labelRes: Int,
) {
    NONE("none", null, R.string.skin_none),

    // ==================== 1. NINTENDO GAMECUBE (10 models) ====================
    GC_INDIGO("gc_indigo", ConsoleSystem.GAMECUBE, R.string.skin_gc_indigo),
    GC_JET_BLACK("gc_jet_black", ConsoleSystem.GAMECUBE, R.string.skin_gc_jet_black),
    GC_PLATINUM("gc_platinum", ConsoleSystem.GAMECUBE, R.string.skin_gc_platinum),
    GC_SPICE_ORANGE("gc_spice_orange", ConsoleSystem.GAMECUBE, R.string.skin_gc_spice_orange),
    GC_EMERALD_BLUE("gc_emerald_blue", ConsoleSystem.GAMECUBE, R.string.skin_gc_emerald_blue),
    GC_SYMPHONIC_GREEN("gc_symphonic_green", ConsoleSystem.GAMECUBE, R.string.skin_gc_symphonic_green),
    GC_HANSHIN_TIGERS("gc_hanshin_tigers", ConsoleSystem.GAMECUBE, R.string.skin_gc_hanshin_tigers),
    GC_TRANSPARENT_CRYSTAL("gc_transparent_crystal", ConsoleSystem.GAMECUBE, R.string.skin_gc_transparent_crystal),
    GC_STORM_AURORA("gc_storm_aurora", ConsoleSystem.GAMECUBE, R.string.skin_gc_storm_aurora),
    GC_STORM_STYLE("gc_storm_style", ConsoleSystem.GAMECUBE, R.string.skin_gc_storm_style),

    // ==================== 2. PANASONIC Q (10 models) ====================
    PQ_BRUSHED_CHROME("pq_brushed_chrome", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_brushed_chrome),
    PQ_SL_GC10_SILVER("pq_sl_gc10_silver", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_sl_gc10_silver),
    PQ_TITANIUM_MIRROR("pq_titanium_mirror", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_titanium_mirror),
    PQ_OLED_BLUE("pq_oled_blue", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_oled_blue),
    PQ_DVD_OBSIDIAN("pq_dvd_obsidian", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_dvd_obsidian),
    PQ_PLATINUM_AUDIO("pq_platinum_audio", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_platinum_audio),
    PQ_GOLD_EDITION("pq_gold_edition", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_gold_edition),
    PQ_TRANSPARENT_CRYSTAL("pq_transparent_crystal", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_transparent_crystal),
    PQ_STORM_AURORA("pq_storm_aurora", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_storm_aurora),
    PQ_STORM_STYLE("pq_storm_style", ConsoleSystem.PANASONIC_Q, R.string.skin_pq_storm_style),

    // ==================== 3. NINTENDO WII (10 models) ====================
    WII_ARCTIC_WHITE("wii_arctic_white", ConsoleSystem.WII, R.string.skin_wii_arctic_white),
    WII_JET_BLACK("wii_jet_black", ConsoleSystem.WII, R.string.skin_wii_jet_black),
    WII_CRIMSON_RED("wii_crimson_red", ConsoleSystem.WII, R.string.skin_wii_crimson_red),
    WII_COBALT_BLUE("wii_cobalt_blue", ConsoleSystem.WII, R.string.skin_wii_cobalt_blue),
    WII_FAMILY_EDITION("wii_family_edition", ConsoleSystem.WII, R.string.skin_wii_family_edition),
    WII_MINI_RED_BLACK("wii_mini_red_black", ConsoleSystem.WII, R.string.skin_wii_mini_red_black),
    WII_GOLD_EDITION("wii_gold_edition", ConsoleSystem.WII, R.string.skin_wii_gold_edition),
    WII_TRANSPARENT_CRYSTAL("wii_transparent_crystal", ConsoleSystem.WII, R.string.skin_wii_transparent_crystal),
    WII_STORM_AURORA("wii_storm_aurora", ConsoleSystem.WII, R.string.skin_wii_storm_aurora),
    WII_STORM_STYLE("wii_storm_style", ConsoleSystem.WII, R.string.skin_wii_storm_style),

    // ==================== 4. SEGA TRIFORCE (10 models) ====================
    TRI_NAMCO_CAB("tri_namco_cab", ConsoleSystem.TRIFORCE, R.string.skin_tri_namco_cab),
    TRI_SEGA_VIRTUA("tri_sega_virtua", ConsoleSystem.TRIFORCE, R.string.skin_tri_sega_virtua),
    TRI_FZERO_AX_DELUXE("tri_fzero_ax_deluxe", ConsoleSystem.TRIFORCE, R.string.skin_tri_fzero_ax_deluxe),
    TRI_MARIO_KART_GP("tri_mario_kart_gp", ConsoleSystem.TRIFORCE, R.string.skin_tri_mario_kart_gp),
    TRI_CYBER_BLUE("tri_cyber_blue", ConsoleSystem.TRIFORCE, R.string.skin_tri_cyber_blue),
    TRI_STEEL_JVS("tri_steel_jvs", ConsoleSystem.TRIFORCE, R.string.skin_tri_steel_jvs),
    TRI_GOLD_EDITION("tri_gold_edition", ConsoleSystem.TRIFORCE, R.string.skin_tri_gold_edition),
    TRI_TRANSPARENT_CRYSTAL("tri_transparent_crystal", ConsoleSystem.TRIFORCE, R.string.skin_tri_transparent_crystal),
    TRI_STORM_AURORA("tri_storm_aurora", ConsoleSystem.TRIFORCE, R.string.skin_tri_storm_aurora),
    TRI_STORM_STYLE("tri_storm_style", ConsoleSystem.TRIFORCE, R.string.skin_tri_storm_style),

    // ==================== 5. NINTENDO WII BASED (10 models) ====================
    WIIB_TATSUNOKO_CAB("wiib_tatsunoko_cab", ConsoleSystem.WII_BASED, R.string.skin_wiib_tatsunoko_cab),
    WIIB_NAMCO_ARCADE("wiib_namco_arcade", ConsoleSystem.WII_BASED, R.string.skin_wiib_namco_arcade),
    WIIB_TAITO_TYPE_X("wiib_taito_type_x", ConsoleSystem.WII_BASED, R.string.skin_wiib_taito_type_x),
    WIIB_NEON_CRIMSON("wiib_neon_crimson", ConsoleSystem.WII_BASED, R.string.skin_wiib_neon_crimson),
    WIIB_COBALT_CAB("wiib_cobalt_cab", ConsoleSystem.WII_BASED, R.string.skin_wiib_cobalt_cab),
    WIIB_STEEL_CABINET("wiib_steel_cabinet", ConsoleSystem.WII_BASED, R.string.skin_wiib_steel_cabinet),
    WIIB_GOLD_EDITION("wiib_gold_edition", ConsoleSystem.WII_BASED, R.string.skin_wiib_gold_edition),
    WIIB_TRANSPARENT_CRYSTAL("wiib_transparent_crystal", ConsoleSystem.WII_BASED, R.string.skin_wiib_transparent_crystal),
    WIIB_STORM_AURORA("wiib_storm_aurora", ConsoleSystem.WII_BASED, R.string.skin_wiib_storm_aurora),
    WIIB_STORM_STYLE("wiib_storm_style", ConsoleSystem.WII_BASED, R.string.skin_wiib_storm_style);

    fun localizedLabel(@Suppress("UNUSED_PARAMETER") context: Context): String =
        StormGcwApplication.appString(labelRes)

    @Composable
    fun localizedLabel(): String = stringResource(labelRes)

    companion object {
        fun forSystem(system: ConsoleSystem): List<GcwSkinId> =
            entries.filter { it.system == system } + listOf(NONE)

        fun fromKey(key: String?, system: ConsoleSystem): GcwSkinId {
            val found = entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
            if (found == NONE) return NONE
            if (found != null && found.system == system) return found
            return entries.first { it.system == system }
        }
    }
}

private enum class HardwareShellForm {
    GAMECUBE,
    PANASONIC_Q,
    WII,
    TRIFORCE_CAB,
    WII_ARCADE,
    AURORA,
}

private data class SkinColors(
    val bodyTop: Color,
    val bodyBottom: Color,
    val bezelOuter: Color,
    val bezelInner: Color,
    val accent: Color,
    val secondaryTrim: Color,
    val brandText: Color,
    val powerLed: Color,
    val form: HardwareShellForm,
    val translucent: Boolean = false,
    val metallic: Boolean = false,
    val title: String,
)

private fun resolvePalette(id: GcwSkinId): SkinColors = when (id) {
    // 1. NINTENDO GAMECUBE
    GcwSkinId.GC_INDIGO -> SkinColors(Color(0xFF5B4CB2), Color(0xFF392D7A), Color(0xFF231D4B), Color(0xFF100E1C), Color(0xFF8B5CF6), Color(0xFFA78BFA), Color(0xFFF5F3FF), Color(0xFFFB923C), HardwareShellForm.GAMECUBE, false, false, "NINTENDO GAMECUBE")
    GcwSkinId.GC_JET_BLACK -> SkinColors(Color(0xFF20222A), Color(0xFF0E1015), Color(0xFF3A3F4D), Color(0xFF0B0C10), Color(0xFF8B5CF6), Color(0xFF64748B), Color(0xFFF8FAFC), Color(0xFFEF4444), HardwareShellForm.GAMECUBE, false, false, "GAMECUBE JET BLACK")
    GcwSkinId.GC_PLATINUM -> SkinColors(Color(0xFFDCE1EA), Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF141821), Color(0xFF8B5CF6), Color(0xFFCBD5E1), Color(0xFFF8FAFC), Color(0xFF38BDF8), HardwareShellForm.GAMECUBE, false, true, "GAMECUBE PLATINUM")
    GcwSkinId.GC_SPICE_ORANGE -> SkinColors(Color(0xFFF97316), Color(0xFFC2410C), Color(0xFF431407), Color(0xFF1A0A04), Color(0xFFFDBA74), Color(0xFFEA580C), Color(0xFFFFF7ED), Color(0xFFFACC15), HardwareShellForm.GAMECUBE, false, false, "GAMECUBE SPICE ORANGE")
    GcwSkinId.GC_EMERALD_BLUE -> SkinColors(Color(0xFF0D9488), Color(0xFF115E59), Color(0xFF134E4A), Color(0xFF071E1C), Color(0xFF5EEAD4), Color(0xFF14B8A6), Color(0xFFF0FDFA), Color(0xFF2DD4BF), HardwareShellForm.GAMECUBE, false, false, "GAMECUBE EMERALD BLUE")
    GcwSkinId.GC_SYMPHONIC_GREEN -> SkinColors(Color(0xFF6EE7B7), Color(0xFF059669), Color(0xFF064E3B), Color(0xFF061E16), Color(0xFFA7F3D0), Color(0xFF34D399), Color(0xFFECFDF5), Color(0xFF22C55E), HardwareShellForm.GAMECUBE, false, false, "SYMPHONIC GREEN GC")
    GcwSkinId.GC_HANSHIN_TIGERS -> SkinColors(Color(0xFF18181B), Color(0xFF09090B), Color(0xFFFACC15), Color(0xFF121006), Color(0xFFFACC15), Color(0xFFFFFFFF), Color(0xFFFEF08A), Color(0xFFFACC15), HardwareShellForm.GAMECUBE, false, false, "HANSHIN TIGERS GC")
    GcwSkinId.GC_TRANSPARENT_CRYSTAL -> SkinColors(Color(0xFFA78BFA), Color(0xFF6D28D9), Color(0xFFC4B5FD), Color(0xFF130D24), Color(0xFFDDD6FE), Color(0xFF7C3AED), Color(0xFFF5F3FF), Color(0xFFC084FC), HardwareShellForm.GAMECUBE, true, false, "GAMECUBE CRYSTAL")
    GcwSkinId.GC_STORM_AURORA -> SkinColors(Color(0xFF140F2D), Color(0xFF060412), Color(0xFF8B5CF6), Color(0xFF090718), Color(0xFF00E5FF), Color(0xFF8B5CF6), Color(0xFFF5F3FF), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM GC AURORA")
    GcwSkinId.GC_STORM_STYLE -> SkinColors(Color(0xFF1B102E), Color(0xFF090512), Color(0xFFC084FC), Color(0xFF0D071A), Color(0xFFEC4899), Color(0xFF8B5CF6), Color(0xFFFDF4FF), Color(0xFFEC4899), HardwareShellForm.AURORA, false, false, "STORM STYLE GC")

    // 2. PANASONIC Q
    GcwSkinId.PQ_BRUSHED_CHROME -> SkinColors(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF334155), Color(0xFF0F172A), Color(0xFF38BDF8), Color(0xFFCBD5E1), Color(0xFFF8FAFC), Color(0xFF38BDF8), HardwareShellForm.PANASONIC_Q, false, true, "PANASONIC Q")
    GcwSkinId.PQ_SL_GC10_SILVER -> SkinColors(Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF1E293B), Color(0xFF090D16), Color(0xFF60A5FA), Color(0xFF475569), Color(0xFFF1F5F9), Color(0xFF3B82F6), HardwareShellForm.PANASONIC_Q, false, true, "PANASONIC SL-GC10")
    GcwSkinId.PQ_TITANIUM_MIRROR -> SkinColors(Color(0xFF9CA3AF), Color(0xFF4B5563), Color(0xFF1F2937), Color(0xFF090B10), Color(0xFFA78BFA), Color(0xFF6B7280), Color(0xFFF9FAFB), Color(0xFF38BDF8), HardwareShellForm.PANASONIC_Q, false, true, "PANASONIC Q TITANIUM")
    GcwSkinId.PQ_OLED_BLUE -> SkinColors(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF00E5FF), Color(0xFF070B14), Color(0xFF00E5FF), Color(0xFF38BDF8), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.PANASONIC_Q, false, true, "PANASONIC Q OLED")
    GcwSkinId.PQ_DVD_OBSIDIAN -> SkinColors(Color(0xFF18181B), Color(0xFF09090B), Color(0xFF52525B), Color(0xFF070709), Color(0xFF38BDF8), Color(0xFF27272A), Color(0xFFFAFAFA), Color(0xFF22C55E), HardwareShellForm.PANASONIC_Q, false, true, "PANASONIC Q OBSIDIAN")
    GcwSkinId.PQ_PLATINUM_AUDIO -> SkinColors(Color(0xFFF1F5F9), Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF111827), Color(0xFF22D3EE), Color(0xFFCBD5E1), Color(0xFFF8FAFC), Color(0xFF22D3EE), HardwareShellForm.PANASONIC_Q, false, true, "PANASONIC Q HI-FI")
    GcwSkinId.PQ_GOLD_EDITION -> SkinColors(Color(0xFFF6D365), Color(0xFFB48119), Color(0xFF78350F), Color(0xFF1C1406), Color(0xFFFEF08A), Color(0xFFD97706), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.PANASONIC_Q, false, true, "PANASONIC Q GOLD")
    GcwSkinId.PQ_TRANSPARENT_CRYSTAL -> SkinColors(Color(0xFF7DD3FC), Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFF071A2B), Color(0xFFBAE6FD), Color(0xFF0369A1), Color(0xFFF0F9FF), Color(0xFF38BDF8), HardwareShellForm.PANASONIC_Q, true, false, "PANASONIC Q CRYSTAL")
    GcwSkinId.PQ_STORM_AURORA -> SkinColors(Color(0xFF0C1829), Color(0xFF040912), Color(0xFF38BDF8), Color(0xFF060E1A), Color(0xFF00E5FF), Color(0xFF8B5CF6), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM PANASONIC Q")
    GcwSkinId.PQ_STORM_STYLE -> SkinColors(Color(0xFF121828), Color(0xFF060810), Color(0xFF00E5FF), Color(0xFF080D18), Color(0xFF22D3EE), Color(0xFFEC4899), Color(0xFFF0F9FF), Color(0xFF22D3EE), HardwareShellForm.AURORA, false, false, "STORM STYLE Q")

    // 3. NINTENDO WII
    GcwSkinId.WII_ARCTIC_WHITE -> SkinColors(Color(0xFFF8FAFC), Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF141820), Color(0xFF38BDF8), Color(0xFF94A3B8), Color(0xFFF8FAFC), Color(0xFF00E5FF), HardwareShellForm.WII, false, false, "NINTENDO WII")
    GcwSkinId.WII_JET_BLACK -> SkinColors(Color(0xFF1E222B), Color(0xFF0A0C12), Color(0xFF334155), Color(0xFF090B10), Color(0xFF38BDF8), Color(0xFF475569), Color(0xFFF8FAFC), Color(0xFF38BDF8), HardwareShellForm.WII, false, false, "NINTENDO WII BLACK")
    GcwSkinId.WII_CRIMSON_RED -> SkinColors(Color(0xFFDC2626), Color(0xFF7F1D1D), Color(0xFF1E293B), Color(0xFF14090B), Color(0xFFFCA5A5), Color(0xFF991B1B), Color(0xFFFEF2F2), Color(0xFF38BDF8), HardwareShellForm.WII, false, false, "WII MARIO 25TH RED")
    GcwSkinId.WII_COBALT_BLUE -> SkinColors(Color(0xFF2563EB), Color(0xFF1E3A8A), Color(0xFF0F172A), Color(0xFF081024), Color(0xFF93C5FD), Color(0xFF1D4ED8), Color(0xFFEFF6FF), Color(0xFF38BDF8), HardwareShellForm.WII, false, false, "WII COBALT BLUE")
    GcwSkinId.WII_FAMILY_EDITION -> SkinColors(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF334155), Color(0xFF0F172A), Color(0xFF22D3EE), Color(0xFF475569), Color(0xFFF8FAFC), Color(0xFF22D3EE), HardwareShellForm.WII, false, false, "WII FAMILY EDITION")
    GcwSkinId.WII_MINI_RED_BLACK -> SkinColors(Color(0xFFB91C1C), Color(0xFF18181B), Color(0xFF27272A), Color(0xFF09090B), Color(0xFFEF4444), Color(0xFF18181B), Color(0xFFFEF2F2), Color(0xFF22C55E), HardwareShellForm.WII, false, false, "NINTENDO WII MINI")
    GcwSkinId.WII_GOLD_EDITION -> SkinColors(Color(0xFFFDE047), Color(0xFFB45309), Color(0xFF78350F), Color(0xFF1E1408), Color(0xFFFEF08A), Color(0xFFD97706), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.WII, false, true, "WII GOLD EDITION")
    GcwSkinId.WII_TRANSPARENT_CRYSTAL -> SkinColors(Color(0xFF93C5FD), Color(0xFF3B82F6), Color(0xFF60A5FA), Color(0xFF0F172A), Color(0xFFBAE6FD), Color(0xFF1D4ED8), Color(0xFFE0F2FE), Color(0xFF38BDF8), HardwareShellForm.WII, true, false, "WII CRYSTAL EDITION")
    GcwSkinId.WII_STORM_AURORA -> SkinColors(Color(0xFF0B1628), Color(0xFF040812), Color(0xFF00E5FF), Color(0xFF070C16), Color(0xFF00E5FF), Color(0xFF22C55E), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM WII AURORA")
    GcwSkinId.WII_STORM_STYLE -> SkinColors(Color(0xFF111827), Color(0xFF030712), Color(0xFF38BDF8), Color(0xFF080D18), Color(0xFF8B5CF6), Color(0xFF00E5FF), Color(0xFFF0F9FF), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM STYLE WII")

    // 4. SEGA TRIFORCE
    GcwSkinId.TRI_NAMCO_CAB -> SkinColors(Color(0xFF1E3A8A), Color(0xFF0F172A), Color(0xFFF59E0B), Color(0xFF090D16), Color(0xFFFACC15), Color(0xFF2563EB), Color(0xFFFEF3C7), Color(0xFFF59E0B), HardwareShellForm.TRIFORCE_CAB, false, false, "SEGA TRIFORCE CAB")
    GcwSkinId.TRI_SEGA_VIRTUA -> SkinColors(Color(0xFF0284C7), Color(0xFF0369A1), Color(0xFF0F172A), Color(0xFF07131E), Color(0xFF7DD3FC), Color(0xFF38BDF8), Color(0xFFF0F9FF), Color(0xFF38BDF8), HardwareShellForm.TRIFORCE_CAB, false, false, "VIRTUA STRIKER 4")
    GcwSkinId.TRI_FZERO_AX_DELUXE -> SkinColors(Color(0xFFDC2626), Color(0xFF7F1D1D), Color(0xFF18181B), Color(0xFF100709), Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFFFEF2F2), Color(0xFFFACC15), HardwareShellForm.TRIFORCE_CAB, false, false, "F-ZERO AX DELUXE")
    GcwSkinId.TRI_MARIO_KART_GP -> SkinColors(Color(0xFF2563EB), Color(0xFF1D4ED8), Color(0xFFEF4444), Color(0xFF0C1224), Color(0xFFFACC15), Color(0xFFEF4444), Color(0xFFF8FAFC), Color(0xFF22C55E), HardwareShellForm.TRIFORCE_CAB, false, false, "MARIO KART GP")
    GcwSkinId.TRI_CYBER_BLUE -> SkinColors(Color(0xFF0F172A), Color(0xFF020617), Color(0xFF00E5FF), Color(0xFF050B16), Color(0xFF00E5FF), Color(0xFF3B82F6), Color(0xFFE0F2FE), Color(0xFF00E5FF), HardwareShellForm.TRIFORCE_CAB, false, false, "TRIFORCE CYBER BLUE")
    GcwSkinId.TRI_STEEL_JVS -> SkinColors(Color(0xFF94A3B8), Color(0xFF475569), Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFFE2E8F0), Color(0xFF334155), Color(0xFFF8FAFC), Color(0xFF22C55E), HardwareShellForm.TRIFORCE_CAB, false, true, "TRIFORCE STEEL JVS")
    GcwSkinId.TRI_GOLD_EDITION -> SkinColors(Color(0xFFFACC15), Color(0xFFA16207), Color(0xFF422006), Color(0xFF1C1004), Color(0xFFFEF08A), Color(0xFF854D0E), Color(0xFFFEF9C3), Color(0xFFFACC15), HardwareShellForm.TRIFORCE_CAB, false, true, "TRIFORCE GOLD")
    GcwSkinId.TRI_TRANSPARENT_CRYSTAL -> SkinColors(Color(0xFF67E8F9), Color(0xFF0891B2), Color(0xFF22D3EE), Color(0xFF082026), Color(0xFFA5F3FC), Color(0xFF0E7490), Color(0xFFECFEFF), Color(0xFF22D3EE), HardwareShellForm.TRIFORCE_CAB, true, false, "TRIFORCE CRYSTAL")
    GcwSkinId.TRI_STORM_AURORA -> SkinColors(Color(0xFF0B1426), Color(0xFF040710), Color(0xFF38BDF8), Color(0xFF070C18), Color(0xFFF59E0B), Color(0xFF38BDF8), Color(0xFFE0F2FE), Color(0xFF38BDF8), HardwareShellForm.AURORA, false, false, "STORM TRIFORCE")
    GcwSkinId.TRI_STORM_STYLE -> SkinColors(Color(0xFF1A0F24), Color(0xFF08040E), Color(0xFFEC4899), Color(0xFF0C0512), Color(0xFFEC4899), Color(0xFFFACC15), Color(0xFFFDF2F8), Color(0xFFEC4899), HardwareShellForm.AURORA, false, false, "STORM STYLE TRIFORCE")

    // 5. NINTENDO WII BASED
    GcwSkinId.WIIB_TATSUNOKO_CAB -> SkinColors(Color(0xFF4C1D95), Color(0xFF2E1065), Color(0xFFF43F5E), Color(0xFF110722), Color(0xFFF43F5E), Color(0xFFA855F7), Color(0xFFFAF5FF), Color(0xFFF43F5E), HardwareShellForm.WII_ARCADE, false, false, "WII ARCADE CABINET")
    GcwSkinId.WIIB_NAMCO_ARCADE -> SkinColors(Color(0xFFEA580C), Color(0xFF9A3412), Color(0xFF1E293B), Color(0xFF140904), Color(0xFFFDBA74), Color(0xFFC2410C), Color(0xFFFFF7ED), Color(0xFFFB923C), HardwareShellForm.WII_ARCADE, false, false, "WII NAMCO ARCADE")
    GcwSkinId.WIIB_TAITO_TYPE_X -> SkinColors(Color(0xFF27272A), Color(0xFF18181B), Color(0xFF10B981), Color(0xFF090C0B), Color(0xFF34D399), Color(0xFF059669), Color(0xFFECFDF5), Color(0xFF10B981), HardwareShellForm.WII_ARCADE, false, true, "WII ARCADE PRO")
    GcwSkinId.WIIB_NEON_CRIMSON -> SkinColors(Color(0xFF991B1B), Color(0xFF450A0A), Color(0xFFEF4444), Color(0xFF160507), Color(0xFFFCA5A5), Color(0xFFDC2626), Color(0xFFFFF1F2), Color(0xFFEF4444), HardwareShellForm.WII_ARCADE, false, false, "WII ARCADE CRIMSON")
    GcwSkinId.WIIB_COBALT_CAB -> SkinColors(Color(0xFF1E3A8A), Color(0xFF0F172A), Color(0xFF38BDF8), Color(0xFF081020), Color(0xFF7DD3FC), Color(0xFF2563EB), Color(0xFFF0F9FF), Color(0xFF38BDF8), HardwareShellForm.WII_ARCADE, false, false, "WII ARCADE COBALT")
    GcwSkinId.WIIB_STEEL_CABINET -> SkinColors(Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF334155), Color(0xFF0F172A), Color(0xFF94A3B8), Color(0xFF475569), Color(0xFFF8FAFC), Color(0xFF22C55E), HardwareShellForm.WII_ARCADE, false, true, "WII STEEL CABINET")
    GcwSkinId.WIIB_GOLD_EDITION -> SkinColors(Color(0xFFFCD34D), Color(0xFFB45309), Color(0xFF78350F), Color(0xFF1E1408), Color(0xFFFEF08A), Color(0xFF92400E), Color(0xFFFEF9C3), Color(0xFF22C55E), HardwareShellForm.WII_ARCADE, false, true, "WII ARCADE GOLD")
    GcwSkinId.WIIB_TRANSPARENT_CRYSTAL -> SkinColors(Color(0xFF6EE7B7), Color(0xFF059669), Color(0xFF34D399), Color(0xFF062018), Color(0xFFA7F3D0), Color(0xFF047857), Color(0xFFECFDF5), Color(0xFF34D399), HardwareShellForm.WII_ARCADE, true, false, "WII ARCADE CRYSTAL")
    GcwSkinId.WIIB_STORM_AURORA -> SkinColors(Color(0xFF0A1D18), Color(0xFF040B09), Color(0xFF00E5FF), Color(0xFF06100E), Color(0xFF10B981), Color(0xFF00E5FF), Color(0xFFECFDF5), Color(0xFF00E5FF), HardwareShellForm.AURORA, false, false, "STORM WII ARCADE")
    GcwSkinId.WIIB_STORM_STYLE -> SkinColors(Color(0xFF18102C), Color(0xFF090612), Color(0xFFA855F7), Color(0xFF0B0714), Color(0xFF22C55E), Color(0xFFA855F7), Color(0xFFFDF4FF), Color(0xFF22C55E), HardwareShellForm.AURORA, false, false, "STORM STYLE WII ARCADE")

    GcwSkinId.NONE -> SkinColors(Color.Black, Color.Black, Color.Black, Color.Black, Color.Black, Color.Black, Color.White, Color.Green, HardwareShellForm.GAMECUBE, false, false, "")
}

fun computeGameViewportRect(
    containerW: Int,
    containerH: Int,
    nativeW: Int,
    nativeH: Int,
    skinId: GcwSkinId,
    aspectMode: Int,
    customScreen: ScreenRectConfig? = null,
    safeLeftPx: Float = 0f,
    safeTopPx: Float = 0f,
    safeRightPx: Float = 0f,
    safeBottomPx: Float = 0f,
    system: ConsoleSystem = skinId.system ?: ConsoleSystem.GAMECUBE,
    widescreen169: Boolean = (system == ConsoleSystem.WII || system == ConsoleSystem.WII_BASED),
): Rect {
    val rotated = customScreen != null && (customScreen.rotationDeg == 90 || customScreen.rotationDeg == 270)
    val srcW = (if (rotated) nativeH else nativeW).coerceAtLeast(64).toFloat()
    val srcH = (if (rotated) nativeW else nativeH).coerceAtLeast(64).toFloat()
    val isWiiPlatform = system == ConsoleSystem.WII || system == ConsoleSystem.WII_BASED
    val dar = if (isWiiPlatform || widescreen169) (16f / 9f) else (4f / 3f)
    val srcAspect = if ((customScreen?.aspectMode ?: aspectMode) == 0) {
        if (rotated) (1f / dar) else dar
    } else {
        srcW / srcH
    }
    val cw = (containerW.toFloat() - safeLeftPx - safeRightPx).coerceAtLeast(64f)
    val ch = (containerH.toFloat() - safeTopPx - safeBottomPx).coerceAtLeast(64f)
    val originX = safeLeftPx
    val originY = safeTopPx
    val isLandscape = containerW > containerH

    if (customScreen != null && (customScreen.useCustom || customScreen.screenPreset == 4)) {
        val boxW = cw * customScreen.widthFraction.coerceIn(0.20f, 1.0f)
        val boxH = ch * customScreen.heightFraction.coerceIn(0.20f, 1.0f)
        var targetW: Float
        var targetH: Float
        when (customScreen.aspectMode) {
            2, 3 -> {
                targetW = boxW
                targetH = boxH
            }
            1 -> {
                val intScale = minOf((boxW / srcW).toInt(), (boxH / srcH).toInt()).coerceAtLeast(1)
                targetW = srcW * intScale
                targetH = srcH * intScale
            }
            else -> {
                if (boxW / boxH > srcAspect) {
                    targetH = boxH
                    targetW = targetH * srcAspect
                } else {
                    targetW = boxW
                    targetH = targetW / srcAspect
                }
            }
        }
        val cx = cw * customScreen.centerX.coerceIn(0.05f, 0.95f)
        val cy = ch * customScreen.centerY.coerceIn(0.05f, 0.95f)
        val left = originX + (cx - targetW / 2f).coerceIn(0f, (cw - targetW).coerceAtLeast(0f))
        val top = originY + (cy - targetH / 2f).coerceIn(0f, (ch - targetH).coerceAtLeast(0f))
        return Rect(left, top, left + targetW, top + targetH)
    }

    val preset = customScreen?.screenPreset ?: 0
    val effAspect = customScreen?.aspectMode ?: aspectMode

    if (preset == 2 || (skinId == GcwSkinId.NONE && effAspect == 2)) {
        return Rect(0f, 0f, containerW.toFloat().coerceAtLeast(1f), containerH.toFloat().coerceAtLeast(1f))
    }

    if (preset == 1) {
        val maxFitW = if (isLandscape) containerW.toFloat().coerceAtLeast(64f) else cw * 0.96f
        val maxFitH = if (isLandscape) containerH.toFloat().coerceAtLeast(64f) else ch * 0.44f
        var targetW: Float
        var targetH: Float
        if (maxFitW / maxFitH > srcAspect) {
            targetH = maxFitH
            targetW = targetH * srcAspect
        } else {
            targetW = maxFitW
            targetH = targetW / srcAspect
        }
        if (effAspect == 1) {
            val intScale = minOf((targetW / srcW).toInt(), (targetH / srcH).toInt()).coerceAtLeast(1)
            targetW = srcW * intScale
            targetH = srcH * intScale
        }
        val left = if (isLandscape) (containerW.toFloat() - targetW) / 2f else originX + (cw - targetW) / 2f
        val top = if (isLandscape) (containerH.toFloat() - targetH) / 2f else originY + (ch * 0.105f).coerceAtMost((ch - targetH) / 2f)
        return Rect(left, top, left + targetW, top + targetH)
    }

    if (skinId == GcwSkinId.NONE) {
        val availW = if (isLandscape) containerW.toFloat().coerceAtLeast(64f) else cw * 0.94f
        val availH = if (isLandscape) containerH.toFloat().coerceAtLeast(64f) else ch * 0.43f
        var targetW: Float
        var targetH: Float
        if (availW / availH > srcAspect) {
            targetH = availH
            targetW = targetH * srcAspect
        } else {
            targetW = availW
            targetH = targetW / srcAspect
        }
        if (effAspect == 1) {
            val intScale = minOf((targetW / srcW).toInt(), (targetH / srcH).toInt()).coerceAtLeast(1)
            targetW = srcW * intScale
            targetH = srcH * intScale
        }
        val left = if (isLandscape) (containerW.toFloat() - targetW) / 2f else originX + (cw - targetW) / 2f
        val top = if (isLandscape) (containerH.toFloat() - targetH) / 2f else originY + (ch * 0.095f).coerceAtLeast(24f)
        return Rect(left, top, left + targetW, top + targetH)
    }

    if (preset == 3) {
        val maxIntW = cw * (if (isLandscape) 0.64f else 0.94f)
        val maxIntH = ch * (if (isLandscape) 0.88f else 0.45f)
        val intScale = minOf((maxIntW / srcW).toInt(), (maxIntH / srcH).toInt()).coerceAtLeast(1)
        val targetW = srcW * intScale
        val targetH = srcH * intScale
        val left = originX + (cw - targetW) / 2f
        val top = originY + if (isLandscape) (ch - targetH) / 2f else (ch * 0.115f).coerceAtLeast(24f)
        return Rect(left, top, left + targetW, top + targetH)
    }

    val availW = cw * (if (isLandscape) 0.58f else 0.78f)
    val availH = ch * (if (isLandscape) 0.74f else 0.41f)
    var targetW: Float
    var targetH: Float
    if (availW / availH > srcAspect) {
        targetH = availH
        targetW = targetH * srcAspect
    } else {
        targetW = availW
        targetH = targetW / srcAspect
    }
    if (effAspect == 1) {
        val intScale = minOf((targetW / srcW).toInt(), (targetH / srcH).toInt()).coerceAtLeast(1)
        targetW = srcW * intScale
        targetH = srcH * intScale
    }
    val left = originX + (cw - targetW) / 2f
    val top = originY + if (isLandscape) (ch - targetH) / 2f else (ch * 0.125f).coerceAtLeast(28f)
    return Rect(left, top, left + targetW, top + targetH)
}

@Composable
fun ConsoleSkinOverlayView(
    skinId: GcwSkinId,
    screenRect: Rect,
    dimmingPercent: Int = 100,
    modifier: Modifier = Modifier,
    system: ConsoleSystem? = skinId.system,
) {
    if (skinId == GcwSkinId.NONE) return
    val context = LocalContext.current
    val palette = remember(skinId) { resolvePalette(skinId) }
    val dimFactor = (dimmingPercent.coerceIn(30, 100) / 100f)
    val dimAlpha = (1f - dimFactor).coerceIn(0f, 0.70f)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wInt = constraints.maxWidth
        val hInt = constraints.maxHeight
        if (wInt <= 1 || hInt <= 1) return@BoxWithConstraints
        val isLandscape = wInt >= hInt

        val loadResult by produceState<Triple<Skin3DRepository.BitmapLease?, Skin3DRepository.Skin3DCutout?, Boolean>>(
            initialValue = Triple(null, null, false),
            skinId, system, isLandscape, wInt, hInt,
        ) {
            value = withContext(Dispatchers.IO) {
                val lease = Skin3DRepository.acquire3DSkinLease(context, system, skinId, isLandscape, wInt, hInt)
                val cut = Skin3DRepository.getCutout(context, system, skinId, isLandscape)
                Triple(lease, cut, true)
            }
        }
        val skinLease = loadResult.first
        val activeWebp = skinLease?.imageBitmap
        val skinCutout = loadResult.second ?: Skin3DRepository.Skin3DCutout(0.0597f, 0.1125f, 0.9403f, 0.41f)
        val loadReady = loadResult.third

        DisposableEffect(skinLease) {
            onDispose { skinLease?.close() }
        }

        var cachedBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
        var renderedW by remember { mutableIntStateOf(0) }
        var renderedH by remember { mutableIntStateOf(0) }

        LaunchedEffect(wInt, hInt, skinId, screenRect, dimmingPercent, loadReady, activeWebp, skinCutout) {
            if (!loadReady) return@LaunchedEffect
            if (renderedW != 0 && (renderedW != wInt || renderedH != hInt)) {
                kotlinx.coroutines.delay(45L)
            }
            val built = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val imageBitmap = ImageBitmap(wInt, hInt, ImageBitmapConfig.Argb8888)
                val offscreenCanvas = ComposeCanvas(imageBitmap)
                val drawScope = CanvasDrawScope()
                drawScope.draw(
                    density = density,
                    layoutDirection = layoutDirection,
                    canvas = offscreenCanvas,
                    size = Size(wInt.toFloat(), hInt.toFloat()),
                ) {
                    val w = size.width
                    val h = size.height
                    val holePath = Path().apply {
                        addRoundRect(RoundRect(rect = screenRect, cornerRadius = CornerRadius(6f, 6f)))
                    }
                    clipPath(holePath, clipOp = ClipOp.Difference) {
                        if (activeWebp != null) {
                            drawSkin3DWebpFrame(activeWebp, wInt, hInt, screenRect, skinCutout, dimFactor)
                        } else {
                            drawNesHardwareChassis(w, h, screenRect, palette, dimFactor)
                        }
                    }
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.85f),
                        topLeft = Offset(screenRect.left - 2.5f, screenRect.top - 2.5f),
                        size = Size(screenRect.width + 5f, screenRect.height + 5f),
                        cornerRadius = CornerRadius(8f, 8f),
                        style = Stroke(width = 3.5f),
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f * dimFactor),
                        topLeft = Offset(screenRect.left - 4f, screenRect.top - 4f),
                        size = Size(screenRect.width + 8f, screenRect.height + 8f),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 1.2f),
                    )
                }
                imageBitmap.prepareToDraw()
                imageBitmap
            }
            cachedBitmap = built
            renderedW = wInt
            renderedH = hInt
        }

        val activeBmp = cachedBitmap
        if (activeBmp != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dw = size.width.roundToInt().coerceAtLeast(1)
                val dh = size.height.roundToInt().coerceAtLeast(1)
                if (activeBmp.width == dw && activeBmp.height == dh) {
                    drawImage(activeBmp)
                } else {
                    drawImage(activeBmp, dstSize = IntSize(dw, dh))
                }
            }
        }
    }
}

private fun DrawScope.drawNesHardwareChassis(
    w: Float,
    h: Float,
    screenRect: Rect,
    p: SkinColors,
    dim: Float,
) {
    drawRect(
        brush = Brush.verticalGradient(listOf(p.bodyTop.scaleRgb(dim), p.bodyBottom.scaleRgb(dim))),
        size = Size(w, h),
    )
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (p.metallic) 0.28f else 0.14f) * dim),
                Color.Transparent,
                Color.Black.copy(alpha = 0.26f),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
        size = Size(w, h),
    )
    if (p.metallic) {
        for (i in 0 until 24) {
            val y = (h / 24f) * i
            drawLine(
                color = Color.White.copy(alpha = (if (i % 3 == 0) 0.055f else 0.025f) * dim),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.4f,
            )
        }
    }
    if (p.translucent) {
        val traceCol = Color(0xFFD4AF37).copy(alpha = 0.16f * dim)
        drawRoundRect(
            color = Color(0xFF0A241A).copy(alpha = 0.20f * dim),
            topLeft = Offset(w * 0.07f, h * 0.06f),
            size = Size(w * 0.86f, h * 0.88f),
            cornerRadius = CornerRadius(16f, 16f),
        )
        for (i in 1..6) {
            val y = h * (0.12f * i)
            drawLine(traceCol, Offset(w * 0.10f, y), Offset(w * 0.90f, y), 1.4f)
        }
    }

    // Outer 3D molded bevel
    val edgeInset = (minOf(w, h) * 0.018f).coerceIn(4f, 12f)
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f * dim), Color.Black.copy(alpha = 0.38f))),
        topLeft = Offset(edgeInset, edgeInset),
        size = Size(w - edgeInset * 2f, h - edgeInset * 2f),
        cornerRadius = CornerRadius(24f, 24f),
        style = Stroke(width = 2.4f),
    )

    // Form-specific 3D hardware sculpting
    when (p.form) {
        HardwareShellForm.GAMECUBE -> {
            // GameCube signature front controller port bays & top disc lid circle
            val stripeW = (w * 0.14f).coerceIn(28f, 68f)
            drawRect(
                color = Color(0xFF141224).copy(alpha = 0.55f * dim),
                topLeft = Offset(w * 0.10f, 0f),
                size = Size(stripeW, h),
            )
            for (i in 0..3) {
                drawCircle(p.accent.copy(alpha = 0.72f * dim), 4.5f, Offset(w * 0.12f + i * 16f, h * 0.045f))
            }
        }
        HardwareShellForm.PANASONIC_Q -> {
            // Panasonic Q brushed-chrome top DVD drive slot & glowing blue OLED bar
            drawRect(
                color = p.secondaryTrim.copy(alpha = 0.35f * dim),
                topLeft = Offset(0f, 0f),
                size = Size(w, (h * 0.055f).coerceIn(14f, 34f)),
            )
            drawLine(p.accent.copy(alpha = 0.85f * dim), Offset(w * 0.08f, h * 0.062f), Offset(w * 0.92f, h * 0.062f), 3.0f)
        }
        HardwareShellForm.WII -> {
            // Nintendo Wii slot-loading disc blue LED rail
            drawLine(p.accent.copy(alpha = 0.85f * dim), Offset(w * 0.08f, h * 0.048f), Offset(w * 0.92f, h * 0.048f), 3.0f)
            drawLine(p.secondaryTrim.copy(alpha = 0.65f * dim), Offset(w * 0.12f, h * 0.062f), Offset(w * 0.88f, h * 0.062f), 2.0f)
        }
        HardwareShellForm.TRIFORCE_CAB, HardwareShellForm.WII_ARCADE -> {
            val marqueeH = (h * 0.055f).coerceIn(16f, 36f)
            drawRect(
                brush = Brush.horizontalGradient(listOf(p.accent.copy(alpha = 0.25f * dim), p.accent.copy(alpha = 0.65f * dim), p.accent.copy(alpha = 0.25f * dim))),
                topLeft = Offset(w * 0.08f, 6f),
                size = Size(w * 0.84f, marqueeH),
            )
        }
        HardwareShellForm.AURORA -> {
            drawLine(
                brush = Brush.verticalGradient(listOf(Color.Transparent, p.accent.copy(alpha = 0.82f * dim), Color.Transparent)),
                start = Offset(3f, h * 0.10f),
                end = Offset(3f, h * 0.90f),
                strokeWidth = 3.5f,
            )
            drawLine(
                brush = Brush.verticalGradient(listOf(Color.Transparent, p.secondaryTrim.copy(alpha = 0.82f * dim), Color.Transparent)),
                start = Offset(w - 3f, h * 0.10f),
                end = Offset(w - 3f, h * 0.90f),
                strokeWidth = 3.5f,
            )
        }
    }

    // Recessed CRT / Monitor Bezel Frame
    val padX = (screenRect.width * 0.095f).coerceIn(14f, 44f)
    val padTop = (screenRect.height * 0.11f).coerceIn(14f, 36f)
    val padBot = (screenRect.height * 0.16f).coerceIn(18f, 50f)
    val bezelRect = Rect(
        left = (screenRect.left - padX).coerceAtLeast(6f),
        top = (screenRect.top - padTop).coerceAtLeast(6f),
        right = (screenRect.right + padX).coerceAtMost(w - 6f),
        bottom = (screenRect.bottom + padBot).coerceAtMost(h - 6f),
    )

    drawRoundRect(
        color = Color.Black.copy(alpha = 0.48f),
        topLeft = Offset(bezelRect.left - 2f, bezelRect.top - 1f),
        size = Size(bezelRect.width + 4f, bezelRect.height + 5f),
        cornerRadius = CornerRadius(18f, 18f),
    )
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(p.bezelInner.scaleRgb(dim * 1.15f), p.bezelInner.scaleRgb(dim * 0.85f)),
            startY = bezelRect.top,
            endY = bezelRect.bottom,
        ),
        topLeft = Offset(bezelRect.left, bezelRect.top),
        size = Size(bezelRect.width, bezelRect.height),
        cornerRadius = CornerRadius(16f, 16f),
    )
    drawRoundRect(
        color = (if (p.form == HardwareShellForm.AURORA) p.accent else p.bezelOuter).copy(alpha = 0.72f * dim),
        topLeft = Offset(bezelRect.left, bezelRect.top),
        size = Size(bezelRect.width, bezelRect.height),
        cornerRadius = CornerRadius(16f, 16f),
        style = Stroke(width = if (p.form == HardwareShellForm.AURORA) 2.8f else 2.0f),
    )

    // Power LED
    val ledCenter = Offset(bezelRect.left + padX * 0.45f, screenRect.top + screenRect.height * 0.34f)
    drawCircle(p.powerLed.copy(alpha = 0.34f), 9.5f, ledCenter)
    drawCircle(p.powerLed, 4.2f, ledCenter)
    drawCircle(Color.White.copy(alpha = 0.65f), 1.4f, Offset(ledCenter.x - 1f, ledCenter.y - 1f))

    // Bottom bezel title
    drawIntoCanvas { canvas ->
        val fontSize = (padBot * 0.40f).coerceIn(9f, 20f)
        val baseY = screenRect.bottom + padBot * 0.68f
        val paint = Paint().apply {
            isAntiAlias = true
            color = p.brandText.copy(alpha = 0.90f * dim).toArgb()
            textAlign = Paint.Align.CENTER
            textSize = fontSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            letterSpacing = 0.08f
        }
        canvas.nativeCanvas.drawText(p.title, bezelRect.center.x, baseY, paint)
    }
}

private fun Color.scaleRgb(factor: Float): Color {
    val f = factor.coerceIn(0f, 1.5f)
    return Color(
        red = (red * f).coerceIn(0f, 1f),
        green = (green * f).coerceIn(0f, 1f),
        blue = (blue * f).coerceIn(0f, 1f),
        alpha = alpha,
    )
}
