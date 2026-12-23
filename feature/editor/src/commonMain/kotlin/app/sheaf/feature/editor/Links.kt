// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Span
import kotlinx.coroutines.delay
import app.sheaf.core.model.TextStyle as InlineStyle

/** A link in a block's text, from [start] to [end], opening [target]. */
internal data class FoundLink(val start: Int, val end: Int, val target: String) {
    /** Whether the app hands [target] to the platform to open; any other link can only be copied. */
    val opens: Boolean get() = canOpenLink(target)
}

/** The kinds of link the app opens: web pages, email and phone numbers. */
private val OpenableSchemes = setOf("http", "https", "mailto", "tel")

/**
 * Whether [target] is a link the app opens: one starting with `http:`, `https:`, `mailto:` or `tel:` (in any case).
 * Others, such as `javascript:`, `file:`, `intent:` or an app's own scheme, which an imported note can carry, are only
 * shown and copied, never opened.
 */
internal fun canOpenLink(target: String): Boolean {
    val colon = target.indexOf(':')
    if (colon <= 0) return false
    val scheme = target.substring(0, colon)
    if (!scheme.first().isLetter() || !scheme.all { it.isLetterOrDigit() || it in "+-." }) return false
    return scheme.lowercase() in OpenableSchemes && target.length > colon + 1
}

private val LinkPattern = Regex(
    """(?i)(?<![\w@./])((?:https?://|www\.)[^\s<>"']+|[a-z0-9._%+-]+@[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,})""",
)

/**
 * The links in [text]: web addresses and email addresses written in it, found as it is shown (the note itself is not
 * changed), and spans already styled as links. Trailing punctuation ends a link, and a closing bracket only when it
 * has no opening one inside the link.
 */
internal fun findLinks(text: String, spans: List<Span> = emptyList()): List<FoundLink> {
    val found = ArrayList<FoundLink>()
    var at = 0
    for (span in spans) {
        val link = span.styles.firstNotNullOfOrNull { it as? InlineStyle.Link }
        if (link != null && span.text.isNotEmpty()) found += FoundLink(at, at + span.text.length, link.url)
        at += span.text.length
    }
    for (match in LinkPattern.findAll(text)) {
        var value = match.value
        while (value.isNotEmpty()) {
            val last = value.last()
            val unbalanced = (last == ')' && value.count { it == '(' } < value.count { it == ')' }) ||
                (last == ']' && value.count { it == '[' } < value.count { it == ']' })
            if (last in ".,;:!?'\"" || unbalanced) value = value.dropLast(1) else break
        }
        if (value.isEmpty() || value.equals("www.", ignoreCase = true)) continue
        val start = match.range.first
        val end = start + value.length
        if (found.any { start < it.end && end > it.start }) continue
        val target = when {
            '@' in value && !value.contains("://") -> "mailto:$value"
            value.startsWith("www.", ignoreCase = true) -> "https://$value"
            else -> value
        }
        found += FoundLink(start, end, target)
    }
    return found.sortedBy { it.start }
}

/** [text] with its [links] shown as links: [color] and underlined. */
internal fun AnnotatedString.withLinks(links: List<FoundLink>, color: androidx.compose.ui.graphics.Color): AnnotatedString {
    if (links.isEmpty()) return this
    val builder = AnnotatedString.Builder(this)
    for (link in links) {
        if (link.end <= length) builder.addStyle(SpanStyle(color = color, textDecoration = TextDecoration.Underline), link.start, link.end)
    }
    return builder.toAnnotatedString()
}

/**
 * A small bar by a link the caret is in: open it with the platform (browser, mail app) or copy it. The caret still
 * goes wherever it was put in the link's text; the bar only offers the link. A link the app doesn't open
 * ([FoundLink.opens]) is shown and can be copied, nothing more. The address always reads left to right, so in Arabic
 * too it is cut short at its end.
 */
@Composable
internal fun LinkBar(link: FoundLink) {
    val note = linkedNote(link.target)
    val notes = LocalNoteLinks.current
    if (note != null && notes != null) return NoteLinkBar(note, notes)
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember(link) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    GlassSurface(MaterialTheme.shapes.extraLarge, colors.inverseSurface, elevation = 4.dp, ink = colors.inverseOnSurface) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val label: @Composable () -> Unit = {
                Row(Modifier.padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (link.opens) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    val style = MaterialTheme.typography.labelLarge
                    Text(
                        if (copied) strings.linkCopied else link.target.removePrefix("mailto:"),
                        style = if (copied) style else style.copy(textDirection = TextDirection.Ltr),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp).widthIn(max = 220.dp),
                    )
                }
            }
            if (link.opens) {
                Surface(
                    onClick = { runCatching { uri.openUri(link.target) } },
                    color = Color.Transparent,
                    contentColor = colors.inverseOnSurface,
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.heightIn(min = 48.dp),
                    content = label,
                )
            } else {
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) { label() }
            }
            IconButton(onClick = {
                @Suppress("DEPRECATION")
                clipboard.setText(AnnotatedString(link.target.removePrefix("mailto:")))
                copied = true
            }) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyLink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Places a popup at [anchor] (in the field's own coordinates, its top and bottom a line's) below that line, or above
 * it when there is no room below, kept inside the window and clear of its sides. With [preferAbove] it tries above
 * first, so a bar about the line being typed covers what was written before it, not the line that comes next. It stays
 * above [floor], where the page ends in the window: the toolbar and the keyboard below it are never covered.
 */
internal class BelowLine(
    private val anchor: IntRect,
    private val gap: Int,
    private val preferAbove: Boolean = false,
    private val floor: Int = Int.MAX_VALUE,
) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val left = anchorBounds.left + anchor.left
        val room = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val margin = minOf(gap, room / 2)
        val x = (if (layoutDirection == LayoutDirection.Rtl) left - popupContentSize.width else left).coerceIn(margin, room - margin)
        val below = anchorBounds.top + anchor.bottom + gap
        val above = anchorBounds.top + anchor.top - gap - popupContentSize.height
        val fitsBelow = below + popupContentSize.height <= minOf(windowSize.height, floor)
        val y = when {
            preferAbove && above >= 0 -> above
            fitsBelow -> below
            else -> above.coerceAtLeast(0)
        }
        return IntOffset(x, y)
    }
}
