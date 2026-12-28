// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.material.icons.rounded.Close
import app.sheaf.core.designsystem.elapsedSince
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.designsystem.step
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteLink
import app.sheaf.core.model.RelatedBy
import app.sheaf.feature.notes.Gutter
import app.sheaf.feature.notes.highlighted
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** How tall the cards are, so that turning from one to the next moves nothing under them. */
@Composable
fun mapCardHeight(): Dp = (if (SheafTheme.strings.rightToLeft) 220.dp else 208.dp) * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/**
 * The chosen note as a card, and behind it one for each note around it, saying why it is there. A swipe goes round them
 * without losing the note in the middle; a tap opens the one in front.
 */
@Composable
internal fun MapCards(
    state: NoteMapState,
    look: MapLook,
    id: NoteId?,
    onOpen: (NoteId) -> Unit,
    actions: MapActions,
    modifier: Modifier = Modifier,
    /** The room at each side the next card shows in; none where the cards lie in a window of their own width. */
    side: Dp = 22.dp,
    onMoveTo: ((NoteId) -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    val centre = state.map.find(id) ?: return
    // Of its own note and not of the chosen one, which is another already while these go.
    val deck by remember(state, id) { derivedStateOf { state.map.find(id)?.let(state::deckOf).orEmpty() } }
    val scope = rememberCoroutineScope()
    key(id) {
        val pages = rememberPagerState(initialPage = if (id == state.chosen) state.card.coerceIn(0, deck.size) else 0) { deck.size + 1 }
        FollowCards(state, pages, id!!)
        HorizontalPager(
            state = pages,
            modifier = modifier.fillMaxWidth().height(mapCardHeight()).testTag("map-cards"),
            contentPadding = PaddingValues(start = Gutter, end = if (deck.isEmpty()) Gutter else Gutter + side),
            pageSpacing = if (side == 0.dp) Gutter * 2 else 8.dp,
            beyondViewportPageCount = 1,
            key = { page -> if (page == 0) id.value else deck.getOrNull(page - 1)?.let { state.map.sheets.getOrNull(it.sheet)?.note?.id?.value } ?: "gone:$page" },
        ) { page ->
            val other = deck.getOrNull(page - 1)
            if (page > 0 && other == null) return@HorizontalPager
            val links = deck.count { it.thread != null }
            val hints = deck.count { it.hint != null }
            // Links and suggestions are counted apart, as they are two different things.
            val its = deck.filter { (it.hint != null) == (other?.hint != null) }
            val said = if (other == null) if (links + hints == 0 && deck.isNotEmpty()) strings.othersNearby else strings.around(links, hints) else strings.neighbourAt(its.indexOf(other) + 1, its.size)
            MapCard(state, look, centre, other, page, deck.size + 1, said, onOpen, actions, onMoveTo, peeks = side > 0.dp) { to -> scope.launch { pages.animateScrollToPage(to) } }
        }
    }
}

/** The suggestions of the whole map, a card for each pair. An answered one makes room for the next by itself; a swipe leaves it for later. */
@Composable
internal fun OfferCards(state: NoteMapState, look: MapLook, onOpen: (NoteId) -> Unit, actions: MapActions, modifier: Modifier = Modifier, side: Dp = 22.dp) {
    val strings = SheafTheme.strings
    // As they were last, while the cards go.
    var round by remember { mutableStateOf(state.round) }
    if (state.round.isNotEmpty()) round = state.round
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pages = rememberPagerState(initialPage = state.turn) { round.size }
    LaunchedEffect(pages) {
        snapshotFlow { pages.currentPage }.drop(1).collect { page ->
            if (state.round.isEmpty() || page == state.turn) return@collect
            haptics.step()
            state.goRound(state.round, page)
            launch { state.forCard()?.let { state.fly(it, 380) } }
        }
    }
    LaunchedEffect(state) {
        var asked = -1
        snapshotFlow { state.round.getOrNull(state.turn)?.let { pair -> state.turn to (state.between(pair)?.second?.hint != null) } }.collectLatest { now ->
            val (at, open) = now ?: return@collectLatest
            if (open) asked = at
            if (open || asked != at) return@collectLatest
            asked = -1
            // Long enough to see the thread they got.
            delay(ANSWERED_MS)
            // On its own, since the card that comes to the front halfway ends what is done here.
            if (at + 1 < pages.pageCount) scope.launch { pages.animateScrollToPage(at + 1) } else state.wanted = state.home.also { state.forget() }
        }
    }
    HorizontalPager(
        state = pages,
        modifier = modifier.fillMaxWidth().height(mapCardHeight()).testTag("map-cards"),
        contentPadding = PaddingValues(start = Gutter, end = if (round.size == 1) Gutter else Gutter + side),
        pageSpacing = if (side == 0.dp) Gutter * 2 else 8.dp,
        beyondViewportPageCount = 1,
    ) { page ->
        val (centre, other) = round.getOrNull(page)?.let(state::between) ?: return@HorizontalPager
        MapCard(state, look, centre, other, page, round.size, strings.neighbourAt(page + 1, round.size), onOpen, actions, null, peeks = side > 0.dp) { to -> scope.launch { pages.animateScrollToPage(to) } }
    }
}

/** Tells the map which card is in front, and turns to the one it asks for. */
@Composable
private fun FollowCards(state: NoteMapState, pages: PagerState, id: NoteId) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(pages, id) {
        // The one it was just linked with comes to the front as soon as it is there.
        snapshotFlow { state.linking?.let { to -> state.near.indexOfFirst { it.thread != null && state.map.sheets[it.sheet].note.id == to } } ?: -1 }.collect { at ->
            if (at < 0 || state.chosen != id) return@collect
            state.linking = null
            pages.animateScrollToPage(at + 1)
        }
    }
    LaunchedEffect(pages, id) {
        snapshotFlow { pages.currentPage }.drop(1).collect { page ->
            if (state.chosen != id || page == state.card) return@collect
            haptics.step()
            state.card = page
            launch { state.forCard()?.let { state.fly(it, 380) } }
        }
    }
}

