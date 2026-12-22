// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.RadioButton
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.AnimatedAppIcon
import app.sheaf.core.designsystem.AppIconArtwork
import app.sheaf.core.designsystem.AppIconMask
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.tick
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppIconCollection
import app.sheaf.core.model.AppSettings

/**
 * The app's 40 icons: an interactive hero stage (drag for adaptive parallax, tap to replay its opening animation, or
 * preview the full-screen launch reveal), adaptive mask & themed monochrome preview toggles, collection filter chips,
 * and a responsive grid where every icon can be switched live.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun AppIconRow(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onPreviewLaunch: (AppIcon) -> Unit,
) {
    val strings = SheafTheme.strings
    val haptics = LocalHapticFeedback.current
    val current = settings.appIcon
    var selectedCollection by remember { mutableStateOf<AppIconCollection?>(null) }
    var previewMask by remember { mutableStateOf(AppIconMask.Squircle) }
    var replayKey by remember { mutableIntStateOf(0) }
    var dragTarget by remember { mutableStateOf(Offset.Zero) }
    val parallax by animateOffsetAsState(
        targetValue = dragTarget,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "icon parallax",
    )

    val visibleIcons = remember(selectedCollection) {
        if (selectedCollection == null) {
            AppIcon.entries.sortedBy {
                when (it.collection) {
                    AppIconCollection.Signature -> 0
                    AppIconCollection.Studio -> 1
                    AppIconCollection.Classic -> 2
                }
            }
        } else {
            AppIcon.entries.filter { it.collection == selectedCollection }
        }
    }
    val skill = current.skillTag
    val collectionBadge = when {
        skill != null -> strings.appIconCraftedWith(skill)
        current.collection == AppIconCollection.Signature -> strings.appIconSignature
        else -> strings.appIconClassic
    }
    val animationName = strings.appIconAnimationNames[current.animation.ordinal]

    WideRow(Icons.Outlined.Apps, strings.appIcon, value = "${AppIcon.entries.size}") {
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Interactive hero stage: drag for live adaptive parallax, tap to replay its opening animation.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AnimatedAppIcon(
                    icon = current,
                    mask = previewMask,
                    parallax = parallax,
                    replayKey = replayKey,
                    play = true,
                    modifier = Modifier
                        .size(88.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = { dragTarget = Offset.Zero },
                                onDragCancel = { dragTarget = Offset.Zero },
                            ) { change, amount ->
                                change.consume()
                                dragTarget = Offset(
                                    x = (dragTarget.x + amount.x * 0.35f).coerceIn(-12f, 12f),
                                    y = (dragTarget.y + amount.y * 0.35f).coerceIn(-12f, 12f),
                                )
                            }
                        }
                        .clickable {
                            haptics.tick()
                            replayKey++
                        },
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(strings.appIconNames[current.ordinal], style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconMetaBadge(collectionBadge, primary = current.collection == AppIconCollection.Signature)
                        IconMetaBadge(animationName, primary = false)
                    }
                    // Always room for two lines, so the icons below don't jump from one choice to the next.
                    Text(
                        strings.appIconIdeas[current.ordinal],
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        minLines = 2,
                    )
                }
            }

            // Replay inline motion or open the full-screen launch animation preview.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = {
                        haptics.tick()
                        replayKey++
                    },
                    label = { Text(strings.appIconReplay) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = {
                        haptics.tick()
                        onPreviewLaunch(current)
                    },
                    label = { Text(strings.appIconLaunchPreview) },
                    leadingIcon = { Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }

            // Adaptive launcher mask & Android 13+ themed monochrome preview selector.
            val maskOptions = listOf(
                AppIconMask.Squircle to strings.appIconShapeSquircle,
                AppIconMask.Circle to strings.appIconShapeCircle,
                AppIconMask.RoundedSquare to strings.appIconShapeRounded,
                AppIconMask.Monochrome to strings.appIconShapeMono,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(maskOptions, key = { it.first.name }) { (mask, label) ->
                    FilterChip(
                        selected = previewMask == mask,
                        onClick = {
                            haptics.tick()
                            previewMask = mask
                        },
                        label = { Text(label) },
                    )
                }
            }

            // Collection filter chips (All / Pure Creativity / Skill Studio / Classic).
            val collections = listOf(
                null to "${strings.appIconAll} (${AppIcon.entries.size})",
                AppIconCollection.Signature to "${strings.appIconSignature} (${AppIcon.entries.count { it.collection == AppIconCollection.Signature }})",
                AppIconCollection.Studio to "${strings.appIconStudio} (${AppIcon.entries.count { it.collection == AppIconCollection.Studio }})",
                AppIconCollection.Classic to "${strings.appIconClassic} (${AppIcon.entries.count { it.collection == AppIconCollection.Classic }})",
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(collections, key = { it.first?.name ?: "All" }) { (collection, label) ->
                    FilterChip(
                        selected = selectedCollection == collection,
                        onClick = {
                            haptics.tick()
                            selectedCollection = collection
                        },
                        label = { Text(label) },
                    )
                }
            }

            // Responsive adaptive grid: crisp 4..8 columns that never squish even with 40 icons.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = (maxWidth / AppIconCell).toInt().coerceIn(4, 8)
                val cell = minOf(maxWidth / columns, AppIconCell)
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    visibleIcons.chunked(columns).forEach { rowIcons ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            rowIcons.forEach { icon ->
                                AppIconChoice(
                                    icon = icon,
                                    mask = previewMask,
                                    chosen = icon == current,
                                    modifier = Modifier.size(cell),
                                ) {
                                    haptics.tick()
                                    onChange { it.copy(appIcon = icon) }
                                }
                            }
                            repeat(columns - rowIcons.size) { Spacer(Modifier.size(cell)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconMetaBadge(text: String, primary: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (primary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (primary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** The room each icon takes in the picker, its ring and its gap to the next included. */
private val AppIconCell = 64.dp

@Composable
private fun AppIconChoice(icon: AppIcon, mask: AppIconMask, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val strings = SheafTheme.strings
    val targetCorner = when {
        chosen -> 28
        mask == AppIconMask.RoundedSquare -> 22
        mask == AppIconMask.Squircle -> 34
        else -> 50
    }
    val corner by animateIntAsState(targetCorner, label = "icon corner")
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .padding(2.dp)
            .clip(shape)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onPick)
            .border(if (chosen) 3.dp else 0.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .padding(5.dp)
            .semantics {
                contentDescription = strings.appIconNames[icon.ordinal]
                stateDescription = if (chosen) strings.selected else strings.notSelected
            },
    ) {
        AppIconArtwork(icon = icon, mask = mask, shape = shape, modifier = Modifier.fillMaxSize())
    }
}
