// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import app.sheaf.core.model.NoteId
import app.sheaf.core.designsystem.motion.boundsSpec
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut

/**
 * The shell's shared transition between a phone's list and its note: the row or card a note is opened from grows
 * into the note's page, and shrinks back into it on the way back. [visibility] is the side of the switch the
 * content is on (the list's or the note's).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Immutable
class NoteTransition(val shared: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

/** Set by the shell on a phone; elsewhere null, and notes open without the container transform. */
val LocalNoteTransition = compositionLocalOf<NoteTransition?> { null }

/** Marks this as note [id]'s container on its side of the transition: a list row or card, or the note's page. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.noteContainer(id: NoteId?): Modifier {
    val transition = LocalNoteTransition.current ?: return this
    if (id == null) return this
    val shape = MaterialTheme.shapes.large
    return with(transition.shared) {
        this@noteContainer.sharedBounds(
            rememberSharedContentState("note:${id.value}"),
            transition.visibility,
            enter = fadeIn(),
            exit = fadeOut(),
            boundsTransform = { _, _ -> boundsSpec() },
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}
