// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Folder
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
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The icons a folder can wear, by the key the store keeps: a curated set of Material Rounded icons for the kinds
 * of things people file. The plain folder is the default and has no key.
 */
val FolderIcons: List<Pair<String, ImageVector>> = listOf(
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

/** The icon for a folder's stored [key], else the plain folder ([filled] when it stands for the list on show). */
fun folderIcon(key: String?, filled: Boolean = false): ImageVector =
    key?.let(iconsByKey::get) ?: if (filled) Icons.Rounded.Folder else Icons.Outlined.Folder
