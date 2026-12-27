// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.FittedLabel
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.glassChosen
import app.sheaf.core.designsystem.sheafColorScheme
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.TextSize
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import app.sheaf.core.designsystem.motion.squish

/** Where a row sits in its card, and how strongly it is marked as the one a search led to (0 to 1). */
internal class RowSpot(val index: Int, val count: Int, val mark: Float = 0f)

private val LocalRowSpot = compositionLocalOf { RowSpot(0, 1) }

/** The labels of every choice row on the page, so the rows decide together whether to stack. */
internal val LocalChoiceSets = staticCompositionLocalOf<List<List<String>>> { emptyList() }

/**
 * Rows that lie together as one card, under [title] when it has one. The row for [marked], which a search led to, comes
 * into view and glows for a moment.
 */
@Composable
internal fun SettingsCard(title: String?, settings: List<Setting>, marked: Setting?, onMarkShown: () -> Unit, row: @Composable (Setting) -> Unit) {
    if (settings.isEmpty()) return
    if (title != null) GroupTitle(title)
    Column(Modifier.padding(top = if (title == null) 12.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        settings.forEachIndexed { index, setting ->
            val view = remember { BringIntoViewRequester() }
            val mark = remember { Animatable(0f) }
            if (setting == marked) {
                LaunchedEffect(setting) {
                    // The page is still arriving; the row is marked once it can be looked at. The mark points something
                    // out rather than keeps anyone waiting, so it takes Compose's own time and not Sheaf's pace.
                    delay(MARK_AFTER_MS)
                    view.bringIntoView()
                    mark.animateTo(1f, tween(180))
                    delay(MARK_HOLD_MS)
                    mark.animateTo(0f, tween(700))
                    onMarkShown()
                }
            }
            CompositionLocalProvider(LocalRowSpot provides RowSpot(index, settings.size, mark.value)) {
                Box(Modifier.bringIntoViewRequester(view)) { row(setting) }
            }
        }
    }
}

private const val MARK_AFTER_MS = 60L
private const val MARK_HOLD_MS = 900L

@Composable
internal fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun spotColors(): ListItemColors {
    val mark = LocalRowSpot.current.mark
    val colors = paneColors()
    return if (mark == 0f) colors else colors.copy(containerColor = lerp(colors.containerColor, MaterialTheme.colorScheme.primaryContainer, mark))
}

@Composable
private fun RowIcon(icon: ImageVector) = Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val spot = LocalRowSpot.current
    val leading: @Composable () -> Unit = { RowIcon(icon) }
    val headline: @Composable () -> Unit = { Text(title) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = paneShapes(spot.index, spot.count),
            colors = spotColors(),
            modifier = Modifier.squish().then(modifier).paneRim(spot.index, spot.count),
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = trailing,
            content = headline,
        )
    } else {
        SegmentedListItem(
            shapes = paneShapes(spot.index, spot.count),
            colors = spotColors(),
            modifier = modifier.paneRim(spot.index, spot.count),
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = trailing,
            content = headline,
        )
    }
}

@Composable
internal fun SwitchRow(
    icon: ImageVector,
    title: String,
    hint: String?,
    checked: Boolean,
    enabled: Boolean = true,
    supporting: (@Composable () -> Unit)? = hint?.let { { Text(it) } },
    onChecked: (Boolean) -> Unit,
) {
    val spot = LocalRowSpot.current
    SettingRow(
        icon,
        title,
        // Clipped first, so the ripple keeps the row's own corners.
        modifier = Modifier
            .squish(enabled = enabled)
            .clip(segmentCorners(spot.index, spot.count))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChecked),
        supporting = supporting,
        trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    )
}

@Composable
internal fun ActionRow(icon: ImageVector, title: String, hint: String?, onClick: (() -> Unit)?) {
    SettingRow(icon, title, supporting = hint?.let { { Text(it) } }, onClick = onClick)
}

