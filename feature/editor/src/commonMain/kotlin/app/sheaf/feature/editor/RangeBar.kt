// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafTheme

/** Something another app does with text, such as translating it. */
internal class TextAction(val label: String, val run: (String) -> Unit)

/** What other apps on this device offer to do with selected text. */
@Composable
internal expect fun rememberTextActions(): List<TextAction>

/** Hands text to another app, when the app can share. */
internal val LocalShareText = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** The clipboard, as text. */
internal class TextClipboard(val has: () -> Boolean, val get: () -> String?, val set: (String) -> Unit) {
    /** Copies what [range] has selected. False when it is nothing. */
    fun copy(range: RangeController): Boolean {
        set((range.copy() ?: return false).text)
        return true
    }
}

@Composable
internal fun rememberTextClipboard(): TextClipboard {
    @Suppress("DEPRECATION")
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    return remember(clipboard) {
        TextClipboard(
            has = { clipboard.hasText() },
            get = { clipboard.getText()?.text },
            set = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(it)) },
        )
    }
}

/** What can be done with a selection that is the note's own, beside it: what the platform's bar offers for one line's. */
@Composable
internal fun RangeBar(controller: EditorController, touch: RangeTouch, list: LazyListState, readOnly: Boolean) {
    val range = controller.range
    if (range.range.collectAsState().value == null || touch.dragging || touch.input == RangeInput.Keys) {
        touch.bar = Rect.Zero
        return
    }
    val strings = SheafTheme.strings
    val clipboard = rememberTextClipboard()
    val share = LocalShareText.current
    val others = rememberTextActions()
    var more by remember { mutableStateOf(false) }
    EditorBackHandler(enabled = more) { more = false }
    Box(
        Modifier.layout { measurable, constraints ->
            val gap = 8.dp.roundToPx()
            val bar = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = (constraints.maxWidth - 2 * gap).coerceAtLeast(0)))
            layout(constraints.maxWidth, constraints.maxHeight) {
                // Read here, so the bar goes with the text as the note scrolls.
                list.layoutInfo
                val at = touch.barAt(IntSize(bar.width, bar.height), IntSize(constraints.maxWidth, constraints.maxHeight), gap, 2 * HandleRadius.roundToPx())
                if (at != null) bar.place(at) else touch.bar = Rect.Zero
            }
        },
    ) {
        GlassSurface(
            MaterialTheme.shapes.extraLarge,
            SheafTheme.extras.paperFloat,
            elevation = 4.dp,
            modifier = Modifier.keepsTextFocus().testTag("range:bar").onGloballyPositioned { touch.bar = it.parentLayoutCoordinates?.boundsInParent() ?: Rect.Zero },
        ) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val item = @Composable { label: String, run: () -> Unit ->
                    TextButton(
                        onClick = run,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                    ) { Text(label, maxLines = 1) }
                }
                if (!readOnly) item(strings.cut) { if (clipboard.copy(range)) range.delete() }
                item(strings.copy) { if (clipboard.copy(range)) range.collapse(toEnd = true) }
                if (!readOnly && remember { clipboard.has() }) item(strings.paste) { clipboard.get()?.let(range::paste) }
                if (!range.isAll()) item(strings.selectAll) { touch.selectAll(touch.input) }
                if (!readOnly || share != null || others.isNotEmpty()) {
                    MenuBox({ more = it }) {
                        IconButton(onClick = { more = !more }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreActions, modifier = Modifier.size(20.dp))
                        }
                        SheafMenu(expanded = more, onDismissRequest = { more = false }, properties = PopupProperties(focusable = false)) {
                            val text = { range.lines()?.clip()?.text }
                            if (share != null) {
                                SheafMenuItem(
                                    text = { Text(strings.share) },
                                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                    onClick = {
                                        more = false
                                        text()?.let(share)
                                    },
                                )
                            }
                            if (!readOnly) {
                                for (up in listOf(true, false)) {
                                    SheafMenuItem(
                                        text = { Text(if (up) strings.moveUp else strings.moveDown) },
                                        leadingIcon = { Icon(if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward, contentDescription = null) },
                                        onClick = { controller.moveChosen(up) },
                                    )
                                }
                                SheafMenuItem(
                                    text = { Text(strings.delete) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                    onClick = {
                                        more = false
                                        range.delete()
                                    },
                                )
                            }
                            if (others.isNotEmpty() && (share != null || !readOnly)) HorizontalDivider()
                            for (other in others) {
                                SheafMenuItem(text = { Text(other.label) }, onClick = {
                                    more = false
                                    text()?.let(other.run)
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * On a line's text field: the platform's own bar offers to select the whole note rather than only this line
 * ([onSelectAll]), and stays away while it is to be [quiet], which has to be snapshot state.
 */
@Composable
internal expect fun Modifier.selectsWholeNote(label: String, quiet: () -> Boolean, onSelectAll: () -> Unit): Modifier
