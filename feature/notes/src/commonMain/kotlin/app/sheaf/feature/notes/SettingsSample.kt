// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import kotlin.time.Clock
import app.sheaf.core.designsystem.doneLine
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.family
import app.sheaf.core.designsystem.motion.animateFloatAsState
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.noteColorOfHue
import app.sheaf.core.designsystem.noteWash
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.PaperStyle
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The sample's height whole and as one line. The same whatever it shows, so changing the look never moves the page. */
internal val SampleHeight = 224.dp
internal val SmallSampleHeight = 60.dp

/** What the sample shows. With [wallpaper] the colours come from there, whatever accent is set. */
internal class SampleLook(val settings: AppSettings, val wallpaper: Boolean)

/** A sample made small by the scroll and opened over the page again by hand. */
@Stable
internal class OpenedSample(private val scope: CoroutineScope, private val position: ScrollState, private val folded: State<Float>, private val fold: Int) {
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
                folded.value < 0.5f -> position.animateScrollTo(fold, spring(1f, 300f))
                else -> {
                    since = position.value
                    open.animateTo(1f, spring(0.86f, 420f))
                }
            }
        }
    }
}

@Composable
internal fun rememberOpenedSample(position: ScrollState, folded: State<Float>, fold: Int): OpenedSample {
    val scope = rememberCoroutineScope()
    val sample = remember(position, folded, fold) { OpenedSample(scope, position, folded, fold) }
    val far = with(LocalDensity.current) { CloseAfter.roundToPx() }
    LaunchedEffect(sample) {
        // Going on down the page is done with looking; a little of it is only a setting being brought closer.
        snapshotFlow { sample.open.targetValue > 0f && abs(position.value - sample.since) > far }.collect { if (it) scope.launch { sample.open.animateTo(0f, spring(0.9f, 420f)) } }
    }
    return sample
}

private val CloseAfter = 112.dp

/**
 * The app in small, in the look being chosen: the list with its cards and bar on one side and an open note on the
 * other, so every setting of the page shows somewhere on it the moment it changes. [shown] takes it from one line (0),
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
            WholeSample(settings, Modifier.pinnedHeight(SampleHeight).graphicsLayer { alpha = ((shown() - 0.25f) / 0.55f).coerceIn(0f, 1f) })
            if (onToggle != null) {
                SmallSample(look, Modifier.pinnedHeight(SmallSampleHeight).graphicsLayer { alpha = (1f - shown() * 3f).coerceIn(0f, 1f) })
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
            Text(if (strings.rightToLeft) "أب" else "Aa", style = type.titleMedium.sampled(1f, settings.font), color = colors.primary, maxLines = 1)
        }
        Column(Modifier.weight(1f)) {
            Text(strings.sampleTitle, style = type.titleSmall.sampled(settings.textSize.scale.coerceIn(0.9f, 1.2f), settings.font), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(lookInWords(look, strings), style = type.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            listOf(colors.primary, colors.secondaryContainer, colors.tertiary).forEach { Box(Modifier.size(18.dp).background(it, CircleShape).border(2.dp, SheafTheme.extras.ground, CircleShape)) }
        }
    }
}

/** "Dark, Verdigris, Lora, Lines": what there is to say of a look in one line. */
internal fun lookInWords(look: SampleLook, s: SheafStrings): String = s.listed(
    listOfNotNull(
        Setting.Theme.choice(look.settings, s),
        if (look.wallpaper) s.wallpaperColors else Setting.Accent.choice(look.settings, s),
        // The fonts that come with Sheaf are what the default one is written in.
        if (look.settings.font != NoteFont.Default) Setting.Font.choice(look.settings, s) else look.settings.run { if (s.rightToLeft) arabicFont?.title else latinFont?.title },
        Setting.Paper.choice(look.settings, s),
        // "Default" beside the rest would say nothing.
        Setting.TextSize.choice(look.settings, s).takeIf { look.settings.textSize != AppSettings().textSize },
    ),
)

private fun Setting.choice(settings: AppSettings, s: SheafStrings): String? = value(settings, s, systemWeekStart = 1, folderName = { it })

@Composable
private fun WholeSample(settings: AppSettings, modifier: Modifier) {
    Row(modifier) {
        SampleList(settings, Modifier.weight(0.42f).fillMaxHeight())
        SampleNote(settings, Modifier.weight(0.58f).fillMaxHeight())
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
private fun SampleCard(color: Color, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(color).padding(horizontal = 8.dp, vertical = 6.dp), content = content)

/** An open note: its fonts, size and paper, what is under the title, and a checklist as the person has theirs. */
@Composable
private fun SampleNote(settings: AppSettings, modifier: Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val scale = settings.textSize.scale * 0.88f
    val body = type.bodyLarge.sampled(scale, settings.font)
    val line = with(LocalDensity.current) { body.lineHeight.toDp() }
    // On true black the page and the ground are one colour, and an edge tells them apart.
    val edge = if (SheafTheme.extras.paper == SheafTheme.extras.ground) colors.outlineVariant else Color.Transparent
    Column(modifier.padding(top = 8.dp, bottom = 8.dp, end = 8.dp).clip(MaterialTheme.shapes.medium).background(SheafTheme.extras.paper).border(1.dp, edge, MaterialTheme.shapes.medium).paper(settings.paper, line).padding(start = 14.dp, end = 14.dp, top = 12.dp)) {
        Text(strings.sampleTitle, style = type.titleLarge.sampled(scale * 0.88f, settings.font).copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 24.dp))
        if (settings.showNoteDate) {
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = colors.primary, modifier = Modifier.size(12.dp))
                Text(strings.sampleFolder, style = type.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                Text("#" + strings.sampleTag, style = type.labelSmall, color = SheafTheme.extras.tagText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
            }
        }
        Text(strings.textSample, style = body, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
        val todos = listOf(true to strings.sampleDone, false to strings.sampleTodo)
        (if (settings.checkedToBottom) todos.reversed() else todos).forEach { (done, words) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(if (done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, contentDescription = null, tint = if (done) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(17.dp))
                Column {
                    Text(words, style = body, color = if (done) SheafTheme.extras.checkedText else colors.onSurface, textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (done && settings.doneDates) Text(strings.doneLine(sampleDoneAt), style = type.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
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