/** A row whose control lies under its name and takes the row's whole width. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WideRow(icon: ImageVector, title: String, hint: String? = null, value: String? = null, content: @Composable () -> Unit) {
    val spot = LocalRowSpot.current
    SegmentedListItem(shapes = paneShapes(spot.index, spot.count), colors = spotColors(), modifier = Modifier.paneRim(spot.index, spot.count)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RowIcon(icon)
                Column(Modifier.weight(1f)) {
                    Text(title)
                    if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (value != null) Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

/**
 * A setting with a few short choices, as connected segmented buttons under its name. The buttons take the row's
 * whole width, from under the icon to the end, and drop the check mark when each would be narrower than 96dp.
 * When a label still wouldn't fit whole in its button (a 320dp phone with a large font, a long translation), the
 * choices stack as a list of radio buttons instead, so no label is ever cut. The rows decide together: when any
 * choice row on the page would stack, they all do, so two rows on one page never look like two different controls.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> ChoiceRow(icon: ImageVector, title: String, options: List<Pair<T, String>>, current: T, hint: String? = null, onPick: (T) -> Unit) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    WideRow(icon, title, hint) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            val fitsOnPage = (LocalChoiceSets.current + listOf(options.map { it.second })).map { labels ->
                segmentFit(maxWidth, labels.map { label -> with(density) { measurer.measure(label, labelStyle, maxLines = 1).size.width.toDp() } })
            }
            val fits = fitsOnPage.none { it == SegmentFit.Stack }
            // Every row shows the check mark, or none does.
            val roomy = fitsOnPage.all { it == SegmentFit.WithCheck }
            if (!fits) {
                Radios(options.map { (value, label) -> RadioOption(value, label) }, current, onPick)
                return@BoxWithConstraints
            }
            Row(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                options.forEachIndexed { i, (value, label) ->
                    val chosen = value == current
                    ToggleButton(
                        checked = chosen,
                        onCheckedChange = { onPick(value) },
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        // On a pane it is a shade of the ink, which lets the pane through.
                        colors = ToggleButtonDefaults.colors(
                            containerColor = if (glassChosen) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                        elevation = null,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        // One of several, not an on and off switch, to a screen reader.
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            role = Role.RadioButton
                            selected = chosen
                        },
                    ) {
                        if (roomy && chosen) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                        }
                        Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

internal class RadioOption<T>(val value: T, val label: String, val hint: String? = null)

/** A setting whose choices each need a word of explanation. */
@Composable
internal fun <T> RadioRow(icon: ImageVector, title: String, options: List<RadioOption<T>>, current: T, onPick: (T) -> Unit) =
    WideRow(icon, title) { Radios(options, current, onPick) }

@Composable
private fun <T> Radios(options: List<RadioOption<T>>, current: T, onPick: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).selectableGroup()) {
        options.forEach { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (option.hint == null) 48.dp else 60.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(selected = option.value == current, role = Role.RadioButton) { onPick(option.value) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                // The radio mark stands under the row's icon, and the names under its name.
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RadioButton(selected = option.value == current, onClick = null, modifier = Modifier.padding(start = 2.dp))
                Column {
                    Text(option.label, style = MaterialTheme.typography.bodyLarge)
                    if (option.hint != null) Text(option.hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** The room a segmented button keeps around its label: 10dp of padding each side, its gap and a little slack. */
private val SegmentPadding = 26.dp

/** The check mark a chosen segment shows before its label, with its gap. */
private val SegmentCheck = 26.dp

/** How a row of choices fits as segmented buttons: with the check mark, without it, or not at all (a radio list). */
internal enum class SegmentFit { WithCheck, NoCheck, Stack }

/**
 * Whether labels of [labelWidths] fit as segmented buttons sharing [rowWidth] evenly. The check mark shows only in
 * segments of 96dp and more that keep room for it; otherwise the labels are tried again without it before the row
 * gives up and stacks. Each test only gets easier as the row widens, so a row that fits on a small phone fits on
 * every wider screen too.
 */
internal fun segmentFit(rowWidth: Dp, labelWidths: List<Dp>): SegmentFit {
    val each = rowWidth / labelWidths.size
    val widest = labelWidths.maxOrNull() ?: 0.dp
    return when {
        each >= 96.dp && widest + SegmentPadding + SegmentCheck <= each -> SegmentFit.WithCheck
        widest + SegmentPadding <= each -> SegmentFit.NoCheck
        else -> SegmentFit.Stack
    }
}

/** A setting with more or longer choices: its value under its name (in the words of [value], if it has its own), and a menu to change it. */
@Composable
internal fun <T> MenuRow(icon: ImageVector, title: String, options: List<Pair<T, String>>, current: T?, value: String? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    MenuBox({ open = it }) {
        SettingRow(
            icon,
            title,
            supporting = { Text(value ?: options.firstOrNull { it.first == current }?.second.orEmpty()) },
            trailing = { RowIcon(Icons.Rounded.UnfoldMore) },
            onClick = { open = true },
        )
        SheafMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, label) ->
                SheafMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        onPick(value)
                    },
                    trailingIcon = { if (value == current) Icon(Icons.Rounded.Check, contentDescription = SheafTheme.strings.current) },
                )
            }
        }
    }
}

