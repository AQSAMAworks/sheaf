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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.layout.Layout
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

/** From here on the system's text is so large that things that lie side by side go under each other. */
internal const val LARGE_TEXT = 1.3f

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

/** What a tap on a row leads to, said by the mark at its end: nothing to say, something more of Sheaf, or a page outside it. */
internal enum class RowEnd { Plain, Opens, Leaves }

@Composable
private fun RowMark(icon: ImageVector) = Icon(
    icon,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    // Beside the middle of the first line, where large text makes that a tall one.
    modifier = Modifier.padding(top = if (LocalDensity.current.fontScale > LARGE_TEXT) 8.dp else 0.dp).size(20.dp),
)

/**
 * One row: its [title], what it is set to ([value]) at the end of the same line where both fit whole and under it where
 * they don't, and a line that explains it. Pages have no icons on their rows: what a row shows is what it is set to.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val spot = LocalRowSpot.current
    // Under large text a row is many lines tall, and what is at its end belongs to the first.
    val across = if (LocalDensity.current.fontScale > LARGE_TEXT) Alignment.Top else Alignment.CenterVertically
    val headline: @Composable () -> Unit = { if (value == null) Text(title) else NameAndValue(title, value) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = paneShapes(spot.index, spot.count),
            colors = spotColors(),
            modifier = Modifier.squish().then(modifier).paneRim(spot.index, spot.count),
            verticalAlignment = across,
            supportingContent = supporting,
            trailingContent = trailing,
            content = headline,
        )
    } else {
        SegmentedListItem(
            shapes = paneShapes(spot.index, spot.count),
            colors = spotColors(),
            modifier = modifier.paneRim(spot.index, spot.count),
            verticalAlignment = across,
            supportingContent = supporting,
            trailingContent = trailing,
            content = headline,
        )
    }
}

/** A name with its value across from it, or under it when the two don't fit whole on one line. */
@Composable
private fun NameAndValue(title: String, value: String) {
    Layout({
        Text(title)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }) { (name, said), room ->
        val gap = 16.dp.roundToPx()
        val wide = room.copy(minWidth = 0, minHeight = 0)
        val beside = room.hasBoundedWidth && name.maxIntrinsicWidth(room.maxHeight) + gap + said.maxIntrinsicWidth(room.maxHeight) <= room.maxWidth
        val first = name.measure(wide)
        val second = said.measure(wide)
        if (beside) {
            val tall = maxOf(first.height, second.height)
            layout(room.maxWidth, tall) {
                first.placeRelative(0, (tall - first.height) / 2)
                second.placeRelative(room.maxWidth - second.width, (tall - second.height) / 2)
            }
        } else {
            layout(maxOf(first.width, second.width), first.height + second.height) {
                first.placeRelative(0, 0)
                second.placeRelative(0, first.height)
            }
        }
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    hint: String?,
    checked: Boolean,
    enabled: Boolean = true,
    supporting: (@Composable () -> Unit)? = hint?.let { { Text(it) } },
    onChecked: (Boolean) -> Unit,
) {
    val spot = LocalRowSpot.current
    SettingRow(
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
internal fun ActionRow(title: String, hint: String?, end: RowEnd = RowEnd.Plain, value: String? = null, onClick: (() -> Unit)?) {
    SettingRow(
        title,
        value = value,
        supporting = hint?.let { { Text(it) } },
        trailing = when (end) {
            RowEnd.Plain -> null
            RowEnd.Opens -> ({ RowMark(Icons.AutoMirrored.Rounded.KeyboardArrowRight) })
            RowEnd.Leaves -> ({ RowMark(Icons.AutoMirrored.Rounded.OpenInNew) })
        },
        onClick = onClick,
    )
}

/** A row whose control lies under its name and takes the row's whole width. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WideRow(title: String?, hint: String? = null, value: String? = null, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val spot = LocalRowSpot.current
    val all: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            if (title != null) if (value != null) NameAndValue(title, value) else Text(title)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
    val shapes = paneShapes(spot.index, spot.count)
    if (onClick != null) {
        SegmentedListItem(onClick = onClick, shapes = shapes, colors = spotColors(), modifier = Modifier.squish().paneRim(spot.index, spot.count), content = all)
    } else {
        SegmentedListItem(shapes = shapes, colors = spotColors(), modifier = Modifier.paneRim(spot.index, spot.count), content = all)
    }
}

/**
 * A setting with a few short choices, as connected segmented buttons under its name. The buttons take the row's
 * whole width.
 * When a label still wouldn't fit whole in its button (a 320dp phone with a large font, a long translation), the
 * choices stack as a list of radio buttons instead, so no label is ever cut. The rows decide together: when any
 * choice row on the page would stack, they all do, so two rows on one page never look like two different controls.
 */
@Composable
internal fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, current: T, hint: String? = null, onPick: (T) -> Unit) {
    WideRow(title, hint) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            val fits = (LocalChoiceSets.current + listOf(options.map { it.second })).all { segmentsFit(maxWidth, it) }
            if (fits) Segments(options, current, onPick) else Radios(options.map { (value, label) -> RadioOption(value, label) }, current, onPick)
        }
    }
}

