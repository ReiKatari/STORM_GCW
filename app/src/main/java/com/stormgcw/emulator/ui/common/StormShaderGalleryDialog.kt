package com.stormgcw.emulator.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import com.stormgcw.emulator.R
import com.stormgcw.emulator.data.GcwPrefs
import com.stormgcw.emulator.data.RetroArchShaderPreset
import com.stormgcw.emulator.data.ShaderRepository
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.ui.theme.SpaceGrotesk
import com.stormgcw.emulator.ui.theme.WatermelonMono
import com.stormgcw.emulator.ui.theme.watermelon
import com.stormgcw.emulator.utils.DirectoryPickerContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.stormgames.gcw.NativeCore
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ShaderGalleryCategory(@StringRes val labelRes: Int, val key: String) {
    ALL(R.string.shader_cat_all, "all"),
    BUILTIN(R.string.shader_cat_builtin, "builtin"),
    FEATURED(R.string.shader_cat_featured, "featured"),
    HANDHELD(R.string.shader_cat_handheld_short, "handheld"),
    CRT(R.string.shader_cat_crt_short, "crt"),
    PIXEL(R.string.shader_cat_pixel_short, "pixel"),
    UPSCALE(R.string.shader_cat_upscale_short, "upscale"),
    ANALOG(R.string.shader_cat_analog_short, "analog"),
    CUSTOM(R.string.shader_cat_custom_short, "custom"),
}

enum class ShaderPreviewMode(@StringRes val labelRes: Int) {
    SPLIT(R.string.shader_preview_split),
    AFTER(R.string.shader_preview_mode_after),
    BEFORE(R.string.shader_preview_mode_before),
}

data class BuiltinDisplayFilterDef(
    val mode: Int,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val category: ShaderGalleryCategory,
    val featured: Boolean = false,
)

val BUILTIN_DISPLAY_FILTERS = listOf(
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_RGB_SUBPIXEL,
        titleRes = R.string.filter_rgb_subpixel,
        descRes = R.string.filter_rgb_subpixel_desc,
        category = ShaderGalleryCategory.HANDHELD,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_LCD_GRID,
        titleRes = R.string.filter_lcd_grid,
        descRes = R.string.filter_lcd_grid_desc,
        category = ShaderGalleryCategory.HANDHELD,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_SHARP_BILINEAR,
        titleRes = R.string.filter_sharp_bilinear,
        descRes = R.string.filter_sharp_bilinear_desc,
        category = ShaderGalleryCategory.PIXEL,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_CRT_SCANLINES,
        titleRes = R.string.filter_crt_scanlines,
        descRes = R.string.filter_crt_scanlines_desc,
        category = ShaderGalleryCategory.CRT,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_XBRZ_LITE,
        titleRes = R.string.filter_xbrz_lite,
        descRes = R.string.filter_xbrz_lite_desc,
        category = ShaderGalleryCategory.UPSCALE,
        featured = true,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_NEAREST,
        titleRes = R.string.filter_nearest,
        descRes = R.string.filter_nearest_desc,
        category = ShaderGalleryCategory.PIXEL,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_BILINEAR,
        titleRes = R.string.filter_bilinear,
        descRes = R.string.filter_bilinear_desc,
        category = ShaderGalleryCategory.PIXEL,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_FSR1,
        titleRes = R.string.filter_fsr1,
        descRes = R.string.filter_fsr1_desc,
        category = ShaderGalleryCategory.UPSCALE,
    ),
    BuiltinDisplayFilterDef(
        mode = NativeCore.FILTER_FSR3,
        titleRes = R.string.filter_fsr3,
        descRes = R.string.filter_fsr3_desc,
        category = ShaderGalleryCategory.UPSCALE,
    ),
)

internal sealed interface GalleryEntry {
    val stableKey: String

    data class BuiltinFilter(val def: BuiltinDisplayFilterDef) : GalleryEntry {
        override val stableKey: String = "builtin_${def.mode}"
    }

    data class SlangpPreset(val preset: RetroArchShaderPreset) : GalleryEntry {
        override val stableKey: String = "slangp_${preset.id}"
    }
}

