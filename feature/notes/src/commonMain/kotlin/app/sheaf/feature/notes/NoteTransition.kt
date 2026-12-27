// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A phone's list as the shell needs to know it while a note grows out of its row or card and goes back into it: where
 * each one is, its picture, and whether the list can be seen at all.
 *
 * The list stays composed under an open note. Building it again was what made closing a note stutter.
 */
@Stable
class NoteCards {
    /** A page lies over the whole list: it isn't drawn, and hears of changes only once they have settled. */
    var covered by mutableStateOf(false)

    /** A page is about to come over the list, which keeps still for it: a note just made isn't put in while its page rises. */
    var held by mutableStateOf(false)

    /** What the list's notes wait for, see [settlingWhile]. */
    internal val waits: Boolean get() = covered || held

    /** The map lies over the list, so notes come out of its sheets and go back into them. */
    var onMap by mutableStateOf(false)

    private val cards = LinkedHashSet<NoteCard>()

    internal fun add(card: NoteCard) {
        cards += card
    }

    internal fun remove(card: NoteCard) {
        cards -= card
    }

    /** The row or card of [id] that is on screen by [seen], if one is. */
    fun find(id: NoteId, seen: (LayoutCoordinates) -> Boolean): NoteCard? =
        cards.firstOrNull { card -> card.onMap == onMap && card.id == id && card.place?.let { it.isAttached && seen(it) } == true }

    /** The rows and cards of the list itself that [seen] says are on screen. */
    internal fun listed(seen: (LayoutCoordinates) -> Boolean): List<NoteCard> = cards.filter { card -> !card.onMap && card.place?.let { it.isAttached && seen(it) } == true }
}

/** One row or card of a phone's list. While it is [lifted] the shell draws it, as the start of the page, and the list doesn't. */
@Stable
class NoteCard internal constructor(internal var id: NoteId, var color: Color, var corner: Dp, internal val onMap: Boolean = false) {
    var lifted by mutableStateOf(false)

    /** Its [picture] is kept while the list still draws it, so that it is there in the very frame the card is [lifted]. */
    var pictured by mutableStateOf(false)

    /** Where it is. Asked for as it is drawn, so the page goes back to where the card is by then. */
    var place: LayoutCoordinates? = null
        internal set

    /** What it looks like, once the list has been drawn with it [pictured] or [lifted]. */
    var picture: GraphicsLayer? = null
        internal set

    /** Back in the list as any other. */
    fun settle() {
        lifted = false
        pictured = false
    }
}

/** Set by the shell on a phone; elsewhere null, and notes open beside the list without moving. */
val LocalNoteCards = staticCompositionLocalOf<NoteCards?> { null }

/** Marks this as the row or card note [id] is opened from, or [onMap] its sheet there: filled with [color], its corners [corner] at the least. */
@Composable
fun Modifier.noteContainer(id: NoteId?, color: Color, corner: Dp = 6.dp, onMap: Boolean = false): Modifier {
    val cards = LocalNoteCards.current ?: return this
    return if (id == null) this else this then NoteCardElement(cards, id, color, corner, onMap)
}

private data class NoteCardElement(val cards: NoteCards, val id: NoteId, val color: Color, val corner: Dp, val onMap: Boolean) : ModifierNodeElement<NoteCardNode>() {
    override fun create() = NoteCardNode(cards, NoteCard(id, color, corner, onMap))

    override fun update(node: NoteCardNode) = node.update(cards, id, color, corner)

    override fun InspectorInfo.inspectableProperties() {
        name = "noteContainer"
        properties["id"] = id
    }
}

private class NoteCardNode(private var cards: NoteCards, private val card: NoteCard) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    fun update(cards: NoteCards, id: NoteId, color: Color, corner: Dp) {
        if (cards !== this.cards) {
            this.cards.remove(card)
            this.cards = cards
            cards.add(card)
        }
        // A row used again for another note isn't the one that was lifted.
        if (id != card.id) card.settle()
        card.id = id
        card.color = color
        card.corner = corner
    }

    override fun onAttach() = cards.add(card)

    override fun onDetach() {
        cards.remove(card)
        card.settle()
        card.place = null
        card.picture?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        card.picture = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        card.place = coordinates
    }

    override fun ContentDrawScope.draw() {
        if (!card.lifted && !card.pictured) return drawContent()
        val layer = card.picture ?: requireGraphicsContext().createGraphicsLayer().also { card.picture = it }
        layer.alpha = 1f
        layer.record { this@draw.drawContent() }
        if (!card.lifted) drawLayer(layer)
    }
}

/**
 * This flow for a list that may be [covered]: while it is, a change is passed on only once nothing has followed it for a
 * moment, or as soon as the list is seen again. So writing in a note doesn't lay out the list under it at every pause.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> Flow<T>.settlingWhile(covered: () -> Boolean): Flow<T> = transformLatest { value ->
    if (covered()) withTimeoutOrNull(SETTLE_MS) { snapshotFlow(covered).first { !it } }
    emit(value)
}

private const val SETTLE_MS = 1_500L
