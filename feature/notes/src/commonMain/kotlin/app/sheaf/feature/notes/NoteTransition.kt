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
import app.sheaf.core.designsystem.motion.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition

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

/**
 * Marks this as note [id]'s container on its side of the transition: a list row or card, or the note's [page].
 *
 * The page lies over the card and comes and goes on it, while the card stays whole underneath. So what grows is one solid
 * sheet that turns from the card into the page, and the list is never seen through it.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.noteContainer(id: NoteId?, page: Boolean = false): Modifier {
    val transition = LocalNoteTransition.current ?: return this
    if (id == null) return this
    val shape = MaterialTheme.shapes.large
    return with(transition.shared) {
        this@noteContainer.sharedBounds(
            rememberSharedContentState("note:${id.value}"),
            transition.visibility,
            enter = if (page) fadeIn(tween(200)) else EnterTransition.None,
            exit = if (page) fadeOut(tween(160)) else ExitTransition.None,
            // A little springy, so that a note lands rather than stops, both on the screen and back in the list.
            boundsTransform = { _, _ -> boundsSpec(dampingRatio = 0.84f, stiffness = 330f) },
            // Held by the top, where the title is, so that it goes straight from the card to the page.
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            zIndexInOverlay = if (page) 1f else 0f,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}