internal fun resolveSelectedGalleryKey(
    entries: List<GalleryEntry>,
    stagedFilter: Int,
    stagedSlangpPath: String,
): String? {
    val normSlangp = ShaderRepository.normalizeShaderPath(stagedSlangpPath)
    if (normSlangp.isNotBlank()) {
        return entries.filterIsInstance<GalleryEntry.SlangpPreset>()
            .firstOrNull {
                ShaderRepository.normalizeShaderPath(it.preset.path).equals(normSlangp, ignoreCase = true) ||
                    it.preset.id.equals(stagedSlangpPath.trim(), ignoreCase = true)
            }
            ?.stableKey
    }
    return entries.filterIsInstance<GalleryEntry.BuiltinFilter>()
        .firstOrNull { it.def.mode == stagedFilter }
        ?.stableKey
}

private fun presetMatchesCategory(preset: RetroArchShaderPreset, cat: ShaderGalleryCategory): Boolean {
    if (cat == ShaderGalleryCategory.ALL) return true
    if (cat == ShaderGalleryCategory.BUILTIN) return false
    if (cat == ShaderGalleryCategory.FEATURED) return preset.featured
    if (cat == ShaderGalleryCategory.CUSTOM) return !preset.isBuiltIn || preset.category.equals("custom", ignoreCase = true)
    val c = preset.category.lowercase()
    return when (cat) {
        ShaderGalleryCategory.HANDHELD -> c.contains("handheld") || c.contains("lcd")
        ShaderGalleryCategory.CRT -> c.contains("crt")
        ShaderGalleryCategory.PIXEL -> c.contains("pixel") || c.contains("sharp")
        ShaderGalleryCategory.UPSCALE -> c.contains("upscale") || c.contains("fsr") || c.contains("aa")
        ShaderGalleryCategory.ANALOG -> c.contains("analog") || c.contains("color") || c.contains("fx")
        else -> true
    }
}

