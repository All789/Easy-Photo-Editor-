package com.example.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MultiColorScope
import com.example.model.TextColorMode
import com.example.ui.theme.BorderColor
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SecondaryTeal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class TextGradientPreset(
    val name: String,
    val colors: List<Long>,
    val angle: Float = 0f
)

data class TextMultiColorPreset(
    val name: String,
    val colors: List<Long>
)

object TextColorPresets {
    val swatches: List<Long> = listOf(
        0xFFFFFFFFL,
        0xFF000000L,
        0xFFFF4D6DL,
        0xFFEF4444L,
        0xFFF97316L,
        0xFFFACC15L,
        0xFF22C55EL,
        0xFF06D6A0L,
        0xFF06B6D4L,
        0xFF3B82F6L,
        0xFF8B5CF6L,
        0xFFEC4899L
    )

    val gradientPresets: List<TextGradientPreset> = listOf(
        TextGradientPreset("Sunset", listOf(0xFFFF512FL, 0xFFF09819L), 0f),
        TextGradientPreset("Ocean", listOf(0xFF00C6FFL, 0xFF0072FFL), 0f),
        TextGradientPreset("Neon", listOf(0xFFF72585L, 0xFF7209B7L, 0xFF4CC9F0L), 0f),
        TextGradientPreset("Gold", listOf(0xFFBF953FL, 0xFFFCF6BAL, 0xFFB38728L), 45f),
        TextGradientPreset("Emerald", listOf(0xFF11998EL, 0xFF38EF7DL, 0xFFF9D423L), 0f),
        TextGradientPreset("Rose", listOf(0xFFFF758CL, 0xFFFF7EB3L, 0xFFFAD0C4L), 45f),
        TextGradientPreset("Aurora", listOf(0xFF43E97BL, 0xFF38F9D7L, 0xFF667EEAL), 135f),
        TextGradientPreset("Fire", listOf(0xFFFF0844L, 0xFFFFB199L), 90f)
    )

    val multiColorPresets: List<TextMultiColorPreset> = listOf(
        TextMultiColorPreset("Rainbow", listOf(0xFFFF4D6DL, 0xFFFFB703L, 0xFF06D6A0L, 0xFF3A86FFL, 0xFF8338ECL)),
        TextMultiColorPreset("Pastel", listOf(0xFFFFADADL, 0xFFFFD6A5L, 0xFFCAFFBFL, 0xFF9BF6FFL, 0xFFBDB2FFL)),
        TextMultiColorPreset("Neon Pop", listOf(0xFFFF006EL, 0xFF00F5D4L, 0xFFFEE440L, 0xFF8338ECL)),
        TextMultiColorPreset("Festive", listOf(0xFF006A4EL, 0xFFF42A41L, 0xFFFFD166L, 0xFFFFFFFFL)),
        TextMultiColorPreset("Retro", listOf(0xFFE63946L, 0xFFF4A261L, 0xFF2A9D8FL, 0xFFE9C46AL)),
        TextMultiColorPreset("Cyber", listOf(0xFF00BBF9L, 0xFFF15BB5L, 0xFF9B5DE5L, 0xFF00F5D4L))
    )
}