/**
 * A setting chosen by its look: a tile for each choice with [picture] in it and its name under it. Four across where
 * they fit, else two by two.
 */
@Composable
internal fun <T> TileRow(
    icon: ImageVector,
    title: String,
    hint: String?,
    options: List<Pair<T, String>>,
    current: T,
    onPick: (T) -> Unit,
    picture: @Composable (T) -> Unit,
) {
    WideRow(icon, title, hint) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            val across = if (maxWidth / options.size >= 68.dp) options.size else (options.size + 1) / 2
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.chunked(across).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { (value, label) ->
                            val chosen = value == current
                            Column(
                                Modifier
                                    .weight(1f)
                                    .squish()
                                    .clip(MaterialTheme.shapes.medium)
                                    .selectable(selected = chosen, role = Role.RadioButton) { onPick(value) }
                                    .padding(bottom = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    Modifier.fillMaxWidth().height(64.dp),
                                    shape = MaterialTheme.shapes.medium,
                                    color = SheafTheme.extras.paper,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = if (chosen) {
                                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    },
                                ) {
                                    Box(contentAlignment = Alignment.Center) { picture(value) }
                                }
                                FittedLabel(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                        // A short last line keeps its tiles the size of the others.
                        repeat(across - line.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** The six accent seeds as round swatches; off while the wallpaper gives the colours. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccentRow(current: AccentSeed, enabled: Boolean, onPick: (AccentSeed) -> Unit) {
    val strings = SheafTheme.strings
    WideRow(
        Icons.Outlined.Palette,
        strings.accentColor,
        hint = if (enabled) null else strings.accentColorHint,
        value = if (enabled) strings.accentNames[current.ordinal] else null,
    ) {
        // One row of six where it fits, else two even rows of three, never four and an orphaned two.
        // The 48dp touch targets already leave a 12dp gap between the visible circles.
        BoxWithConstraints(Modifier.padding(top = 8.dp)) {
            val seeds = AccentSeed.entries
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = if (maxWidth < 400.dp) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (maxWidth >= 48.dp * seeds.size) seeds.size else (seeds.size + 1) / 2,
            ) {
                seeds.forEach { seed ->
                    val dark = MaterialTheme.colorScheme.surface.luminanceIsDark()
                    val swatch = remember(seed, dark) { sheafColorScheme(Color(seed.argb), dark) }
                    val chosen = seed == current
                    Box(
                        Modifier
                            .size(48.dp)
                            .squish(enabled = enabled)
                            .clip(CircleShape)
                            .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) { onPick(seed) }
                            .semantics {
                                contentDescription = strings.accentNames[seed.ordinal]
                                stateDescription = if (chosen) strings.selected else strings.notSelected
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (enabled) swatch.primaryContainer else swatch.primaryContainer.copy(alpha = 0.38f))
                                .border(if (chosen) 3.dp else 0.dp, if (chosen) swatch.primary.copy(alpha = if (enabled) 1f else 0.38f) else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(swatch.primary.copy(alpha = if (enabled) 1f else 0.38f)))
                            if (chosen) Icon(Icons.Rounded.Check, contentDescription = null, tint = swatch.onPrimary, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun Color.luminanceIsDark(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f

/** Note text size as a four-step slider between a small and a large letter, with the chosen size's name. */
@Composable
internal fun TextSizeRow(current: TextSize, onPick: (TextSize) -> Unit) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val sizes = TextSize.entries
    val at = sizes.indexOf(current)
    WideRow(Icons.Outlined.FormatSize, strings.textSize, value = strings.textSizeNames[at]) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(strings.textSizeGlyph, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
            Slider(
                value = at.toFloat(),
                onValueChange = { v ->
                    val size = sizes[v.roundToInt().coerceIn(0, sizes.lastIndex)]
                    if (size != current) {
                        haptics.tick()
                        onPick(size)
                    }
                },
                valueRange = 0f..sizes.lastIndex.toFloat(),
                steps = sizes.size - 2,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = strings.textSize
                    stateDescription = strings.textSizeNames[at]
                },
            )
            Text(strings.textSizeGlyph, fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}
