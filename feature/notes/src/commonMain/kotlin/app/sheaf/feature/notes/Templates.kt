// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteTemplate
import app.sheaf.core.data.TemplateBlock
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.TemplateWords
import app.sheaf.core.model.BlockKind
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import app.sheaf.core.designsystem.motion.squish

/** The built-in templates, each with the icon it shows in the sheet and the menus. */
enum class NoteTemplateKind(val icon: ImageVector) {
    Checklist(Icons.Outlined.Checklist),
    Meeting(Icons.Outlined.Groups),
    Shopping(Icons.Outlined.ShoppingCart),
    Journal(Icons.Outlined.AutoStories),
    Recipe(Icons.Outlined.Restaurant),
    ;

    /** The template's words in the app's language. */
    fun words(strings: SheafStrings): TemplateWords = when (this) {
        Checklist -> strings.templateChecklist
        Meeting -> strings.templateMeeting
        Shopping -> strings.templateShopping
        Journal -> strings.templateJournal
        Recipe -> strings.templateRecipe
    }
}

/**
 * The note a template starts, in the words of [strings], on the day [day] [month] [year]. Each section is a heading
 * with one line to fill in under it, of the kind that section wants: to-dos for what gets done or bought, bullets
 * for names and decisions, numbers for steps, plain text for prose. A checklist, a meeting and a journal entry carry
 * the day in their title, since there will be many of them.
 */
fun noteTemplate(kind: NoteTemplateKind, strings: SheafStrings, day: Int, month: Int, year: Int): NoteTemplate {
    val words = kind.words(strings)
    val todo = BlockKind.Todo(checked = false)
    val lines: List<BlockKind> = when (kind) {
        // Must do gets room for three; what can wait, one.
        NoteTemplateKind.Checklist -> return NoteTemplate(
            strings.datedTitle(words.title, day, month, year),
            listOf(heading(words.sections[0]), TemplateBlock(todo), TemplateBlock(todo), TemplateBlock(todo), heading(words.sections[1]), TemplateBlock(todo)),
        )
        NoteTemplateKind.Meeting -> listOf(BlockKind.Bullet, BlockKind.Numbered(), BlockKind.Bullet, todo)
        NoteTemplateKind.Shopping -> listOf(todo, todo, todo)
        NoteTemplateKind.Journal -> listOf(BlockKind.Bullet, BlockKind.Paragraph, todo)
        NoteTemplateKind.Recipe -> listOf(todo, BlockKind.Numbered(), BlockKind.Paragraph)
    }
    val dated = kind == NoteTemplateKind.Meeting || kind == NoteTemplateKind.Journal
    val title = if (dated) strings.datedTitle(words.title, day, month, year) else words.title
    return NoteTemplate(title, words.sections.zip(lines).flatMap { (section, line) -> listOf(heading(section), TemplateBlock(line)) })
}

/** [noteTemplate] on the day [now] falls on in [zone]: today on this device, unless told otherwise. */
fun noteTemplate(
    kind: NoteTemplateKind,
    strings: SheafStrings,
    now: Long = Clock.System.now().toEpochMilliseconds(),
    zone: TimeZone = TimeZone.currentSystemDefault(),
): NoteTemplate {
    val date = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
    return noteTemplate(kind, strings, date.day, date.month.number, date.year)
}

private fun heading(text: String) = TemplateBlock(BlockKind.Heading(2), text)

/**
 * A sheet of the built-in templates: each one's icon, name and what it is for. Picking one closes the sheet and
 * hands it to [onPick], which makes the note and opens it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TemplateSheet(onPick: (NoteTemplateKind) -> Unit, onDismiss: () -> Unit) {
    val strings = SheafTheme.strings
    SheafSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = Gutter, end = Gutter, bottom = 24.dp),
        ) {
            Text(
                strings.templatesTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 16.dp).semantics { heading() },
            )
            val kinds = NoteTemplateKind.entries
            kinds.forEachIndexed { index, kind ->
                val words = kind.words(strings)
                SegmentedListItem(
                    onClick = { onPick(kind) },
                    shapes = segmentShapes(index, kinds.size),
                    colors = rowColors(),
                    modifier = Modifier.squish().padding(bottom = if (index < kinds.lastIndex) SegmentGap else 0.dp),
                    leadingContent = { TemplateIcon(kind) },
                    supportingContent = { Text(words.description) },
                ) {
                    Text(words.name, style = rowTitleStyle())
                }
            }
        }
    }
}

/** A template's icon on a small tonal disc. */
@Composable
internal fun TemplateIcon(kind: NoteTemplateKind) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(kind.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
    }
}
