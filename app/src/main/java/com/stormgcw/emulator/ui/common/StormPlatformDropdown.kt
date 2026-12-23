package com.stormgcw.emulator.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stormgcw.emulator.R
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.ui.theme.SpaceGrotesk
import com.stormgcw.emulator.ui.theme.WatermelonMono
import com.stormgcw.emulator.ui.theme.watermelon

data class StormDropdownOption<T>(
    val value: T,
    val label: String,
    @DrawableRes val iconRes: Int? = null,
    val vectorIcon: ImageVector? = null,
    val count: Int? = null,
)

@DrawableRes
fun iconResForConsoleSystem(system: ConsoleSystem?): Int = when (system) {
    null -> R.drawable.ic_plat_all
    ConsoleSystem.GAMECUBE -> R.drawable.ic_plat_gamecube
    ConsoleSystem.PANASONIC_Q -> R.drawable.ic_plat_panasonic_q
    ConsoleSystem.WII -> R.drawable.ic_plat_wii
    ConsoleSystem.TRIFORCE -> R.drawable.ic_plat_triforce
    ConsoleSystem.WII_BASED -> R.drawable.ic_plat_wii_based
}

/**
 * Reusable Dropdown selector displaying bespoke ic_plat_*.png icons (20.dp) to the LEFT
 * of every platform/option name, optional count badge, check mark, and TV focus ring.
 */
@Composable
fun <T> StormIconDropdown(
    selected: T,
    options: List<StormDropdownOption<T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    prefixLabel: String? = null,
    accentColor: Color? = null,
    compact: Boolean = false,
    iconOnlyTrigger: Boolean = false,
) {
    val colors = watermelon
    val accent = accentColor ?: colors.green
    var expanded by remember { mutableStateOf(false) }
    val activeOpt = remember(selected, options) {
        options.firstOrNull { it.value == selected } ?: options.firstOrNull()
    }
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)

    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (iconOnlyTrigger) Arrangement.Center else Arrangement.Start,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 40.dp else 42.dp)
                .clip(shape)
                .background(colors.surface2)
                .border(1.dp, if (expanded) accent else accent.copy(alpha = 0.55f), shape)
                .stormTvFocusRing(src, shape = shape)
                .clickable(interactionSource = src, indication = null) { expanded = true }
                .padding(horizontal = if (iconOnlyTrigger) 8.dp else 12.dp, vertical = if (compact) 6.dp else 8.dp),
        ) {
            if (activeOpt?.iconRes != null) {
                Image(
                    painter = painterResource(activeOpt.iconRes),
                    contentDescription = if (iconOnlyTrigger) activeOpt.label else null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(if (iconOnlyTrigger) 24.dp else 22.dp)
                        .clip(RoundedCornerShape(5.dp)),
                )
                Spacer(Modifier.width(if (iconOnlyTrigger) 4.dp else 10.dp))
            } else if (activeOpt?.vectorIcon != null) {
                Icon(
                    imageVector = activeOpt.vectorIcon,
                    contentDescription = if (iconOnlyTrigger) activeOpt.label else null,
                    tint = accent,
                    modifier = Modifier.size(if (iconOnlyTrigger) 22.dp else 20.dp),
                )
                Spacer(Modifier.width(if (iconOnlyTrigger) 4.dp else 8.dp))
            }
            if (!iconOnlyTrigger) {
                if (!prefixLabel.isNullOrBlank()) {
                    Text(
                        text = "$prefixLabel: ",
                        color = colors.text3,
                        fontFamily = SpaceGrotesk,
                        fontSize = if (compact) 11.5.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                Text(
                    text = activeOpt?.label.orEmpty(),
                    color = colors.text,
                    fontFamily = SpaceGrotesk,
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (activeOpt?.count != null) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = activeOpt.count.toString(),
                            color = accent,
                            fontFamily = WatermelonMono,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.text2,
                modifier = Modifier.size(if (iconOnlyTrigger) 16.dp else 18.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(colors.surface)
                .heightIn(max = 360.dp),
        ) {
            StormPopupImmersiveEffect()
            options.forEach { opt ->
                val isSel = opt.value == selected
                DropdownMenuItem(
                    onClick = {
                        expanded = false
                        onSelect(opt.value)
                    },
                    modifier = Modifier.background(if (isSel) accent.copy(alpha = 0.14f) else Color.Transparent),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (opt.iconRes != null) {
                            Image(
                                painter = painterResource(opt.iconRes),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                            )
                        } else if (opt.vectorIcon != null) {
                            Icon(
                                imageVector = opt.vectorIcon,
                                contentDescription = null,
                                tint = if (isSel) accent else colors.text2,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = opt.label,
                            color = if (isSel) accent else colors.text,
                            fontFamily = SpaceGrotesk,
                            fontSize = 13.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (opt.count != null) {
                            Text(
                                text = opt.count.toString(),
                                color = if (isSel) accent else colors.text3,
                                fontFamily = WatermelonMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (isSel) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StormPlatformDropdown(
    selectedSystem: ConsoleSystem,
    onSelectSystem: (ConsoleSystem) -> Unit,
    modifier: Modifier = Modifier,
    systems: List<ConsoleSystem> = ConsoleSystem.entries,
    prefixLabel: String? = null,
    compact: Boolean = false,
) {
    val options = remember(systems) {
        systems.map { sys ->
            StormDropdownOption(
                value = sys,
                label = sys.label,
                iconRes = iconResForConsoleSystem(sys),
            )
        }
    }
    StormIconDropdown(
        selected = selectedSystem,
        options = options,
        onSelect = onSelectSystem,
        modifier = modifier,
        prefixLabel = prefixLabel,
        compact = compact,
    )
}
