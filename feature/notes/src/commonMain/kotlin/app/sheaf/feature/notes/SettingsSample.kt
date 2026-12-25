// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.family
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.sizeSpec
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.PaperStyle

/**
 * A live preview of Sheaf's look: shows the chosen theme, accent, paper, font, text scale, checklists, folder/tag pills,
 * and glass style. Auto-collapses into a compact yet informative live bar while scrolling, and can be expanded or
 * collapsed manually at any time.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LookSample(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    collapsed: Boolean = false,
    onToggleCollapsed: (() -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val scale = settings.textSize.scale
    val body = type.bodyLarge.sampled(scale, settings.font)
    val line = with(LocalDensity.current) { body.lineHeight.toDp() }
    val glassOn = Experiment.LiquidGlass in settings.experiments
    val fontLabel = when {
        settings.font != NoteFont.Default -> strings.fontSettingNames[settings.font.ordinal]
        strings.rightToLeft && settings.arabicFont != null -> settings.arabicFont!!.title
        !strings.rightToLeft && settings.latinFont != null -> settings.latinFont!!.title
        settings.arabicFont != null -> settings.arabicFont!!.title
        settings.latinFont != null -> settings.latinFont!!.title
        else -> strings.fontSettingNames[settings.font.ordinal]
    }
    val sizeLabel = strings.textSizeNames[settings.textSize.ordinal]
    val border = if (SheafTheme.extras.paper == SheafTheme.extras.ground) {
        BorderStroke(1.dp, colors.outlineVariant)
    } else {
        BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.45f))
    }

    Surface(
        modifier
            .fillMaxWidth()
            .semantics { contentDescription = strings.samplePage }
            .testTag("appearance:sample"),
        shape = MaterialTheme.shapes.large,
        color = SheafTheme.extras.paper,
        contentColor = colors.onSurface,
        border = border,
    ) {
        AnimatedContent(
            targetState = collapsed,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
            modifier = Modifier
                .paper(settings.paper, if (collapsed) 12.dp else line)
                .animateContentSize(sizeSpec()),
            label = "look sample",
        ) { compact ->
            if (compact) {
                // Compact live preview bar: keeps paper, theme, accent swatch, live-styled title and key active pills visible.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (onToggleCollapsed != null) {
                                Modifier.clickable(
                                    role = Role.Button,
                                    onClickLabel = strings.sampleExpandPreview,
                                    onClick = onToggleCollapsed,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(colors.primary))
                    Text(
                        strings.sampleTitle,
                        style = type.titleMedium.sampled(scale.coerceAtMost(1.15f), settings.font).copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = CircleShape,
                        color = colors.secondaryContainer.copy(alpha = 0.85f),
                        contentColor = colors.onSecondaryContainer,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (glassOn) Icon(Icons.Outlined.WaterDrop, contentDescription = null, modifier = Modifier.size(12.dp))
                            Text(
                                "$fontLabel · $sizeLabel",
                                style = type.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onToggleCollapsed != null) {
                        IconButton(
                            onClick = onToggleCollapsed,
                            modifier = Modifier.size(34.dp).testTag("sample:toggle"),
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = strings.sampleExpandPreview,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else {
                // Full rich preview card showcasing title, pin, folder, hashtag, body text, checklist, and active style strip.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            strings.sampleTitle,
                            style = type.titleLarge.sampled(scale, settings.font).copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (onToggleCollapsed != null) {
                            IconButton(
                                onClick = onToggleCollapsed,
                                modifier = Modifier.size(34.dp).testTag("sample:toggle"),
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = strings.sampleCollapsePreview,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    if (settings.showNoteDate) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.sampleDate, style = type.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
                            SamplePill(
                                container = colors.secondaryContainer.copy(alpha = 0.78f),
                                ink = colors.onSecondaryContainer,
                                text = strings.sampleFolder,
                                icon = { Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(13.dp)) },
                            )
                            SamplePill(
                                container = colors.primaryContainer.copy(alpha = 0.72f),
                                ink = colors.onPrimaryContainer,
                                text = strings.tag(strings.sampleTag),
                            )
                        }
                    }
                    Text(
                        strings.textSample,
                        style = body,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckBox, contentDescription = null, tint = colors.primary, modifier = Modifier.size(19.dp))
                            Text(
                                strings.sampleTodo,
                                style = body.copy(textDecoration = TextDecoration.LineThrough),
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckBoxOutlineBlank, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(19.dp))
                            Text(
                                strings.sampleSecondTodo,
                                style = body,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(
                        Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(colors.primary))
                        Text(
                            buildString {
                                append(fontLabel)
                                append(" · ")
                                append(sizeLabel)
                                if (glassOn) {
                                    append(" · ")
                                    append(if (settings.glass == GlassLook.Clear) strings.glassClear else strings.glassFrosted)
                                }
                            },
                            style = type.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SamplePill(
    container: Color,
    ink: Color,
    text: String,
    icon: (@Composable () -> Unit)? = null,
) {
    Surface(shape = CircleShape, color = container, contentColor = ink) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            icon?.invoke()
            Text(text, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TextStyle.sampled(scale: Float, font: NoteFont): TextStyle = copy(
    fontSize = if (fontSize.isSpecified) fontSize * scale else fontSize,
    lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight,
    fontFamily = font.family ?: fontFamily,
)

/** The ruled lines or the grid of [style], [step] apart. */
@Composable
internal fun Modifier.paper(style: PaperStyle, step: Dp): Modifier {
    if (style == PaperStyle.Plain) return this
    val ink: Color = SheafTheme.extras.paperLine
    return drawBehind {
        val gap = step.toPx()
        val stroke = 1.dp.toPx()
        var y = gap
        while (y < size.height) {
            drawLine(ink, Offset(0f, y), Offset(size.width, y), stroke)
            y += gap
        }
        if (style == PaperStyle.Grid) {
            var x = gap
            while (x < size.width) {
                drawLine(ink, Offset(x, 0f), Offset(x, size.height), stroke)
                x += gap
            }
        }
    }
}
