// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.text.style.TextAlign
import app.sheaf.core.designsystem.motion.animateIntAsState
import app.sheaf.core.designsystem.motion.animateOffsetAsState
import app.sheaf.core.designsystem.motion.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.AnimatedAppIcon
import app.sheaf.core.designsystem.AppIconArtwork
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppIconCollection
import app.sheaf.core.model.AppSettings
import app.sheaf.core.designsystem.motion.squish

/**
 * The app's icons: the chosen one large, which leans under a finger and opens again when it is touched, with its name and
 * the idea in it, a way to see it open over the whole screen, and all of them to pick from.
 */
@Composable
internal fun AppIconRow(
    settings: AppSettings,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onPreviewLaunch: (AppIcon) -> Unit,
) {
    val strings = SheafTheme.strings
    val current = settings.appIcon
    var replayKey by remember { mutableIntStateOf(0) }
    var dragTarget by remember { mutableStateOf(Offset.Zero) }
    val parallax by animateOffsetAsState(
        targetValue = dragTarget,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "icon parallax",
    )
    WideRow(null) {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedAppIcon(
                icon = current,
                parallax = parallax,
                replayKey = replayKey,
                play = true,
                modifier = Modifier
                    .size(112.dp)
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
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = strings.appIconLaunchAnimation) { replayKey++ },
            )
            Text(strings.appIconNames[current.ordinal], style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
            // Always room for two lines, so the icons below don't jump from one choice to the next.
            Text(
                strings.appIconIdeas[current.ordinal],
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                minLines = 2,
                modifier = Modifier.padding(top = 4.dp),
            )
            FilledTonalButton(onClick = { onPreviewLaunch(current) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding, modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                Text(strings.appIconLaunchPreview)
            }

            // As many across as fit whole, and never squeezed.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = (maxWidth / AppIconCell).toInt().coerceIn(4, 8)
                val cell = minOf(maxWidth / columns, AppIconCell)
                Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconsInOrder.chunked(columns).forEach { rowIcons ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            rowIcons.forEach { icon -> AppIconChoice(icon = icon, chosen = icon == current, modifier = Modifier.size(cell)) { onChange { it.copy(appIcon = icon) } } }
                            repeat(columns - rowIcons.size) { Spacer(Modifier.size(cell)) }
                        }
                    }
                }
            }
        }
    }
}

/** Sheaf's own family first, then the newest. */
private val IconsInOrder = AppIcon.entries.sortedBy { listOf(AppIconCollection.Classic, AppIconCollection.Signature, AppIconCollection.Studio).indexOf(it.collection) }

/** The room each icon takes in the picker, its ring and its gap to the next included. */
private val AppIconCell = 64.dp

@Composable
private fun AppIconChoice(icon: AppIcon, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val strings = SheafTheme.strings
    val corner by animateIntAsState(if (chosen) 28 else 34, label = "icon corner")
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .padding(2.dp)
            .squish(tilt = 4f)
            .clip(shape)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onPick)
            .border(if (chosen) 3.dp else 0.dp, if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .padding(5.dp)
            .semantics {
                contentDescription = strings.appIconNames[icon.ordinal]
                stateDescription = if (chosen) strings.selected else strings.notSelected
            },
    ) {
        AppIconArtwork(icon = icon, shape = shape, modifier = Modifier.fillMaxSize())
    }
}
