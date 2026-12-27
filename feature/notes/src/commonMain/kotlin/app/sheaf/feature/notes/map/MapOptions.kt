// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.elastic
import app.sheaf.core.designsystem.tick
import app.sheaf.core.designsystem.toggle
import app.sheaf.feature.notes.monthTitle
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth

/** The month whose end [until] is. */
internal fun monthOf(until: Long): YearMonth = Instant.fromEpochMilliseconds(until).toLocalDateTime(TimeZone.currentSystemDefault()).date.yearMonth

/** The ends of the months from the first note to now, each as the last moment in it; the last one is null, for now. */
internal fun mapMonths(first: Long, now: Long, zone: TimeZone): List<Pair<YearMonth, Long?>> {
    fun month(at: Long) = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone).date.yearMonth
    val last = month(now)
    var month = month(minOf(first, now))
    val result = ArrayList<Pair<YearMonth, Long?>>()
    while (month < last && result.size < MONTHS_MOST) {
        val next = if (month.month.number == 12) YearMonth(month.year + 1, 1) else YearMonth(month.year, month.month.number + 1)
        result += month to LocalDate(next.year, next.month, 1).atStartOfDayIn(zone).toEpochMilliseconds() - 1
        month = next
    }
    result += last to null
    return result
}

private const val MONTHS_MOST = 1200

/**
 * What the map shows and how: what its colours say, how far back in time it is, and whether it offers missing links. It
 * floats low over the map, which changes in sight as they do.
 */
@Composable
internal fun MapOptions(state: NoteMapState, tallest: Dp, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val haptics = LocalHapticFeedback.current
    GlassSurface(shape = RoundedCornerShape(28.dp), solid = SheafTheme.extras.searchBar, elevation = 6.dp, modifier = modifier) {
        Column(Modifier.heightIn(max = tallest).elastic().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(strings.mapColour, style = type.titleSmall, modifier = Modifier.semantics { heading() })
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                MapLens.entries.forEachIndexed { i, lens ->
                    SegmentedButton(
                        selected = state.lens == lens,
                        onClick = {
                            if (state.lens != lens) haptics.tick()
                            state.lens = lens
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, MapLens.entries.size),
                        icon = {},
                        label = {
                            Text(
                                when (lens) {
                                    MapLens.Folder -> strings.colourFolder
                                    MapLens.Recent -> strings.colourRecent
                                    MapLens.Todos -> strings.colourTodos
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            Text(
                when (state.lens) {
                    MapLens.Folder -> strings.colourFolderHint
                    MapLens.Recent -> strings.colourRecentHint
                    MapLens.Todos -> strings.colourTodosHint
                },
                style = type.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            val months = remember(state.map) { state.map.sheets.minOfOrNull { it.note.createdAt }?.let { mapMonths(it, nowMs(), TimeZone.currentSystemDefault()) }.orEmpty() }
            if (months.size > 1) {
                val at = months.indexOfFirst { it.second == state.until }.takeIf { it >= 0 } ?: months.lastIndex
                val count = state.map.sheets.indices.count(state::there)
                val said = (if (at == months.lastIndex) strings.timeNow else monthTitle(months[at].first, strings)) + ", ".takeIf { !strings.rightToLeft }.orEmpty() + "، ".takeIf { strings.rightToLeft }.orEmpty() + strings.noteCount(count)
                // One under the other where they don't fit side by side.
                FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(strings.backInTime, style = type.titleSmall, modifier = Modifier.padding(end = 12.dp))
                    Text(said, style = type.bodySmall, color = scheme.onSurfaceVariant)
                }
                Slider(
                    value = at.toFloat(),
                    onValueChange = { to ->
                        val next = to.roundToInt().coerceIn(months.indices)
                        if (next != at) {
                            haptics.tick()
                            state.until = months[next].second
                        }
                    },
                    valueRange = 0f..months.lastIndex.toFloat(),
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = strings.backInTime
                        stateDescription = said
                    },
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .toggleable(state.offers, role = Role.Switch) { on ->
                        haptics.toggle(on)
                        state.offers = on
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(strings.offerLinks, style = type.titleSmall)
                    Text(strings.offerLinksHint, style = type.bodySmall, color = scheme.onSurfaceVariant)
                }
                Switch(checked = state.offers, onCheckedChange = null)
            }
        }
    }
}