@Composable
private fun MapCard(
    state: NoteMapState,
    look: MapLook,
    centre: Int,
    other: Neighbour?,
    page: Int,
    pages: Int,
    /** What there is behind the card, or which of them it is. */
    count: String,
    onOpen: (NoteId) -> Unit,
    actions: MapActions,
    onMoveTo: ((NoteId) -> Unit)?,
    /** Whether the next card shows at the edge. Arrows turn them where it doesn't, as in a window with a mouse. */
    peeks: Boolean,
    onTurn: (Int) -> Unit,
) {
    val strings = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val i = other?.sheet ?: centre
    val sheet = state.map.sheets.getOrNull(i) ?: return
    val open by rememberUpdatedState(onOpen)
    val hint = other?.hint
    val named = look.names.getOrElse(centre) { "" }
    val hood = state.map.isNamedHood(sheet.part)
    val place = look.partNames.getOrNull(sheet.part).orEmpty()
    val move = onMoveTo?.let { CustomAccessibilityAction(strings.moveToFolder) { it(sheet.note.id); true } }
    val tied = other?.thread != null || hint != null
    val between = when {
        other == null -> null
        hint != null -> strings.mayBelongWith(named)
        other.thread == null -> null
        other.thread.back != null && other.thread.link != null -> strings.linkedBothWays(named)
        (other.thread.a == centre) == (other.thread.link != null) -> strings.mentionedIn(named)
        else -> strings.mentions(named)
    }
    GlassSurface(shape = RoundedCornerShape(28.dp), solid = SheafTheme.extras.searchBar, elevation = 6.dp, modifier = Modifier.fillMaxSize().squish()) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .clickable(role = Role.Button, onClickLabel = strings.openNote) { if (nowMs() - state.chosenAt > GHOST_TAP_MS) open(sheet.note.id) }
                .semantics { customActions = listOfNotNull(move) }
                .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        ) {
            // What this card is: a note, or one that goes with it, and which of how many.
            Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tied) Icon(if (hint != null) Icons.Rounded.AddLink else Icons.Rounded.Link, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                else IslandDot(state, look, i)
                Text(
                    when {
                        // With one place its name says nothing.
                        other == null -> listOfNotNull(place.takeIf { hood || state.map.islands.size > 1 }, strings.edited(elapsedSince(sheet.note.updatedAt, nowMs()))).joinToString(" · ")
                        hint != null -> strings.suggestedLink
                        other.thread == null -> if (state.round.isNotEmpty()) strings.keptApart else strings.alsoOn(place.takeIf { state.map.parts[sheet.part].kind.let { it != IslandKind.Loose && it != IslandKind.Rest } })
                        else -> strings.linkedNote
                    },
                    style = type.labelLarge,
                    color = if (tied) scheme.primary else scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (other == null && peeks && pages > 1) {
                    // The way to what is behind this card, for whoever doesn't think of a swipe.
                    Row(
                        Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = strings.nextNeighbour) { onTurn(1) }.heightIn(min = 32.dp).padding(start = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(count, style = type.labelLarge, color = scheme.primary, maxLines = 1)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                    }
                } else Text(count, style = type.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1)
                Box(
                    Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = state::forget).semantics { contentDescription = strings.closeCard },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
            }
            if (between != null) {
                Tie(state, look, centre, i, suggested = hint != null, arrow = other?.thread?.let { thread -> if (thread.back != null && thread.link != null) 0 else if ((thread.a == centre) == (thread.link != null)) 1 else -1 } ?: 0, says = between)
            } else {
                Text(
                    look.names.getOrElse(i) { "" },
                    style = type.titleMedium.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, end = 8.dp),
                )
            }
            Text(
                if (other == null || other.thread == null && hint == null) AnnotatedString(look.words.getOrElse(i) { "" }) else reason(state, centre, other, look, scheme.primary),
                style = type.bodyMedium.copy(textDirection = TextDirection.Content),
                color = scheme.onSurfaceVariant,
                maxLines = if (between == null) 3 else if (hint != null) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = (if (hint == null) Modifier.weight(1f) else Modifier).fillMaxWidth().padding(top = 4.dp, end = 8.dp),
            )
            if (hint != null) {
                val into = state.map.find(hint.related.from)?.let(look.names::getOrNull).orEmpty()
                val to = state.map.find(hint.related.to)?.let(look.names::getOrNull).orEmpty()
                Text(strings.linkWill(into, to, atEnd = hint.related.by !is RelatedBy.Named), style = type.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
                Spacer(Modifier.weight(1f))
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            // On a narrow card, or with large letters, the icons have to do.
            val roomy = maxWidth / LocalDensity.current.fontScale > 296.dp
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!peeks && pages > 1) {
                    TurnButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, strings.previousNeighbour, page > 0) { onTurn(page - 1) }
                    TurnButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, strings.nextNeighbour, page < pages - 1) { onTurn(page + 1) }
                }
                Spacer(Modifier.weight(1f))
                if (other == null) {
                    if (onMoveTo != null) CardButton(Icons.AutoMirrored.Outlined.DriveFileMove, strings.moveToFolder, strings.moveNote.takeIf { roomy }) { onMoveTo(sheet.note.id) }
                    if (state.joins(sheet)) CardButton(Icons.Rounded.AddLink, strings.linkTo, strings.linkNote.takeIf { roomy }, Modifier.testTag("map-link")) { state.join(sheet.note.id) }
                } else if (other.thread == null && hint == null && state.round.isEmpty() && state.map.sheets.getOrNull(centre)?.let(state::joins) == true) {
                    val to = state.map.sheets[centre].note.id
                    CardButton(Icons.Rounded.AddLink, strings.linkThem, strings.linkThem.takeIf { roomy }) {
                        state.linking = sheet.note.id
                        actions.link(to, sheet.note.id)
                    }
                }
                if (hint != null) {
                    TextButton(onClick = { actions.keepApart(hint.related) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(strings.notRelated, maxLines = 1) }
                    FilledTonalButton(onClick = { actions.link(hint.related) }, contentPadding = PaddingValues(start = 12.dp, end = 16.dp)) {
                        Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Text(strings.linkThem, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                    }
                } else {
                    FilledTonalButton(onClick = { if (nowMs() - state.chosenAt > GHOST_TAP_MS) open(sheet.note.id) }, contentPadding = PaddingValues(horizontal = 20.dp)) { Text(strings.openNote, maxLines = 1) }
                }
            }
            }
        }
    }
}

