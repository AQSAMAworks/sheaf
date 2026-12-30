// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.heightIn
import kotlin.time.Clock
import app.sheaf.core.designsystem.doneLine
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import app.sheaf.core.designsystem.DateGroup
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.family
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.noteColorOfHue
import app.sheaf.core.designsystem.noteWash
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.GripSide
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.TextSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The sample's height whole and as one line. The same whatever it shows, so changing the look never moves the page. */
internal val SampleHeight = 224.dp
internal val SmallSampleHeight = 60.dp

/** What of the app a page's sample is about: all of it, a note as it reads, a note as it is written, or the list of them. */
internal enum class SamplePart { App, Reading, Writing, List }

/** The part a page shows a sample of; null for the pages whose settings can't be seen on one. */
internal val SettingsPage.sample: SamplePart?
    get() = when (this) {
        SettingsPage.Appearance -> SamplePart.App
        SettingsPage.Text -> SamplePart.Reading
        SettingsPage.Notes -> SamplePart.Writing
        SettingsPage.Lists -> SamplePart.List
        else -> null
    }

/**
 * What the sample shows. With [wallpaper] the colours come from there, whatever accent is set. [touched] is the setting of
 * the page that was changed last, which a small sample says.
 */
internal class SampleLook(val settings: AppSettings, val wallpaper: Boolean, val part: SamplePart = SamplePart.App, val touched: Setting? = null)

/** A sample made small by the scroll and opened over the page again by hand. */
@Stable
internal class OpenedSample(private val scope: CoroutineScope, private val position: ScrollState, private val folded: State<Float>, private val fold: Int, private val wholeAtRest: Boolean) {
    /** How far it is open over the page, 0 to 1. */
    val open = Animatable(0f)

    /** Where the page was when it was opened. */
    var since by mutableIntStateOf(0)
        private set

    /** At the top of the page there is nothing to open it over, so making it small moves the page on instead. */
    fun toggle() {
        scope.launch {
            when {
                open.targetValue > 0f -> open.animateTo(0f, spring(0.9f, 420f))
                wholeAtRest && folded.value < 0.5f -> position.animateScrollTo(fold, spring(1f, 300f))
                else -> {
                    since = position.value
                    open.animateTo(1f, spring(0.86f, 420f))
                }
            }
        }
    }
}

@Composable
internal fun rememberOpenedSample(position: ScrollState, folded: State<Float>, fold: Int, wholeAtRest: Boolean): OpenedSample {
    val scope = rememberCoroutineScope()
    val sample = remember(position, folded, fold, wholeAtRest) { OpenedSample(scope, position, folded, fold, wholeAtRest) }
    val far = with(LocalDensity.current) { CloseAfter.roundToPx() }
    LaunchedEffect(sample) {
        // Going on down the page is done with looking; a little of it is only a setting being brought closer.
        snapshotFlow { sample.open.targetValue > 0f && abs(position.value - sample.since) > far }.collect { if (it) scope.launch { sample.open.animateTo(0f, spring(0.9f, 420f)) } }
    }
    return sample
}

private val CloseAfter = 112.dp

/**
 * The app in small as it is being set, so every setting of the page shows somewhere on it the moment it changes: the list
 * with its cards and bar beside an open note, or the one of them the page is about. [shown] takes it from one line (0),
 * which still has the paper, the fonts and the colours, to all of it (1); it is read only as it is drawn. A tap
 * ([onToggle]) goes between the two; without it the sample is always whole.
 */
