// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.OverWindow
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.BlockId
import kotlinx.coroutines.flow.StateFlow

/**
 * What hangs at the caret while typing: the "/" menu, the notes to link to or a sum's result. The text field keeps
 * the focus and hands over the keys; this keeps which choice is highlighted, and each kind says what choosing does.
 *
 * @param at where in the block's text it hangs.
 * @param count how many choices there are, for the arrows to go round.
 * @param single one offer rather than a list: Tab takes it too, and the arrows go on moving the caret.
 */
internal class CaretMenu(
    val at: Int,
    val count: Int,
    private val single: Boolean = false,
    private val choose: (Int) -> Unit,
    private val dismiss: () -> Unit,
    private val content: @Composable (highlighted: Int) -> Unit,
) {
    private var highlighted by mutableIntStateOf(0)

    fun choose() = if (highlighted in 0 until count) choose(highlighted) else dismiss()

    /** Whether the menu took [event], a key going down. */
    fun onKey(event: KeyEvent): Boolean {
        val step = when (event.key) {
            Key.DirectionDown -> 1
            Key.DirectionUp -> -1
            else -> 0
        }
        return when {
            event.key == Key.Escape -> dismiss().let { true }
            event.key == Key.Enter || event.key == Key.NumPadEnter || (single && event.key == Key.Tab && !event.isShiftPressed) -> {
                // Nothing listed: the menu closes and Enter breaks the line as usual.
                val taken = count > 0
                choose()
                taken
            }
            step != 0 && !single -> {
                if (count > 0) highlighted = (highlighted + step).mod(count)
                true
            }
            else -> false
        }
    }

    /** The menu under its line in [layout], or above it when there is no room, clear of the toolbar and keyboard. */
    @Composable
    fun Show(layout: TextLayoutResult) {
        AtCaret(layout, at, onDismiss = dismiss) { content(highlighted) }
    }
}

/** The menu open in [block], if any. */
@Composable
internal fun rememberCaretMenu(controller: EditorController, block: BlockId, readOnly: Boolean): CaretMenu? {
    if (readOnly) return null
    val query = controller.slash.collectAsHere(block) { it.block }.value
    val sum = controller.sum.collectAsHere(block) { it.block }.value
    val menu = when {
        query == null -> sum?.let { rememberSumChip(controller, it) }
        query.mark == NOTE_LINK_MARK -> rememberNoteLinkMenu(controller, query)
        else -> rememberSlashMenu(controller, query)
    }
    // Enter from a soft keyboard reaches the note as text; the controller hands it over as a count.
    LaunchedEffect(query?.enter) { if (query != null && query.enter > 0) menu?.choose() }
    return menu
}

/** This state's value while it belongs to [block], else null, so only that block's field draws again with it. */
@Composable
private fun <T : Any> StateFlow<T?>.collectAsHere(
    block: BlockId,
    owner: (T) -> BlockId,
): State<T?> {
    val state = collectAsState()
    return remember(this, block) { derivedStateOf { state.value?.takeIf { owner(it) == block } } }
}

@Composable
private fun rememberSlashMenu(controller: EditorController, open: SlashQuery): CaretMenu {
    val strings = SheafTheme.strings
    val attaching = LocalAttaching.current
    val links = LocalNoteLinks.current != null
    return remember(controller, open.block, open.start, open.query, strings, attaching, links) {
        val choices = slashChoices(open.query, strings, attached = attaching.offered, links = links)
        val choose: (SlashChoice) -> Unit = { choice ->
            val attached = choice.attaches
            when {
                attached != null -> {
                    controller.clearSlash()
                    attaching.start(attached)
                }
                choice == SlashChoice.NoteLink -> controller.startNoteLink()
                else -> choice.kind?.let(controller::applySlash)
            }
        }
        CaretMenu(open.start, choices.size, choose = { choose(choices[it]) }, dismiss = controller::dismissSlash) { highlighted ->
            SlashMenu(choices, highlighted, strings, onChoose = choose)
        }
    }
}

/** [content] in a popup by the line of [layout] that [offset] is on; it never takes the focus from the text. */
@Composable
internal fun AtCaret(
    layout: TextLayoutResult,
    offset: Int,
    preferAbove: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val at = layout.getCursorRect(offset.coerceIn(0, layout.layoutInput.text.length))
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    Popup(
        popupPositionProvider = BelowLine(
            IntRect(at.left.toInt(), at.top.toInt(), at.right.toInt(), at.bottom.toInt()),
            gap,
            preferAbove = preferAbove,
            floor = LocalPageFloor.current(),
        ),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false),
        content = { OverWindow(content) },
    )
}

/** How tall a menu's list grows before it scrolls: about six choices. */
internal val CaretMenuMaxHeight = 288.dp

/** The card a menu at the caret sits on, under its [heading]. */
@Composable
internal fun CaretMenuSurface(heading: String, width: Dp, content: @Composable ColumnScope.() -> Unit) {
    GlassSurface(MaterialTheme.shapes.large, SheafTheme.extras.paperFloat, Modifier.width(width), depth = GlassDepth.Card, elevation = 6.dp) {
        Column(Modifier.padding(vertical = 8.dp)) {
            CaretMenuHeading(heading)
            content()
        }
    }
}

@Composable
internal fun CaretMenuHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/** A quiet line in place of the choices, when there are none. */
@Composable
internal fun CaretMenuNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/** One choice of a menu: an icon, its [label] and, under it, [supporting]; tinted while highlighted ([on]). */
@Composable
internal fun CaretMenuRow(icon: ImageVector, label: String, on: Boolean, supporting: String? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val quiet = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp)
            .background(if (on) colors.secondaryContainer else Color.Transparent, MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = quiet) }
        Column(Modifier.padding(vertical = if (supporting != null) 8.dp else 0.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (on) colors.onSecondaryContainer else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