@Composable
fun TextColorControls(
    colorMode: TextColorMode,
    solidColor: Long,
    gradientColors: List<Long>,
    gradientAngle: Float,
    multiColors: List<Long>,
    multiColorScope: MultiColorScope,
    onColorModeChange: (TextColorMode) -> Unit,
    onSolidColorChange: (Long) -> Unit,
    onGradientChange: (List<Long>, Float) -> Unit,
    onMultiColorChange: (List<Long>, MultiColorScope) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedGradientStop by remember { mutableIntStateOf(0) }
    var selectedMultiSlot by remember { mutableIntStateOf(0) }

    val safeGradient = if (gradientColors.size >= 2) gradientColors else listOf(0xFFFF512FL, 0xFFF09819L)
    val safeMulti = if (multiColors.size >= 2) multiColors else TextColorPresets.multiColorPresets.first().colors
    val clampedGradIdx = selectedGradientStop.coerceIn(0, safeGradient.lastIndex)
    val clampedMultiIdx = selectedMultiSlot.coerceIn(0, safeMulti.lastIndex)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DarkBackground.copy(alpha = 0.65f))
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 3-mode selector: Solid | Gradient | Multi-Color
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                Triple(TextColorMode.SOLID, "Solid", "text_color_mode_solid"),
                Triple(TextColorMode.GRADIENT, "Gradient", "text_color_mode_gradient"),
                Triple(TextColorMode.MULTI_COLOR, "Multi-Color", "text_color_mode_multicolor")
            ).forEach { (mode, label, tag) ->
                val active = colorMode == mode
                FilterChip(
                    selected = active,
                    onClick = { onColorModeChange(mode) },
                    label = {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag(tag),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PrimaryBlue,
                        selectedLabelColor = Color.White,
                        containerColor = DarkSurfaceVariant,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        when (colorMode) {
            TextColorMode.SOLID -> {
                ColorSwatchStrip(
                    selectedColor = solidColor,
                    onPick = onSolidColorChange
                )
            }

            TextColorMode.GRADIENT -> {
                // Live gradient preview bar
                val rad = Math.toRadians(gradientAngle.toDouble())
                val dx = cos(rad).toFloat()
                val dy = sin(rad).toFloat()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.linearGradient(
                                colors = safeGradient.map { Color(it) },
                                start = Offset(if (dx >= 0f) 0f else Float.POSITIVE_INFINITY, if (dy >= 0f) 0f else Float.POSITIVE_INFINITY),
                                end = Offset(if (dx >= 0f) Float.POSITIVE_INFINITY else 0f, if (dy >= 0f) Float.POSITIVE_INFINITY else 0f)
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                )

                // Preset gradient pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextColorPresets.gradientPresets.forEachIndexed { idx, preset ->
                        val isMatch = safeGradient == preset.colors
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.horizontalGradient(preset.colors.map { Color(it) }))
                                .border(
                                    width = if (isMatch) 2.dp else 1.dp,
                                    color = if (isMatch) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    selectedGradientStop = 0
                                    onGradientChange(preset.colors, preset.angle)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("text_gradient_preset_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.name,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                // Interactive gradient stops row (2..4 stops) + Reverse + Add
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        safeGradient.forEachIndexed { index, stopColor ->
                            val isSelected = clampedGradIdx == index
                            val stopLabel = when {
                                index == 0 -> "Start"
                                index == safeGradient.lastIndex -> "End"
                                else -> "Mid ${index}"
                            }
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) PrimaryBlue.copy(alpha = 0.25f) else DarkSurfaceVariant)
                                    .border(
                                        if (isSelected) 1.5.dp else 1.dp,
                                        if (isSelected) SecondaryTeal else BorderColor,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { selectedGradientStop = index }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("text_gradient_stop_$index"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(stopColor))
                                        .border(1.dp, Color.White, CircleShape)
                                )
                                Text(stopLabel, fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                                if (safeGradient.size > 2) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove stop",
                                        tint = TextSecondary,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable {
                                                val updated = safeGradient.toMutableList().apply { removeAt(index) }
                                                selectedGradientStop = (index - 1).coerceAtLeast(0)
                                                onGradientChange(updated, gradientAngle)
                                            }
                                    )
                                }
                            }
                        }

                        if (safeGradient.size < 4) {
                            IconButton(
                                onClick = {
                                    val nextColor = TextColorPresets.swatches[
                                        (safeGradient.size * 3 + 2) % TextColorPresets.swatches.size
                                    ]
                                    val updated = safeGradient + nextColor
                                    selectedGradientStop = updated.lastIndex
                                    onGradientChange(updated, gradientAngle)
                                },
                                modifier = Modifier.testTag("text_gradient_add_stop")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add gradient stop", tint = SecondaryTeal, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    IconButton(
                        onClick = { onGradientChange(safeGradient.reversed(), gradientAngle) },
                        modifier = Modifier.testTag("text_gradient_reverse")
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Reverse gradient", tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                // Swatch picker for the currently selected gradient stop
                ColorSwatchStrip(
                    selectedColor = safeGradient[clampedGradIdx],
                    onPick = { picked ->
                        val updated = safeGradient.toMutableList().apply { this[clampedGradIdx] = picked }
                        onGradientChange(updated, gradientAngle)
                    }
                )

                // Direction quick chips + Angle slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0f to "0° →", 45f to "45° ↘", 90f to "90° ↓", 135f to "135° ↙").forEach { (deg, lbl) ->
                        val active = kotlin.math.abs(gradientAngle - deg) < 3f
                        FilterChip(
                            selected = active,
                            onClick = { onGradientChange(safeGradient, deg) },
                            label = { Text(lbl, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SecondaryTeal,
                                selectedLabelColor = DarkBackground,
                                containerColor = DarkSurfaceVariant,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Gradient Angle", color = TextSecondary, fontSize = 11.sp)
                        Text("${gradientAngle.roundToInt()}°", color = SecondaryTeal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = gradientAngle.coerceIn(0f, 360f),
                        onValueChange = { onGradientChange(safeGradient, it) },
                        valueRange = 0f..360f,
                        modifier = Modifier.testTag("text_gradient_angle_slider"),
                        colors = SliderDefaults.colors(thumbColor = SecondaryTeal, activeTrackColor = SecondaryTeal)
                    )
                }
            }

            TextColorMode.MULTI_COLOR -> {
                // Scope selector: By Word vs By Letter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = multiColorScope == MultiColorScope.WORDS,
                        onClick = { onMultiColorChange(safeMulti, MultiColorScope.WORDS) },
                        label = { Text("Color by Word", fontSize = 11.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("text_multicolor_scope_words"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SecondaryTeal,
                            selectedLabelColor = DarkBackground,
                            containerColor = DarkSurfaceVariant,
                            labelColor = TextSecondary
                        )
                    )
                    FilterChip(
                        selected = multiColorScope == MultiColorScope.CHARACTERS,
                        onClick = { onMultiColorChange(safeMulti, MultiColorScope.CHARACTERS) },
                        label = { Text("Color by Letter", fontSize = 11.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("text_multicolor_scope_chars"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SecondaryTeal,
                            selectedLabelColor = DarkBackground,
                            containerColor = DarkSurfaceVariant,
                            labelColor = TextSecondary
                        )
                    )
                }

                // Multi-color preset palette pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextColorPresets.multiColorPresets.forEachIndexed { idx, preset ->
                        val active = safeMulti == preset.colors
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) PrimaryBlue.copy(alpha = 0.25f) else DarkSurfaceVariant)
                                .border(
                                    if (active) 1.5.dp else 1.dp,
                                    if (active) SecondaryTeal else BorderColor,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    selectedMultiSlot = 0
                                    onMultiColorChange(preset.colors, multiColorScope)
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                                .testTag("text_multicolor_preset_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            preset.colors.take(4).forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                )
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(preset.name, fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // Active multi-color palette slots (2..6 colors)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    safeMulti.forEachIndexed { idx, slotColor ->
                        val selected = clampedMultiIdx == idx
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) PrimaryBlue.copy(alpha = 0.25f) else DarkSurfaceVariant)
                                .border(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) SecondaryTeal else BorderColor,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedMultiSlot = idx }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("text_multicolor_slot_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(slotColor))
                                    .border(1.dp, Color.White, CircleShape)
                            )
                            Text("#${idx + 1}", fontSize = 10.sp, color = TextPrimary)
                            if (safeMulti.size > 2) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove color",
                                    tint = TextSecondary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable {
                                            val updated = safeMulti.toMutableList().apply { removeAt(idx) }
                                            selectedMultiSlot = (idx - 1).coerceAtLeast(0)
                                            onMultiColorChange(updated, multiColorScope)
                                        }
                                )
                            }
                        }
                    }
                    if (safeMulti.size < 6) {
                        IconButton(
                            onClick = {
                                val nextColor = TextColorPresets.swatches[
                                    (safeMulti.size * 2 + 3) % TextColorPresets.swatches.size
                                ]
                                val updated = safeMulti + nextColor
                                selectedMultiSlot = updated.lastIndex
                                onMultiColorChange(updated, multiColorScope)
                            },
                            modifier = Modifier.testTag("text_multicolor_add_color")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add color to palette", tint = SecondaryTeal, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Swatch picker for currently selected slot
                ColorSwatchStrip(
                    selectedColor = safeMulti[clampedMultiIdx],
                    onPick = { picked ->
                        val updated = safeMulti.toMutableList().apply { this[clampedMultiIdx] = picked }
                        onMultiColorChange(updated, multiColorScope)
                    }
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchStrip(
    selectedColor: Long,
    onPick: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextColorPresets.swatches.forEach { swatch ->
            val isSelected = selectedColor == swatch
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onPick(swatch) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(swatch))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) SecondaryTeal else BorderColor,
                            shape = CircleShape
                        )
                )
            }
        }
    }
}
