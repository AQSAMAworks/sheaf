// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** How tall the cards are, so that turning from one to the next moves nothing under them. */
@Composable
internal fun mapCardHeight(): Dp = 166.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/**
 * The chosen note as a card, and behind it one for each note around it, saying why it is there. A swipe goes round the
 * neighbours without losing the note in the middle; a tap opens the one in front.
 */
@Composable
internal fun MapCards(
    state: NoteMapState,
    look: MapLook,
    id: NoteId?,
    onOpen: (sheet: Int) -> Unit,
    onLink: (Neighbour) -> Unit,
    modifier: Modifier = Modifier,
    /** The room at each side the next card shows in; none where the cards lie in a window of their own width. */
    side: Dp = 22.dp,
) {
    val centre = state.map.find(id) ?: return
    // Of its own note and not of the chosen one, which is another already while these go.
    val near by remember(state, centre) { derivedStateOf { state.around(centre) } }
    val scope = rememberCoroutineScope()
    key(id) {
        val pages = rememberPagerState(initialPage = if (id == state.chosen) state.card.coerceIn(0, near.size) else 0) { near.size + 1 }
        FollowCards(state, pages, id!!)
        HorizontalPager(
            state = pages,
            modifier = modifier.fillMaxWidth().height(mapCardHeight()).testTag("map-cards"),
            contentPadding = PaddingValues(start = Gutter, end = if (near.isEmpty()) Gutter else Gutter + side),
            pageSpacing = if (side == 0.dp) Gutter * 2 else 8.dp,
            beyondViewportPageCount = 1,
            key = { page -> if (page == 0) id.value else near.getOrNull(page - 1)?.let { state.map.sheets.getOrNull(it.sheet)?.note?.id?.value } ?: "gone:$page" },
        ) { page ->
            val other = near.getOrNull(page - 1)
            if (page == 0 || other != null) MapCard(state, look, centre, other, page, near, onOpen, onLink, bothWays = side == 0.dp) { to -> scope.launch { pages.animateScrollToPage(to) } }
        }
    }
}

/** Tells the map which card is in front, and turns to the one it asks for. */
@Composable
private fun FollowCards(state: NoteMapState, pages: PagerState, id: NoteId) {
    val haptics = LocalHapticFeedback.current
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
private fun MapCard(state: NoteMapState, look: MapLook, centre: Int, other: Neighbour?, page: Int, near: List<Neighbour>, onOpen: (Int) -> Unit, onLink: (Neighbour) -> Unit, bothWays: Boolean, onTurn: (Int) -> Unit) {
    val strings = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val i = other?.sheet ?: centre
    val sheet = state.map.sheets.getOrNull(i) ?: return
    val open by rememberUpdatedState(onOpen)
    val hint = other?.hint
    val link = { if (other != null) onLink(other) }
    GlassSurface(
        shape = RoundedCornerShape(28.dp),
        solid = SheafTheme.extras.searchBar,
        elevation = 6.dp,
        modifier = Modifier.fillMaxSize().squish().semantics {
            if (hint != null) customActions = listOf(CustomAccessibilityAction(strings.linkThem) { link(); true })
        },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .clickable(role = Role.Button, onClickLabel = strings.openNote) { if (nowMs() - state.chosenAt > GHOST_TAP_MS) open(i) }
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).background(look.islands.getOrNull(sheet.island)?.dot ?: scheme.outline, CircleShape))
                Text(
                    when {
                        other == null -> look.islandNames.getOrNull(sheet.island).orEmpty()
                        hint != null -> strings.maybeRelated
                        other.thread!!.back != null && other.thread.link != null -> strings.linkedBothWays
                        (other.thread.a == centre) == (other.thread.link != null) -> strings.linksToIt
                        else -> strings.linkedFromIt
                    },
                    style = type.labelLarge,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Where no next card shows at the edge, as in a window with a mouse, two arrows turn them.
                if (bothWays && page > 0) TurnButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, strings.previousNeighbour) { onTurn(page - 1) }
                val more = page < near.size && (other == null || bothWays)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (other == null && more) Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = strings.nextNeighbour) { onTurn(1) }.padding(start = 8.dp) else Modifier,
                ) {
                    Text(if (other == null) strings.neighbours(near.size) else strings.neighbourAt(page, near.size), style = type.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1)
                    if (other == null && more) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                if (other != null && more) TurnButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, strings.nextNeighbour) { onTurn(page + 1) }
            }
            Text(
                look.names.getOrElse(i) { "" },
                style = type.titleMedium.copy(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Text(
                if (other == null) AnnotatedString(look.words.getOrElse(i) { "" }) else reason(state, centre, other, look, scheme.primary),
                style = type.bodyMedium.copy(textDirection = TextDirection.Content),
                color = scheme.onSurfaceVariant,
                maxLines = if (other == null || hint != null) 2 else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp),
            )
            if (hint != null) {
                FilledTonalButton(onClick = link, contentPadding = PaddingValues(start = 14.dp, end = 18.dp), modifier = Modifier.align(Alignment.End).heightIn(min = 36.dp)) {
                    Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Text(strings.linkThem, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (other == null) {
                Text(if (near.isEmpty()) strings.tapToOpen else strings.tapOrSwipe, style = type.bodySmall, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TurnButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(24.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** Why a neighbour is one: the sentence its link stands in, or what the two have in common. */
@Composable
private fun reason(state: NoteMapState, centre: Int, other: Neighbour, look: MapLook, ink: Color): AnnotatedString {
    val strings = SheafTheme.strings
    fun locked(sheet: Int) = state.map.sheets.getOrNull(sheet)?.note?.details?.locked != false
    val from: NoteLink? = other.thread?.link ?: other.thread?.back
    return when {
        // A sentence out of a locked note is as locked as the note.
        locked(centre) || locked(other.sheet) -> AnnotatedString(look.words.getOrElse(other.sheet) { "" })
        from != null -> highlighted(from.snippet, listOf(from.link), Color.Transparent, ink)
        else -> when (val by = other.hint!!.related.by) {
            is RelatedBy.Named -> highlighted(by.snippet, listOf(by.at), Color.Transparent, ink)
            is RelatedBy.Shared -> AnnotatedString(strings.relatedBecause(by))
        }
    }
}

/** The card comes up under the finger that chose the note; a tap this soon after isn't one on the card. */
private const val GHOST_TAP_MS = 400L
