// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Span
import kotlinx.coroutines.delay
import app.sheaf.core.model.TextStyle as InlineStyle

/** A link in a block's text, from [start] to [end], opening [target]. */
internal data class FoundLink(val start: Int, val end: Int, val target: String)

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
 * A small bar under a link the caret is in: open it with the platform (browser, mail app) or copy it. The caret
 * still goes wherever it was put in the link's text; the bar only offers the link.
 */
@Composable
internal fun LinkBar(link: FoundLink) {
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
    Surface(
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 4.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(
                onClick = { runCatching { uri.openUri(link.target) } },
                color = colors.inverseSurface,
                contentColor = colors.inverseOnSurface,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        if (copied) strings.linkCopied else link.target.removePrefix("mailto:"),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp).widthIn(max = 220.dp),
                    )
                }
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
 * it when there is no room below, kept inside the window. With [preferAbove] it tries above first, so a bar about
 * the line being typed covers what was written before it, not the line that comes next.
 */
internal class BelowLine(private val anchor: IntRect, private val gap: Int, private val preferAbove: Boolean = false) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val left = anchorBounds.left + anchor.left
        val x = (if (layoutDirection == LayoutDirection.Rtl) left - popupContentSize.width else left)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val below = anchorBounds.top + anchor.bottom + gap
        val above = anchorBounds.top + anchor.top - gap - popupContentSize.height
        val fitsBelow = below + popupContentSize.height <= windowSize.height
        val y = when {
            preferAbove && above >= 0 -> above
            fitsBelow -> below
            else -> above.coerceAtLeast(0)
        }
        return IntOffset(x, y)
    }
}