/** The colour of the island sheet [i] lies on. */
@Composable
private fun IslandDot(state: NoteMapState, look: MapLook, i: Int, modifier: Modifier = Modifier) {
    val dot = state.map.sheets.getOrNull(i)?.let { look.parts.getOrNull(it.part)?.dot } ?: MaterialTheme.colorScheme.outline
    Box(modifier.size(10.dp).background(dot, CircleShape))
}

/**
 * The chosen note over the one that goes with it, with the line that is between them on the map: whole for a link, with an
 * [arrow] to the one that is spoken of (1 down, -1 up, 0 both ways), in dots for a guess. [says] puts the same in words.
 */
@Composable
private fun Tie(state: NoteMapState, look: MapLook, centre: Int, other: Int, suggested: Boolean, arrow: Int, says: String) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(top = 2.dp, end = 8.dp).clearAndSetSemantics { contentDescription = says + ". " + look.names.getOrElse(other) { "" } }) {
        val from = look.parts.getOrNull(state.map.sheets.getOrNull(centre)?.part ?: -1)?.dot ?: scheme.outline
        val to = look.parts.getOrNull(state.map.sheets.getOrNull(other)?.part ?: -1)?.dot ?: scheme.outline
        Canvas(Modifier.width(18.dp).fillMaxHeight()) {
            val r = 5.dp.toPx()
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - r else r
            val a = size.height * 0.24f
            val b = size.height * 0.74f
            val gap = r + 2.dp.toPx()
            drawLine(scheme.primary, Offset(x, a + gap), Offset(x, b - gap), 2.dp.toPx(), StrokeCap.Round, if (suggested) PathEffect.dashPathEffect(floatArrayOf(0.1f, 4.5.dp.toPx())) else null)
            if (!suggested) {
                val wing = 3.dp.toPx()
                fun head(at: Float, way: Float) {
                    drawLine(scheme.primary, Offset(x, at), Offset(x - wing, at - wing * way), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(scheme.primary, Offset(x, at), Offset(x + wing, at - wing * way), 2.dp.toPx(), StrokeCap.Round)
                }
                if (arrow >= 0) head(b - gap, 1f)
                if (arrow <= 0) head(a + gap, -1f)
            }
            drawCircle(from, r, Offset(x, a))
            drawCircle(to, r, Offset(x, b))
        }
        Column(Modifier.weight(1f)) {
            Text(look.names.getOrElse(centre) { "" }, style = type.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(look.names.getOrElse(other) { "" }, style = type.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** What else can be done with the note of a card, beside opening it. */
@Composable
private fun CardButton(icon: ImageVector, label: String, word: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (word == null) return IconButton(onClick = onClick, modifier = modifier.size(44.dp)) { Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    TextButton(onClick = onClick, contentPadding = PaddingValues(start = 8.dp, end = 10.dp), modifier = modifier) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(ButtonDefaults.IconSize))
        Text(word, maxLines = 1, modifier = Modifier.padding(start = 6.dp).clearAndSetSemantics { })
    }
}

@Composable
private fun TurnButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) { Icon(icon, contentDescription = label) }
}

/** Why a neighbour is one: the sentence its link stands in, or what the two have in common. */
@Composable
private fun reason(state: NoteMapState, centre: Int, other: Neighbour, look: MapLook, ink: Color): AnnotatedString {
    val strings = SheafTheme.strings
    fun locked(sheet: Int) = state.map.sheets.getOrNull(sheet)?.note?.details?.locked != false
    val from: NoteLink? = other.thread?.link ?: other.thread?.back

    /** Someone's own sentence, marked as one. */
    fun said(words: AnnotatedString) = buildAnnotatedString {
        append(strings.quoted(from = true))
        append(words)
        append(strings.quoted(from = false))
    }
    return when {
        // A sentence out of a locked note is as locked as the note.
        locked(centre) || locked(other.sheet) -> AnnotatedString(look.words.getOrElse(other.sheet) { "" })
        from != null -> said(naming(from.snippet, from.link, ink))
        else -> when (val by = other.hint!!.related.by) {
            is RelatedBy.Named -> said(naming(by.snippet, by.at, ink))
            is RelatedBy.Shared -> AnnotatedString(strings.relatedBecause(by))
        }
    }
}

/** [sentence] with the words [at] lit, begun late enough for those to be on the card's two lines. */
@Composable
private fun naming(sentence: String, at: IntRange, ink: Color): AnnotatedString {
    val over = at.last - (SENTENCE_BEFORE / LocalDensity.current.fontScale).toInt()
    val from = if (over <= 0) 0 else sentence.indexOf(' ', over).let { if (it in 0 until at.first) it + 1 else at.first }
    if (from == 0) return highlighted(sentence, listOf(at), Color.Transparent, ink)
    return highlighted("… " + sentence.substring(from), listOf(at.first - from + 2..at.last - from + 2), Color.Transparent, ink)
}

/** So much of a sentence is on a card's two lines on the narrowest phone. */
private const val SENTENCE_BEFORE = 56

/** The card comes up under the finger that chose the note; a tap this soon after isn't one on the card. */
private const val GHOST_TAP_MS = 400L

/** How long an answered suggestion stays, with the thread it got, before the next one comes. */
private const val ANSWERED_MS = 700L
