// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import app.sheaf.core.designsystem.FolderTones
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.folderTones
import app.sheaf.core.model.Folder

/**
 * The icons a folder can wear, by the key the store keeps: a curated set of Material Rounded icons for the kinds
 * of things people file. The plain folder is the default and has no key.
 */
internal val FolderIcons: List<Pair<String, ImageVector>> = listOf(
    "work" to Icons.Rounded.Work,
    "home" to Icons.Rounded.Home,
    "school" to Icons.Rounded.School,
    "travel" to Icons.Rounded.Flight,
    "restaurant" to Icons.Rounded.Restaurant,
    "shopping" to Icons.Rounded.ShoppingCart,
    "favorite" to Icons.Rounded.Favorite,
    "star" to Icons.Rounded.Star,
    "lightbulb" to Icons.Rounded.Lightbulb,
    "book" to Icons.AutoMirrored.Rounded.MenuBook,
    "music" to Icons.Rounded.MusicNote,
    "fitness" to Icons.Rounded.FitnessCenter,
    "savings" to Icons.Rounded.Savings,
    "code" to Icons.Rounded.Code,
    "palette" to Icons.Rounded.Palette,
    "pets" to Icons.Rounded.Pets,
)

private val iconsByKey = FolderIcons.toMap()

/** A folder's icon: its own, else the plain folder (filled when it is the list on show). */
internal fun folderIcon(folder: Folder?, selected: Boolean = false): ImageVector =
    folder?.icon?.let(iconsByKey::get) ?: if (selected) Icons.Rounded.Folder else Icons.Outlined.Folder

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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val tones = folderTones(shown)
                Box(
                    Modifier.size(56.dp).clip(MaterialTheme.shapes.large)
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
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

@Composable
private fun Swatch(color: FolderColor?, name: String, chosen: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fill = color?.let { scheme.folderTones(it).accent } ?: scheme.surfaceContainerHighest
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(if (chosen) 3.dp else 1.dp, if (chosen) scheme.onSurface else scheme.outlineVariant, CircleShape)
            .padding(if (chosen) 5.dp else 0.dp)
            .clip(CircleShape)
            .background(fill)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (chosen && color == null) Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun IconChoice(icon: ImageVector, name: String, chosen: Boolean, tint: Color, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (chosen) scheme.secondaryContainer else scheme.surfaceContainerHigh)
            .selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (chosen) scheme.onSecondaryContainer else tint)
    }
}