@Composable
internal fun LookSample(look: SampleLook, shown: () -> Float = { 1f }, onToggle: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val settings = look.settings
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val small by remember(shown) { derivedStateOf { shown() < 0.5f } }
    val density = LocalDensity.current
    // A picture of the app, not something to read: the system's larger text would leave no room for what it shows.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
        Box(
            modifier
                .fillMaxSize()
                .then(if (onToggle != null) Modifier.squish() else Modifier)
                .clip(shape)
                // What is under it when it is opened over the page never shows through.
                .background(SheafTheme.extras.ground)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), shape)
                .then(if (onToggle != null) Modifier.clickable(role = Role.Button, onClickLabel = if (small) strings.showSample else strings.foldSample, onClick = onToggle) else Modifier)
                .testTag("look-sample")
                .clearAndSetSemantics {
                    contentDescription = strings.samplePage
                    if (onToggle != null) {
                        role = Role.Button
                        stateDescription = if (small) strings.showSample else strings.foldSample
                        onClick(if (small) strings.showSample else strings.foldSample) { onToggle(); true }
                    }
                },
        ) {
            WholeSample(look, Modifier.pinnedHeight(SampleHeight).graphicsLayer { alpha = ((shown() - 0.12f) / 0.2f).coerceIn(0f, 1f) })
            if (onToggle != null) {
                SmallSample(look, Modifier.pinnedHeight(SmallSampleHeight).graphicsLayer { alpha = (1f - shown() * 5f).coerceIn(0f, 1f) })
                val turned by animateFloatAsState(if (small) 0f else 180f, label = "sample arrow")
                // One place for the way in and out: at the end of the line, and in the corner of the whole.
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .graphicsLayer {
                            translationY = 8.dp.toPx() * (1f - shown())
                            rotationZ = turned
                        }
                        .background(colors.surfaceContainerHighest.copy(alpha = 0.8f), CircleShape)
                        .padding(4.dp)
                        .size(20.dp),
                )
            }
        }
    }
}

/** Measured at [height] whatever room there is, from the top: what is outside is cut off, and nothing inside moves. */
private fun Modifier.pinnedHeight(height: Dp): Modifier = layout { measurable, room ->
    val placeable = measurable.measure(Constraints.fixed(room.maxWidth, height.roundToPx()))
    layout(room.maxWidth, room.minHeight.coerceAtLeast(0)) { placeable.place(0, 0) }
}

