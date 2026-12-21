// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.BlockKind

/**
 * What the "/" menu offers, each with the words it answers to besides its name in the app's language, so "/h2",
 * "/todo" or "/sketch" find their block in English and Arabic alike.
 */
internal enum class SlashChoice(val icon: ImageVector, val kind: BlockKind?, val words: List<String>) {
    Text(Icons.AutoMirrored.Rounded.Notes, BlockKind.Paragraph, listOf("text", "body", "paragraph", "plain")),
    Title(Icons.Rounded.Title, BlockKind.Heading(1), listOf("title", "h1", "heading 1")),
    Heading(Icons.Rounded.TextFields, BlockKind.Heading(2), listOf("heading", "h2")),
    Subheading(Icons.Rounded.ShortText, BlockKind.Heading(3), listOf("subheading", "h3")),
    Checklist(Icons.Rounded.Checklist, BlockKind.Todo(false), listOf("checklist", "todo", "task", "checkbox", "[]")),
    Bullet(Icons.AutoMirrored.Rounded.FormatListBulleted, BlockKind.Bullet, listOf("bullet", "list", "ul", "-")),
    Numbered(Icons.Rounded.FormatListNumbered, BlockKind.Numbered, listOf("numbered", "ol", "1.")),
    Quote(Icons.Rounded.FormatQuote, BlockKind.Quote, listOf("quote", "blockquote", ">")),
    Code(Icons.Rounded.Code, BlockKind.Code(), listOf("code", "monospace", "```")),
    Callout(Icons.Rounded.Lightbulb, BlockKind.Callout, listOf("callout", "note", "info", "tip")),
    Toggle(Icons.Rounded.UnfoldMore, BlockKind.Toggle, listOf("toggle", "collapse", "details", "fold")),
    Divider(Icons.Rounded.HorizontalRule, BlockKind.Divider, listOf("divider", "line", "rule", "hr", "---")),
    Table(Icons.Rounded.TableChart, BlockKind.Table(), listOf("table", "grid", "columns", "rows")),
    Picture(Icons.Rounded.AddPhotoAlternate, null, listOf("picture", "image", "photo", "img")),
    Drawing(Icons.Rounded.Draw, BlockKind.Drawing(), listOf("drawing", "draw", "sketch", "pen")),
    ;

    /** It adds something new (a rule, a table, a picture, a drawing) rather than turning the line into another kind. */
    val inserts: Boolean get() = this == Divider || this == Table || this == Picture || this == Drawing

    fun label(strings: SheafStrings): String = when (this) {
        Text -> strings.styleBody
        Title -> strings.styleTitle
        Heading -> strings.styleHeading
        Subheading -> strings.styleSubheading
        Checklist -> strings.checklist
        Bullet -> strings.bulletedList
        Numbered -> strings.numberedList
        Quote -> strings.quote
        Code -> strings.styleMonospaced
        Callout -> strings.callout
        Toggle -> strings.toggleList
        Divider -> strings.divider
        Table -> strings.table
        Picture -> strings.picture
        Drawing -> strings.drawing
    }
}

/**
 * The choices matching [query], best first: a name in the app's language or a word it answers to that starts with
 * it, then a later word of the name or a longer phrase, then names or words that contain it. So "/he"
 * puts Heading before Title, which answers to "heading 1" too. The kinds a line can turn into and what can be
 * inserted stay in two runs, the run with the best match first, so the menu's "Insert" heading is shown once.
 * Picture is offered only when the screen can pick one ([pictures]).
 */
internal fun slashChoices(query: String, strings: SheafStrings, pictures: Boolean): List<SlashChoice> {
    val q = query.trim().lowercase()
    val offered = SlashChoice.entries.filter { pictures || it != SlashChoice.Picture }
    if (q.isEmpty()) return offered
    fun rank(choice: SlashChoice): Int? {
        val label = choice.label(strings).lowercase()
        return when {
            label.startsWith(q) || choice.words.any { it.startsWith(q) && (' ' !in it || ' ' in q) } -> 0
            label.split(' ').any { it.startsWith(q) } || choice.words.any { it.startsWith(q) } -> 1
            label.contains(q) || choice.words.any { it.contains(q) } -> 2
            else -> null
        }
    }
    val ranked = offered.mapNotNull { choice -> rank(choice)?.let { choice to it } }.sortedBy { it.second }
    val (inserts, kinds) = ranked.partition { it.first.inserts }
    val insertsFirst = inserts.isNotEmpty() && (kinds.isEmpty() || inserts.first().second < kinds.first().second)
    return (if (insertsFirst) inserts + kinds else kinds + inserts).map { it.first }
}

/** The menu's list: an icon and a name for each choice, [highlighted] one tinted; a quiet line when none match. */
@Composable
internal fun SlashMenu(
    choices: List<SlashChoice>,
    highlighted: Int,
    strings: SheafStrings,
    onChoose: (SlashChoice) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    LaunchedEffect(highlighted) { if (highlighted in choices.indices) list.animateScrollToItem(highlighted.coerceAtLeast(0)) }
    Surface(
        color = colors.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        shadowElevation = 6.dp,
        tonalElevation = 2.dp,
        modifier = Modifier.width(248.dp),
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                if (choices.firstOrNull()?.inserts == true) strings.insertBlocks else strings.blockMenu,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            if (choices.isEmpty()) {
                Text(
                    strings.noBlocksMatch,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            } else {
                // The kinds the line can turn into and what it can add come in two runs, each under its own heading.
                LazyColumn(state = list, modifier = Modifier.heightIn(max = 288.dp)) {
                    itemsIndexed(choices, key = { _, c -> c.name }) { i, choice ->
                        val on = i == highlighted
                        Column {
                            if (i > 0 && choice.inserts != choices[i - 1].inserts) {
                                Text(
                                    if (choice.inserts) strings.insertBlocks else strings.blockMenu,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
                                )
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 8.dp)
                                    .background(if (on) colors.secondaryContainer else colors.surfaceContainer, MaterialTheme.shapes.medium)
                                    .clickable(role = Role.Button) { onChoose(choice) }
                                    .semantics { selected = on }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                    Icon(choice.icon, contentDescription = null, tint = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant)
                                }
                                Text(
                                    choice.label(strings),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (on) colors.onSecondaryContainer else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
