// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.frames.FramePlace
import app.sheaf.core.designsystem.frames.FrameWatch
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.delay

/**
 * What a test of smoothness does with the app: the things people do most, on their own notes, with a rest after each so
 * that one doesn't run into the next. It only looks; nothing is written.
 */
internal class SmoothnessWalk(
    /** What scrolls the notes, as a list or as a gallery. */
    val scroll: ScrollableState,
    /** How far one throw of the list goes. */
    val far: Float,
    val showNotes: () -> Unit,
    val showCalendar: () -> Unit,
    val turnMonth: () -> Unit,
    /** Notes to open: the first few that no lock is on. */
    val open: suspend () -> List<NoteId>,
    val onOpen: (NoteId) -> Unit,
    val onClose: () -> Unit,
    /** Null where the drawer never moves. */
    val openDrawer: (suspend () -> Unit)?,
    val closeDrawer: suspend () -> Unit,
) {
    suspend fun run(watch: FrameWatch) {
        showNotes()
        delay(ARRIVE_MS)
        watch.during(FramePlace.Library) {
            repeat(THROWS) { throwBy(far) }
            repeat(THROWS) { throwBy(-far) }
        }
        watch.during(FramePlace.Note) {
            open().forEach { id ->
                onOpen(id)
                delay(ARRIVE_MS)
                onClose()
                delay(ARRIVE_MS)
            }
        }
        if (openDrawer != null) {
            watch.during(FramePlace.Sidebar) {
                repeat(2) {
                    openDrawer.invoke()
                    delay(REST_MS)
                    closeDrawer()
                    delay(REST_MS)
                }
            }
        }
        watch.during(FramePlace.Calendar) {
            showCalendar()
            delay(ARRIVE_MS)
            repeat(2) {
                turnMonth()
                delay(ARRIVE_MS)
            }
        }
    }

    private suspend fun throwBy(distance: Float) {
        scroll.animateScrollBy(distance, tween(THROW_MS, easing = LinearOutSlowInEasing))
        delay(REST_MS)
    }

    private companion object {
        const val THROWS = 3
        const val THROW_MS = 700
        const val ARRIVE_MS = 700L
        const val REST_MS = 160L
    }
}

/** Lies over the app while the test runs: takes every touch, which ends it, and says so. It stands still, so it costs no frames. */
@Composable
internal fun SmoothnessCover(onStop: () -> Unit) {
    val s = SheafTheme.strings
    Box(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = s.tapToStop, onClick = onStop).navigationBarsPadding().padding(24.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.background(MaterialTheme.colorScheme.inverseSurface, MaterialTheme.shapes.extraLarge).padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(s.testingSmoothness, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.inverseOnSurface)
            Text(s.tapToStop, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.8f))
        }
    }
}
