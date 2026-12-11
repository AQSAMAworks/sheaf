// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search

/** Root of the app on every platform. Navigation and real screens arrive in later stages. */
@Composable
fun SheafApp(darkTheme: Boolean? = null) {
    if (darkTheme == null) SheafTheme { Shell() } else SheafTheme(darkTheme = darkTheme) { Shell() }
}

@Composable
private fun Shell() {
    val colors = SheafTheme.colors
    Box(Modifier.fillMaxSize().background(colors.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = SheafDimens.screenPadding, vertical = 24.dp),
        ) {
            Text("All notes", style = SheafTheme.typography.title, color = colors.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                "Nothing here yet. Tap + to write your first note.",
                style = SheafTheme.typography.preview,
                color = colors.inkMuted,
            )
        }
        Dock(Modifier.align(Alignment.BottomCenter))
    }
}

/** The thumb-zone dock: new note, search, library. Same layout as the approved home mockup. */
@Composable
private fun Dock(modifier: Modifier = Modifier) {
    val colors = SheafTheme.colors
    val shapes = SheafTheme.shapes
    Column(modifier.fillMaxWidth().background(colors.background)) {
        Box(Modifier.fillMaxWidth().height(SheafDimens.hairline).background(colors.divider))
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(SheafDimens.fab)
                    .clip(shapes.fab)
                    .background(colors.accent)
                    .semantics { contentDescription = "New note" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Plus, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(26.dp))
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(SheafDimens.dockControl)
                    .clip(shapes.pill)
                    .background(colors.surface)
                    .border(SheafDimens.hairline, colors.border, shapes.pill)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Lucide.Search, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(20.dp))
                Text("Search your notes", style = SheafTheme.typography.control, color = colors.inkMuted)
            }
            RoundIcon(Lucide.Folder, "Library: folders and tags")
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String) {
    val colors = SheafTheme.colors
    val shapes = SheafTheme.shapes
    Box(
        Modifier
            .size(SheafDimens.dockControl)
            .clip(shapes.pill)
            .background(colors.surface)
            .border(SheafDimens.hairline, colors.border, shapes.pill)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = colors.inkSecondary, modifier = Modifier.size(22.dp))
    }
}
