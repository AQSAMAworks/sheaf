// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.LocalPageMoment
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.model.NoteId

/**
 * The end of a note: a small picture of where it lies on the map and what lies around it. The map itself, only held still, so
 * the way there needs no explaining: a tap goes on into it.
 */
@Composable
fun NoteSurroundings(map: NoteMapState, id: NoteId, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val density = LocalDensity.current
    // It is worked out once the page is there, and keeps its room until then.
    val ready = LocalPageMoment.current.arrived
    val small = remember(id) { NoteMapState(startChosen = id).apply { still = true } }
    // Read here, so that what is linked while the note is open is in its picture too.
    val (all, loaded, offers) = Triple(map.map, map.loaded, map.offers)
    SideEffect {
        small.map = all
        small.loaded = loaded
        small.offers = offers
    }
    LaunchedEffect(small) { small.standOpen() }
    Column(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp)) {
        Text(
            strings.aroundThisNote,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
        )
        Box(
            Modifier
                .squish()
                .fillMaxWidth()
                .height(200.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(SheafTheme.extras.ground)
                .onSizeChanged { size ->
                    val window = with(density) { MapWindow(size.width.toDp().value, size.height.toDp().value, top = 8f, bottom = 6f, left = 4f, right = 4f) }
                    small.window = window
                }
                .clickable(role = Role.Button, onClickLabel = strings.showOnNoteMap, onClick = onClick)
                .semantics { contentDescription = strings.showOnNoteMap }
                .testTag("note-surroundings"),
        ) {
            if (ready && map.loaded) Picture(small, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun Picture(small: NoteMapState, modifier: Modifier) {
    val look = rememberMapLook(small.map)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    LaunchedEffect(small, small.map, small.window) {
        val sheet = small.chosenSheet ?: return@LaunchedEffect
        val sheets = small.map.sheets
        // The note in the middle with those that are close; the others come to the edge.
        val around = small.near.map { sheets[it.sheet] }.sortedBy { hypot(it.x - sheets[sheet].x, it.y - sheets[sheet].y) }
        val fit = (around.size downTo 0).firstNotNullOf { count ->
            val bounds = MapBounds.around(around.take(count) + sheets[sheet])!!
            small.window.fit(bounds, most = 0.62f, least = 0.02f).takeIf { it.scale >= LEAST_SCALE || count == 0 }
        }
        small.moveTo(fit)
    }
    Box(modifier.noteMap(small, look, measurer))
}

/** The smallest a sheet may be in the picture. */
private const val LEAST_SCALE = 0.3f
