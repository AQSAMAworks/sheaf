// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import app.sheaf.core.model.NoteId

/**
 * Passive, zero-recomposition registry of where each visible note card sits on screen, used by the phone shell to
 * animate a note page growing out of its card and shrinking back into it purely inside a GPU `graphicsLayer`
 * (avoiding LookaheadScope double-layout and SharedTransitionLayout overlay overhead at 120fps).
 */
@Stable
class NoteBoundsRegistry {
    private val bounds = HashMap<NoteId, Rect>(32)

    fun record(id: NoteId, rect: Rect) {
        bounds[id] = rect
    }

    fun remove(id: NoteId) {
        bounds.remove(id)
    }

    operator fun get(id: NoteId): Rect? = bounds[id]
}

/** Provided by the phone shell so visible rows, gallery cards and pinned cards record their root bounds passively. */
val LocalNoteBounds = staticCompositionLocalOf<NoteBoundsRegistry?> { null }

/**
 * Records this row or card's root bounds in [LocalNoteBounds] without triggering recompositions or lookahead passes.
 */
@Composable
fun Modifier.noteContainer(id: NoteId?, page: Boolean = false): Modifier {
    if (page || id == null) return this
    val registry = LocalNoteBounds.current ?: return this
    return this then NoteBoundsElement(registry, id)
}

private data class NoteBoundsElement(val registry: NoteBoundsRegistry, val id: NoteId) : ModifierNodeElement<NoteBoundsNode>() {
    override fun create() = NoteBoundsNode(registry, id)

    override fun update(node: NoteBoundsNode) {
        if (node.id != id) {
            node.registry.remove(node.id)
            node.id = id
        }
        node.registry = registry
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "noteContainer"
        properties["id"] = id.value
    }
}

private class NoteBoundsNode(var registry: NoteBoundsRegistry, var id: NoteId) : Modifier.Node(), GlobalPositionAwareModifierNode {
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) registry.record(id, coordinates.boundsInRoot())
    }

    override fun onDetach() {
        registry.remove(id)
    }
}