@Composable
fun StormShaderGalleryInlineContent(
    stagedFilter: Int,
    stagedSlangpPath: String,
    isMaxPerformance: Boolean,
    liveFrameBitmap: Bitmap? = null,
    initialCategory: ShaderGalleryCategory = ShaderGalleryCategory.ALL,
    onSelectBuiltinFilter: (Int) -> Unit,
    onSelectSlangpPreset: (RetroArchShaderPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = watermelon
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var searchQuery by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var raPresets by remember { mutableStateOf<List<RetroArchShaderPreset>>(emptyList()) }

    LaunchedEffect(refreshTick) {
        raPresets = withContext(Dispatchers.IO) {
            ShaderRepository.listPresets(context)
        }
    }

    val fileImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val docName = runCatching { DocumentFile.fromSingleUri(context, uri)?.name }.getOrNull()
                val imported = ShaderRepository.importCustomShader(context, uri, docName)
                if (imported != null) {
                    refreshTick++
                    activeCategory = ShaderGalleryCategory.CUSTOM
                    onSelectSlangpPreset(imported)
                    Toast.makeText(context, context.getString(R.string.overlay_shader_added_fmt, imported.name), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, context.getString(R.string.overlay_shader_import_fail), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val folderImportLauncher = rememberLauncherForActivityResult(DirectoryPickerContract()) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = ShaderRepository.importCustomShaderFolder(context, uri)
                if (imported.isNotEmpty()) {
                    refreshTick++
                    activeCategory = ShaderGalleryCategory.CUSTOM
                    onSelectSlangpPreset(imported.first())
                    Toast.makeText(context, context.getString(R.string.overlay_shader_added_fmt, "${imported.size} .slangp"), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, context.getString(R.string.overlay_shader_import_fail), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val normStagedSlangpPath = remember(stagedSlangpPath) { ShaderRepository.normalizeShaderPath(stagedSlangpPath) }

    val activeLabel = remember(stagedFilter, normStagedSlangpPath, raPresets) {
        if (normStagedSlangpPath.isNotBlank()) {
            raPresets.firstOrNull {
                ShaderRepository.normalizeShaderPath(it.path).equals(normStagedSlangpPath, ignoreCase = true) ||
                    it.id.equals(stagedSlangpPath.trim(), ignoreCase = true)
            }?.displayName
                ?: normStagedSlangpPath.substringAfterLast('/').substringAfterLast('\\')
        } else {
            val def = BUILTIN_DISPLAY_FILTERS.firstOrNull { it.mode == stagedFilter }
            if (def != null) context.getString(def.titleRes) else context.getString(R.string.filter_nearest)
        }
    }

    val queryLower = searchQuery.trim().lowercase()
    val filteredEntries = remember(activeCategory, queryLower, raPresets, isMaxPerformance) {
        val list = ArrayList<GalleryEntry>()
        val seenKeys = HashSet<String>()
        for (def in BUILTIN_DISPLAY_FILTERS) {
            val catMatch = when (activeCategory) {
                ShaderGalleryCategory.ALL, ShaderGalleryCategory.BUILTIN -> true
                ShaderGalleryCategory.FEATURED -> def.featured
                else -> def.category == activeCategory
            }
            if (!catMatch) continue
            val name = context.getString(def.titleRes)
            val desc = context.getString(def.descRes)
            if (queryLower.isBlank() || name.lowercase().contains(queryLower) || desc.lowercase().contains(queryLower)) {
                val entry = GalleryEntry.BuiltinFilter(def)
                if (seenKeys.add(entry.stableKey)) list.add(entry)
            }
        }
        for (preset in ShaderRepository.deduplicateShaderPresets(raPresets)) {
            if (preset.path.isBlank()) continue // Handled by built-in display filters
            if (!presetMatchesCategory(preset, activeCategory)) continue
            val name = preset.localizedName(context)
            val desc = if (preset.descriptionRes != 0) context.getString(preset.descriptionRes) else preset.description
            if (queryLower.isBlank() || name.lowercase().contains(queryLower) || desc.lowercase().contains(queryLower) || preset.id.lowercase().contains(queryLower)) {
                val entry = GalleryEntry.SlangpPreset(preset)
                if (seenKeys.add(entry.stableKey)) list.add(entry)
            }
        }
        list
    }
    val selectedGalleryKey = remember(filteredEntries, stagedFilter, normStagedSlangpPath) {
        resolveSelectedGalleryKey(filteredEntries, stagedFilter, normStagedSlangpPath)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ShaderBeforeAfterPreviewCard(
            filterMode = stagedFilter,
            slangpPath = stagedSlangpPath,
            activeLabel = activeLabel,
            liveFrameBitmap = liveFrameBitmap,
        )

        // Search box + Import File / Import Folder row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.bg)
                    .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = colors.text3,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.shader_search_hint),
                            color = colors.text3,
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 12.sp,
                        ),
                        cursorBrush = SolidColor(colors.green),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = colors.text3,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { searchQuery = "" },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                    .clickable { fileImportLauncher.launch(arrayOf("*/*")) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                    Text(
                        text = ".slangp",
                        color = colors.text,
                        fontFamily = WatermelonMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                    .clickable { folderImportLauncher.launch(null) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = colors.green, modifier = Modifier.size(15.dp))
                    Text(
                        text = stringResource(R.string.shader_import_folder),
                        color = colors.text,
                        fontFamily = SpaceGrotesk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        val catOptions = ShaderGalleryCategory.entries.map { cat ->
            StormDropdownOption(
                value = cat,
                label = stringResource(cat.labelRes),
                vectorIcon = Icons.Filled.Category,
            )
        }
        StormIconDropdown(
            selected = activeCategory,
            options = catOptions,
            onSelect = { activeCategory = it },
            compact = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Shader & filter list
        if (filteredEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.bg)
                    .border(1.dp, colors.line, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.shader_gallery_empty),
                    color = colors.text3,
                    fontFamily = SpaceGrotesk,
                    fontSize = 12.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filteredEntries, key = { it.stableKey }) { entry ->
                    val selected = entry.stableKey == selectedGalleryKey
                    when (entry) {
                        is GalleryEntry.BuiltinFilter -> {
                            val def = entry.def
                            val locked = def.mode == NativeCore.FILTER_FSR3 && isMaxPerformance
                            ShaderGalleryItemRow(
                                title = stringResource(def.titleRes),
                                subtitle = stringResource(def.descRes),
                                badge = stringResource(R.string.shader_cat_builtin),
                                selected = selected,
                                locked = locked,
                                onClick = {
                                    if (!locked) {
                                        onSelectBuiltinFilter(def.mode)
                                    }
                                },
                            )
                        }
                        is GalleryEntry.SlangpPreset -> {
                            val p = entry.preset
                            val badgeText = if (p.isBuiltIn) ".slangp" else stringResource(R.string.shader_cat_custom_short)
                            ShaderGalleryItemRow(
                                title = p.localizedName(),
                                subtitle = p.localizedDescription(),
                                badge = badgeText,
                                selected = selected,
                                locked = false,
                                onClick = { onSelectSlangpPreset(p) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShaderGalleryItemRow(
    title: String,
    subtitle: String,
    badge: String,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
) {
    val colors = watermelon
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.greenDim else colors.surface2)
            .border(1.dp, if (selected) colors.green else colors.line, RoundedCornerShape(12.dp))
            .clickable(enabled = !locked, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    color = when {
                        locked -> colors.text3
                        selected -> colors.green
                        else -> colors.text
                    },
                    fontFamily = SpaceGrotesk,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.bg)
                        .border(1.dp, colors.line, RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = badge,
                        color = colors.text3,
                        fontFamily = WatermelonMono,
                        fontSize = 9.sp,
                    )
                }
            }
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.text2,
                    fontFamily = SpaceGrotesk,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when {
            locked -> Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.text3, modifier = Modifier.size(16.dp))
            selected -> Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.green),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun StormShaderGalleryDialog(
    initialSystem: ConsoleSystem = ConsoleSystem.GAMECUBE,
    showSystemTabs: Boolean = false,
    initialCategory: ShaderGalleryCategory = ShaderGalleryCategory.ALL,
    liveFrameBitmap: Bitmap? = null,
    onApplied: ((ConsoleSystem, Int, String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = watermelon
    val context = LocalContext.current

    var activeSystem by remember(initialSystem) { mutableStateOf(initialSystem) }
    val coreCfg = GcwPrefs.coreConfigState.value
    val isMaxPerf = GcwPrefs.getEffectiveOptimizationProfile() == NativeCore.OPT_PERFORMANCE ||
        coreCfg.optimizationProfile == NativeCore.OPT_PERFORMANCE

    val initialProfile = remember(activeSystem) { GcwPrefs.getOverlayProfile(activeSystem) }
    var stagedFilter by remember(activeSystem) {
        mutableIntStateOf(
            if (initialProfile.retroArchShaderPath.isBlank()) coreCfg.videoFilter else initialProfile.shaderOverlay,
        )
    }
    var stagedSlangpPath by remember(activeSystem) { mutableStateOf(initialProfile.retroArchShaderPath) }

    StormDsDialogScaffold(
        onDismiss = onDismiss,
        title = stringResource(R.string.shader_gallery_title),
        subtitle = activeSystem.label,
        icon = Icons.Filled.AutoFixHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showSystemTabs) {
                StormPlatformDropdown(
                    selectedSystem = activeSystem,
                    onSelectSystem = { activeSystem = it },
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Box(modifier = Modifier.weight(1f, fill = false)) {
                StormShaderGalleryInlineContent(
                    stagedFilter = stagedFilter,
                    stagedSlangpPath = stagedSlangpPath,
                    isMaxPerformance = isMaxPerf,
                    liveFrameBitmap = liveFrameBitmap,
                    initialCategory = initialCategory,
                    onSelectBuiltinFilter = { mode ->
                        stagedFilter = mode
                        stagedSlangpPath = ""
                    },
                    onSelectSlangpPreset = { preset ->
                        stagedSlangpPath = preset.path
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = colors.text,
                        fontFamily = SpaceGrotesk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.green)
                        .clickable {
                            GcwPrefs.updateOverlayProfile(activeSystem) {
                                it.copy(
                                    shaderOverlay = stagedFilter,
                                    retroArchShaderPath = stagedSlangpPath,
                                )
                            }
                            if (stagedSlangpPath.isBlank()) {
                                GcwPrefs.updateCoreConfig { it.copy(videoFilter = stagedFilter) }
                            }
                            val playable = ShaderRepository.resolvePlayableSlangpPath(context, stagedSlangpPath)
                            runCatching { NativeCore.nativeSetRetroArchShader(playable) }
                            onApplied?.invoke(activeSystem, stagedFilter, stagedSlangpPath)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.apply),
                        color = Color.Black,
                        fontFamily = SpaceGrotesk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