/** [options] as connected buttons sharing the whole width; the chosen one is filled and rounder than the others. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> Segments(options: List<Pair<T, String>>, current: T, onPick: (T) -> Unit) {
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
                FittedLabel(label, LocalTextStyle.current, LocalContentColor.current)
            }
        }
    }
}

internal class RadioOption<T>(val value: T, val label: String, val hint: String? = null)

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
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RadioButton(selected = option.value == current, onClick = null)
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


/** Whether [labels] fit whole as segmented buttons sharing [rowWidth], with the text of this device. */
@Composable
internal fun segmentsFit(rowWidth: Dp, labels: List<String>): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    return with(LocalDensity.current) { segmentsFitWidths(rowWidth, labels.map { measurer.measure(it, style, maxLines = 1).size.width.toDp() }) }
}

/**
 * Whether labels of [labelWidths] fit whole as segmented buttons sharing [rowWidth] evenly. It only gets easier as the row
 * widens, so a row that fits on a small phone fits on every wider screen too.
 */
internal fun segmentsFitWidths(rowWidth: Dp, labelWidths: List<Dp>): Boolean = (labelWidths.maxOrNull() ?: 0.dp) + SegmentPadding <= rowWidth / labelWidths.size.coerceAtLeast(1)

/** A setting with more or longer choices: its value beside its name (in the words of [value], if it has its own), and a menu to change it. */
@Composable
internal fun <T> MenuRow(title: String, options: List<Pair<T, String>>, current: T?, value: String? = null, hint: String? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    MenuBox({ open = it }) {
        SettingRow(
            title,
            value = value ?: options.firstOrNull { it.first == current }?.second.orEmpty(),
            supporting = hint?.let { { Text(it) } },
            trailing = { RowMark(Icons.Rounded.UnfoldMore) },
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
 * they fit, else two by two. Without a [title] the heading over the card names it.
 */
@Composable
internal fun <T> TileRow(
    title: String?,
    hint: String?,
    options: List<Pair<T, String>>,
    current: T,
    onPick: (T) -> Unit,
    tall: Dp = 64.dp,
    picture: @Composable (T) -> Unit,
) {
    WideRow(title, hint) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = if (title == null) 4.dp else 12.dp)) {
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
                                    Modifier.fillMaxWidth().height(tall),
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

/** The six accent seeds as round swatches. While the [wallpaper] gives the colours none is chosen, and picking one takes them from it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccentRow(current: AccentSeed, wallpaper: Boolean, onPick: (AccentSeed) -> Unit) {
    val strings = SheafTheme.strings
    WideRow(
        strings.accentColor,
        hint = if (wallpaper) strings.accentColorHint else null,
        value = if (wallpaper) null else strings.accentNames[current.ordinal],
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
                    val chosen = !wallpaper && seed == current
                    Box(
                        Modifier
                            .size(48.dp)
                            .squish()
                            .clip(CircleShape)
                            .selectable(selected = chosen, role = Role.RadioButton) { onPick(seed) }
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
                                .background(swatch.primaryContainer)
                                .border(if (chosen) 3.dp else 0.dp, if (chosen) swatch.primary else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(swatch.primary))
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
    WideRow(strings.textSize, value = strings.textSizeNames[at]) {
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
