// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.FolderIcons
import app.sheaf.core.designsystem.FolderTones
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.folderIcon
import app.sheaf.core.designsystem.folderTones
import app.sheaf.core.model.Folder
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateDpAsState
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.bounceOn
import app.sheaf.core.designsystem.motion.pop
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.squish

/** A folder's icon: its own, else the plain folder (filled when it is the list on show). */
internal fun folderIcon(folder: Folder?, selected: Boolean = false): ImageVector = folderIcon(folder?.icon, selected)

/** A folder's colour in the current scheme, or null for the plain folder. */
@Composable
internal fun folderTones(folder: Folder?): FolderTones? =
    FolderColor.of(folder?.color)?.let { MaterialTheme.colorScheme.folderTones(it) }

/** The tint of a folder's icon: its colour, else [plain]. */
@Composable
internal fun folderTint(folder: Folder?, plain: Color = MaterialTheme.colorScheme.onSurfaceVariant): Color =
    folderTones(folder)?.accent ?: plain

/** A folder's icon in its colour, at [size]. */
@Composable
internal fun FolderGlyph(folder: Folder?, modifier: Modifier = Modifier, selected: Boolean = false, size: Dp = 24.dp, plain: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(folderIcon(folder, selected), contentDescription = null, tint = folderTint(folder, plain), modifier = modifier.size(size))
}

/**
 * Picks a folder's colour and icon: a row of swatches drawn from the scheme (the first is plain), then the icons
 * in the chosen colour. Each choice applies at once, so the drawer behind the sheet shows it as it is made.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FolderLookSheet(folder: Folder, onChange: (color: String?, icon: String?) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    var color by remember(folder.id) { mutableStateOf(folder.color) }
    var icon by remember(folder.id) { mutableStateOf(folder.icon) }
    val shown = folder.copy(color = color, icon = icon)
    SheafSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val tones = folderTones(shown)
                Box(
                    Modifier.size(56.dp).bounceOn(color to icon).clip(MaterialTheme.shapes.large)
                        .background(tones?.container ?: MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    FolderGlyph(shown, size = 28.dp, plain = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    Text(folder.name, style = MaterialTheme.typography.titleLarge, maxLines = 2)
                    Text(strings.folderLook, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(strings.folderColor, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Swatch(null, strings.plainFolder, chosen = color == null) {
                    color = null
                    onChange(null, icon)
                }
                FolderColor.entries.forEach { option ->
                    Swatch(option, strings.folderColorName(option.key), chosen = color == option.key) {
                        color = option.key
                        onChange(option.key, icon)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(strings.folderIcon, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            val tint = folderTint(shown, MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IconChoice(Icons.Outlined.Folder, strings.plainFolder, chosen = icon == null, tint = tint) {
                    icon = null
                    onChange(color, null)
                }
                FolderIcons.forEach { (key, vector) ->
                    IconChoice(vector, strings.folderIconName(key), chosen = icon == key, tint = tint) {
                        icon = key
                        onChange(color, key)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(strings.done) }
            }
        }
    }
}

/** One colour to give a folder: its dot, which draws in as a ring closes around it once it is chosen. */
@Composable
internal fun Swatch(color: FolderColor?, name: String, chosen: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fill = color?.let { scheme.folderTones(it).accent } ?: scheme.surfaceContainerHighest
    val drawnIn by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 520f), label = "swatch")
    Box(
        Modifier
            .size(48.dp)
            .squish()
            .clip(CircleShape)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .drawBehind {
                val ring = 2.5.dp.toPx()
                val whole = 19.dp.toPx()
                drawCircle(fill, radius = whole - 4.dp.toPx() * drawnIn)
                if (color == null) drawCircle(scheme.outlineVariant, radius = whole - 4.dp.toPx() * drawnIn, style = Stroke(1.dp.toPx()))
                if (drawnIn > 0f) drawCircle(scheme.primary, radius = whole + 1.dp.toPx(), alpha = drawnIn.coerceIn(0f, 1f), style = Stroke(ring))
            },
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) {
            val ink = if (color == null) scheme.onSurfaceVariant else if (fill.luminance() > 0.4f) Color.Black.copy(alpha = 0.75f) else Color.White
            Icon(Icons.Rounded.Check, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp).graphicsLayer { scaleX = drawnIn; scaleY = drawnIn })
        }
    }
}

/** One icon to give a folder, on a tile that rounds itself and fills once it is chosen. */
@Composable
internal fun IconChoice(icon: ImageVector, name: String, chosen: Boolean, tint: Color, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (chosen) 24.dp else 14.dp, spring(dampingRatio = 0.6f, stiffness = 500f), label = "icon corner")
    val ground by animateColorAsState(if (chosen) scheme.secondaryContainer else scheme.surfaceContainerHigh, label = "icon ground")
    Box(
        Modifier
            .size(48.dp)
            .squish()
            .clip(RoundedCornerShape(corner))
            .background(ground)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (chosen) scheme.onSecondaryContainer else tint, modifier = Modifier.pop(chosen))
    }
}