/** The sample as one line: the paper with both alphabets on it, a title in the note's font, and the choices in words. */
@Composable
private fun SmallSample(look: SampleLook, modifier: Modifier) {
    val settings = look.settings
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(modifier.padding(start = 10.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(40.dp).clip(MaterialTheme.shapes.small).background(SheafTheme.extras.paper).paper(settings.paper, 10.dp).border(1.dp, colors.outlineVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            when (look.part) {
                SamplePart.List -> LayoutPicture(settings.defaultView, tiny = true)
                SamplePart.Writing -> Icon(SettingsPage.Notes.icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
                else -> Text(if (strings.rightToLeft) "أب" else "Aa", style = type.titleMedium.sampled(1f, settings.font), color = colors.primary, maxLines = 1)
            }
        }
        // The setting in hand comes first, the rest of the page is said until there is one.
        val touched = look.touched?.let { setting -> setting.said(settings, strings, systemWeekStart = 1, folderName = { it })?.let { setting.title(strings) to it } }
        // What isn't about how the notes look is said, and nothing else.
        if (look.part == SamplePart.List || look.part == SamplePart.Writing) {
            Column(Modifier.weight(1f)) {
                Text(touched?.first ?: lookInWords(look, strings), style = type.titleSmall, maxLines = if (touched == null) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (touched != null) Text(touched.second, style = type.labelMedium, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            return@Row
        }
        Column(Modifier.weight(1f)) {
            Text(strings.sampleTitle, style = type.titleSmall.sampled(settings.textSize.scale, settings.font), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(touched?.let { (name, now) -> "$name: $now" } ?: lookInWords(look, strings), style = type.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Colours are chosen on the page about all of the app; on this one the words need the room.
        if (look.part == SamplePart.App) Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            listOf(colors.primary, colors.secondaryContainer, colors.tertiary).forEach { Box(Modifier.size(18.dp).background(it, CircleShape).border(2.dp, SheafTheme.extras.ground, CircleShape)) }
        }
    }
}

/** "Dark, Verdigris" or "Large, Lora, Lines": what there is to say in one line of what the page sets. */
internal fun lookInWords(look: SampleLook, s: SheafStrings): String = s.listed(
    when (look.part) {
        SamplePart.App -> listOfNotNull(Setting.Theme.choice(look.settings, s), if (look.wallpaper) s.wallpaperColors else Setting.Accent.choice(look.settings, s))
        SamplePart.Reading -> listOfNotNull(
            // What is as it came needs no saying.
            if (look.settings.textSize != AppSettings().textSize) Setting.TextSize.choice(look.settings, s) else null,
            // The fonts that come with Sheaf are what the default one is written in.
            if (look.settings.font != NoteFont.Default) Setting.Font.choice(look.settings, s) else look.settings.run { if (s.rightToLeft) arabicFont?.title else latinFont?.title } ?: s.systemFont,
            if (look.settings.paper != PaperStyle.Plain) Setting.Paper.choice(look.settings, s) else null,
        )
        // Nothing on this page sums it up, so the line says what a tap on it does.
        SamplePart.Writing -> listOf(s.showSample)
        SamplePart.List -> listInWords(look.settings, s)
    },
)

private fun Setting.choice(settings: AppSettings, s: SheafStrings): String? = value(settings, s, systemWeekStart = 1, folderName = { it })

@Composable
private fun WholeSample(look: SampleLook, modifier: Modifier) {
    val settings = look.settings
    when (look.part) {
        SamplePart.App -> BoxWithConstraints(modifier) {
            // Half of a narrow window shows neither of them well.
            val both = maxWidth >= 300.dp * LocalDensity.current.fontScale
            Row(Modifier.fillMaxSize()) {
                SampleList(settings, Modifier.weight(0.42f).fillMaxHeight())
                if (both) SampleNote(settings, Modifier.weight(0.58f).fillMaxHeight())
            }
        }
        SamplePart.Reading -> SampleNote(settings, modifier.padding(start = 8.dp))
        SamplePart.Writing -> SampleNote(settings, modifier.padding(start = 8.dp), writing = true)
        SamplePart.List -> SampleLibrary(settings, modifier)
    }
}

/** A list of notes as it is shown, ordered and grouped, with what each note says of itself in it. */
@Composable
private fun SampleLibrary(settings: AppSettings, modifier: Modifier) {
    val strings = SheafTheme.strings
    val notes = strings.sampleNotes
    val order = when (settings.sort) {
        NoteSort.Edited -> listOf(0, 1, 2, 3)
        NoteSort.Created -> listOf(2, 0, 3, 1)
        NoteSort.Title -> notes.indices.sortedBy { notes[it].first }
        NoteSort.Manual -> listOf(1, 0, 3, 2)
    }
    val dated = settings.groupByDate && settings.sort != NoteSort.Title && settings.sort != NoteSort.Manual
    WholeLines(modifier.padding(horizontal = 12.dp).padding(top = 4.dp), 4.dp) {
        // In a list there is room for a note of each day; beside each other, for two.
        val today = if (dated && settings.defaultView == LibraryLayout.List) 1 else 2
        listOf(strings.dateGroup(DateGroup.Today) to order.take(today), strings.dateGroup(DateGroup.Yesterday) to order.drop(today).take(2)).forEachIndexed { i, (day, some) ->
            // The first line is as tall as the sample's button beside it, so that lies on no note.
            val name = if (dated) day else strings.railNotes.takeIf { i == 0 }
            if (name != null) {
                Box(Modifier.heightIn(min = if (i == 0) 32.dp else 0.dp), contentAlignment = Alignment.CenterStart) {
                    Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                }
            }
            if (settings.defaultView == LibraryLayout.Gallery) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { some.forEach { SampleRow(it, settings, Modifier.weight(1f).height(if (dated) 60.dp else 72.dp)) } }
            } else {
                some.forEach { SampleRow(it, settings, Modifier) }
            }
        }
    }
}

/** The note of the sample list numbered [index]; the first of them is a checklist, in a colour of its own. */
@Composable
private fun SampleRow(index: Int, settings: AppSettings, modifier: Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val (title, start) = strings.sampleNotes[index]
    SampleCard(if (index == 0) noteWash(SampleColor) else SheafTheme.extras.listContainer, modifier) {
        Text(title, style = type.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // As in the list: a note shows what is left to do instead of how it starts.
        val todo = index == 0 && settings.todosInLists
        if (settings.showPreviews && !todo) Text(start, style = type.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (todo) {
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.CheckBoxOutlineBlank, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
                Text(strings.sampleTodo, style = type.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The list: its name, two notes in their colours, and the bar with the places someone chose for it. */
@Composable
private fun SampleList(settings: AppSettings, modifier: Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Box(modifier) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings.railNotes, style = type.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            SampleCard(noteWash(SampleColor)) {
                Text(strings.sampleTitle, style = type.labelMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (settings.showPreviews) Text(strings.textSample, style = type.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SampleCard(SheafTheme.extras.listContainer) {
                Text(strings.todos, style = type.labelMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 5.dp, bottom = 3.dp).fillMaxWidth().height(4.dp).background(colors.surfaceContainerHighest, CircleShape)) {
                    Box(Modifier.fillMaxWidth(0.5f).height(4.dp).background(colors.primary, CircleShape))
                }
            }
        }
        DockSample(settings.dock, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), small = true)
    }
}

@Composable
private fun SampleCard(color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    WholeLines(modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(color).padding(horizontal = 8.dp, vertical = 5.dp), content = content)

/** Paper with a line every [step], the first of them so far above what is written that [above] is left out. */
private class Ruled(val step: Dp, val above: Dp)

/** How far under the words a rule runs. */
private val RuleGap = 3.dp

/** Lines under each other, and of the last only what is whole: a sample cut through its letters looks broken. */
@Composable
private fun WholeLines(modifier: Modifier, gap: Dp = 0.dp, ruled: Ruled? = null, content: @Composable () -> Unit) = Layout(content, modifier) { lines, room ->
    val between = gap.roundToPx()
    val placed = lines.map { it.measure(room.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)) }
    var next = 0
    val tops = placed.map { line ->
        // On ruled paper words stand on a rule: down to the first one that leaves room for the line.
        val foot = line[FirstBaseline]
        val y = if (ruled == null || foot == AlignmentLine.Unspecified) next.toFloat() else {
            val step = ruled.step.toPx()
            val first = next + foot + RuleGap.toPx() + ruled.above.toPx()
            // The air around a line of large text may lie over the line before.
            next + (ceil(first / step - 0.3f) * step - first)
        }
        y.roundToInt().also { next = it + line.height + between }
    }
    val fitting = placed.indices.takeWhile { !room.hasBoundedHeight || tops[it] + placed[it].height <= room.maxHeight }
    val tall = fitting.lastOrNull()?.let { tops[it] + placed[it].height } ?: 0
    layout(room.constrainWidth(if (room.hasBoundedWidth) room.maxWidth else placed.maxOfOrNull { it.width } ?: 0), room.constrainHeight(tall)) {
        fitting.forEach { placed[it].placeRelative(0, tops[it]) }
    }
}

/**
 * An open note: its fonts, size and paper, what is under the title, and a checklist as the person has theirs. While it is
 * [writing], its first line, a sum and the handle of a line are as they would be too.
 */
@Composable
private fun SampleNote(settings: AppSettings, modifier: Modifier, writing: Boolean = false) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val scale = settings.textSize.scale * 0.88f
    val body = type.bodyLarge.sampled(scale, settings.font)
    val line = with(LocalDensity.current) { body.lineHeight.toDp() }
    val margin = if (writing) 22.dp else 14.dp
    val ruled = settings.paper != PaperStyle.Plain
    val first = when (settings.newNoteStartsWith.takeIf { writing } ?: NewNoteStyle.Title) {
        NewNoteStyle.Title -> type.titleLarge.sampled(scale * 0.88f, settings.font).copy(fontWeight = FontWeight.SemiBold)
        NewNoteStyle.Heading -> type.titleMedium.sampled(scale, settings.font).copy(fontWeight = FontWeight.SemiBold)
        NewNoteStyle.Body -> body
    }
    // On true black the page and the ground are one colour, and an edge tells them apart.
    val edge = if (SheafTheme.extras.paper == SheafTheme.extras.ground) colors.outlineVariant else Color.Transparent
    WholeLines(modifier.padding(top = 8.dp, bottom = 8.dp, end = 8.dp).clip(MaterialTheme.shapes.medium).background(SheafTheme.extras.paper).border(1.dp, edge, MaterialTheme.shapes.medium).paper(settings.paper, line).padding(start = margin, end = margin, top = 10.dp, bottom = 4.dp), ruled = if (settings.paper == PaperStyle.Plain) null else Ruled(line, 10.dp)) {
        Text(strings.sampleTitle, style = first, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 24.dp))
        if (settings.showNoteDate) {
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = colors.primary, modifier = Modifier.size(12.dp))
                Text(strings.sampleFolder, style = type.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                Text("#" + strings.sampleTag, style = type.labelSmall, color = SheafTheme.extras.tagText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
            }
        }
        Text(strings.textSample, style = body, maxLines = if (settings.textSize == TextSize.ExtraLarge || (writing && settings.textSize == TextSize.Large)) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = if (ruled) Modifier else Modifier.padding(top = 6.dp, bottom = if (writing) 0.dp else 4.dp))
        if (writing) {
            val sum = strings.sampleSum
            val worked = sum.lastIndexOf(SUM_WORKED)
            Text(
                buildAnnotatedString {
                    append(sum.take(worked + 1))
                    if (settings.workOutSums) withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)) { append(sum.drop(worked + 1)) }
                },
                style = body,
                maxLines = 1,
                modifier = if (ruled) Modifier else Modifier.padding(bottom = 4.dp),
            )
        }
        val todos = listOf(true to strings.sampleDone, false to strings.sampleTodo)
        (if (settings.checkedToBottom) todos.reversed() else todos).forEach { (done, words) ->
            Row(Modifier.fillMaxWidth().then(if (writing && !done) Modifier.grip(settings.gripSide) else Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(if (done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, contentDescription = null, tint = if (done) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(17.dp))
                Column {
                    Text(words, style = body, color = if (done) SheafTheme.extras.checkedText else colors.onSurface, textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (done && settings.doneDates) Text(strings.doneLine(sampleDoneAt), style = type.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

/** Where the sum of the sample is worked out: after its equals sign. */
private const val SUM_WORKED = "="

/** The handle that moves a line, six dots in the page's margin on the side it is set to. */
@Composable
private fun Modifier.grip(side: GripSide): Modifier {
    val ink = MaterialTheme.colorScheme.primary
    return drawBehind {
        val right = if (side == GripSide.LineEnd) layoutDirection == LayoutDirection.Ltr else side == GripSide.Right
        val dot = 1.4.dp.toPx()
        val step = 4.5.dp.toPx()
        val middle = if (right) size.width + 11.dp.toPx() else -11.dp.toPx()
        for (across in listOf(-0.5f, 0.5f)) for (down in -1..1) drawCircle(ink, dot, Offset(middle + across * step, size.height / 2 + down * step))
    }
}

/** This morning, or a little ago before it. */
private val sampleDoneAt: Long get() = Clock.System.now().toEpochMilliseconds() - 25 * 60 * 1000

@Composable
private fun TextStyle.sampled(scale: Float, font: NoteFont): TextStyle = copy(
    fontSize = if (fontSize.isSpecified) fontSize * scale else fontSize,
    lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight,
    fontFamily = font.family ?: fontFamily,
)


/** The ruled lines or the grid of [style], [step] apart. */
@Composable
internal fun Modifier.paper(style: PaperStyle, step: Dp): Modifier {
    if (style == PaperStyle.Plain) return this
    val ink: Color = SheafTheme.extras.paperLine
    return drawBehind {
        val gap = step.toPx()
        val stroke = 1.dp.toPx()
        var y = gap
        while (y < size.height) {
            drawLine(ink, Offset(0f, y), Offset(size.width, y), stroke)
            y += gap
        }
        if (style == PaperStyle.Grid) {
            var x = gap
            while (x < size.width) {
                drawLine(ink, Offset(x, 0f), Offset(x, size.height), stroke)
                x += gap
            }
        }
    }
}

/** The green one of the sample's notes wears, so a look that colours its cards shows it. */
private val SampleColor = noteColorOfHue(150f)
