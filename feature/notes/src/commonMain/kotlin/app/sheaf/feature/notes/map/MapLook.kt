// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.folderTones
import app.sheaf.core.designsystem.noteWash
import app.sheaf.core.model.NoteSummary
import app.sheaf.feature.notes.noteName
import app.sheaf.feature.notes.rowPreview
import app.sheaf.feature.notes.stamp
import app.sheaf.feature.notes.washColor
import kotlinx.datetime.TimeZone

/** What an island or a neighbourhood is called. */
internal fun IslandKind.title(map: NoteMap, strings: SheafStrings): String = when (this) {
    is IslandKind.InFolder -> folder.name
    is IslandKind.Tagged -> "#$tag"
    is IslandKind.Around -> map.find(note)?.let { noteName(map.sheets[it].note, strings) } ?: strings.otherNotes
    is IslandKind.Written -> strings.writtenBetween(from % 12 + 1, from / 12, to % 12 + 1, to / 12)
    IslandKind.Rest -> strings.otherNotes
    // Without a folder on the map there is none they are outside of.
    IslandKind.Loose -> if (map.islands.size == 1) strings.allNotes else strings.noFolder
}

/** The words of [note] a sheet and a card show; a locked note's say only that it is locked. */
internal fun mapWords(note: NoteSummary, strings: SheafStrings): String =
    if (note.details.locked) strings.lockedPreview else rowPreview(note.underHeadline, note.tags).trim()

/**
 * The colour of each island and neighbourhood: its folder's own, and for one without, the first of the ten that no other has. It comes from the
 * island's name among the kept places and not from its order, so a new folder doesn't repaint the others.
 */
internal fun islandColors(kinds: List<IslandKind>): List<FolderColor?> {
    val used = HashSet<FolderColor>()
    val result = arrayOfNulls<FolderColor>(kinds.size)
    kinds.forEachIndexed { i, kind -> (kind as? IslandKind.InFolder)?.let { FolderColor.of(it.folder.color) }?.let { result[i] = it; used += it } }
    kinds.forEachIndexed { i, kind ->
        if (result[i] != null || kind == IslandKind.Loose || kind == IslandKind.Rest) return@forEachIndexed
        val all = FolderColor.entries
        val first = (kind.key.fold(7) { hash, c -> hash * 31 + c.code } and Int.MAX_VALUE) % all.size
        result[i] = (0 until all.size).map { all[(first + it * 3) % all.size] }.firstOrNull { it !in used }?.also { used += it } ?: all[first]
    }
    return result.toList()
}

/** A list whose items are made as they are asked for: of a large library only a few names are ever read. */
private class Asked(override val size: Int, private val make: (Int) -> String) : AbstractList<String>() {
    private val made = arrayOfNulls<String>(size)

    override fun get(index: Int): String = made[index] ?: make(index).also { made[index] = it }
}

private fun ColorScheme.look(color: FolderColor?, plain: IslandLook): IslandLook =
    if (color == null) plain else folderTones(color).let { IslandLook(ground = it.container, ink = it.accent, dot = it.accent) }

@Composable
internal fun rememberMapLook(map: NoteMap): MapLook {
    val scheme = MaterialTheme.colorScheme
    val extras = SheafTheme.extras
    val strings = SheafTheme.strings
    val label = MaterialTheme.typography.bodyMedium
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lock = rememberVectorPainter(Icons.Rounded.Lock)
    val pin = rememberVectorPainter(Icons.Rounded.PushPin)
    // Few colours on many notes, so each wash is made once.
    val washes = remember(map) { map.sheets.mapNotNullTo(LinkedHashSet()) { washColor(it.note) }.toList() }
    val washed = washes.associateWith { color -> key(color) { noteWash(color) } }
    return remember(map, scheme, extras, strings, label, rtl, lock, pin, washed) {
        val dark = scheme.surface.luminance() < 0.5f
        val plain = IslandLook(
            ground = scheme.onSurface.copy(alpha = if (dark) 0.14f else 0.09f).compositeOver(extras.ground),
            ink = scheme.onSurfaceVariant,
            dot = scheme.outline,
        )
        // Paper lies on the islands, so in the dark too it is lighter than they are.
        val paper = if (dark) lerp(extras.listContainer, scheme.onSurface, 0.2f) else extras.listContainer
        fun lookOf(map: NoteMap): MapLook {
            val hoods = map.parts.filter { it.within != null }
            // Without folders the land isn't seen: it is all there is, and its neighbourhoods are the map.
            val alone = map.islands.size == 1 && hoods.isNotEmpty()
            val colors = islandColors((map.islands + hoods).map { it.kind })
            val islands = colors.take(map.islands.size).map { color ->
                scheme.look(color, plain).let { if (dark && color != null) it.copy(ground = lerp(it.ground, extras.ground, 0.38f)) else it }
            }
            val hoodLooks = colors.drop(map.islands.size).map { color ->
                // A tint of the land and not a land of its own, so that nobody takes it for a folder; without any, what an island is.
                val own = scheme.look(color, plain)
                if (color == null) own else own.copy(ground = if (alone) (if (dark) lerp(own.ground, extras.ground, 0.38f) else own.ground) else lerp(plain.ground, own.ground, if (dark) 0.5f else 0.62f))
            }
            val islandNames = map.islands.map { it.kind.title(map, strings) }
            return MapLook(
                map = map,
                ground = extras.ground,
                paper = paper,
                ink = scheme.onSurface,
                quietInk = scheme.onSurfaceVariant,
                line = scheme.onSurface.copy(alpha = if (dark) 0.22f else 0.14f).compositeOver(paper),
                accent = scheme.primary,
                onAccent = scheme.onPrimary,
                ago = { at -> strings.stamp(stamp(at, nowMs(), TimeZone.currentSystemDefault())) },
                plain = plain,
                islands = if (alone) islands.map { it.copy(ground = extras.ground) } else islands,
                parts = map.parts.indices.filter { map.parts[it].within == null }.map { islands[map.islandOf(it)] } + hoodLooks,
                papers = map.sheets.map { sheet -> washColor(sheet.note)?.let(washed::get) },
                islandNames = islandNames,
                partNames = map.parts.indices.map { if (map.isNamedHood(it)) map.parts[it].kind.title(map, strings) else islandNames[map.islandOf(it)] },
                names = Asked(map.sheets.size) { noteName(map.sheets[it].note, strings) },
                words = Asked(map.sheets.size) { mapWords(map.sheets[it].note, strings) },
                label = label.copy(fontSize = 12.5.sp, lineHeight = 16.sp, textAlign = TextAlign.Center, textDirection = TextDirection.Content),
                dark = dark,
                rtl = rtl,
                lock = lock,
                pin = pin,
                of = ::lookOf,
            )
        }
        lookOf(map)
    }
}
