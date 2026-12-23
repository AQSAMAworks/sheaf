// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.GeoPoint
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import coil3.compose.AsyncImage

/** The map is open: to add a place, or on the one of [block]. */
internal class Placing(val block: Block?)

/** What the screen does for the places in a note. */
internal class PlaceTools(
    /** Opens the map on a place, to look around or to move it. Null without a map. */
    val open: ((Block) -> Unit)? = null,
    /** Gets the map of a place that was added without a connection, and keeps it with the note. */
    val fetchMap: suspend (Block) -> Unit = {},
)

internal val LocalPlaceTools = staticCompositionLocalOf { PlaceTools() }

internal val BlockKind.Place.at: GeoPoint get() = GeoPoint(latitude, longitude)

/** Whether the theme around here is a dark one. */
internal val darkAround: Boolean @Composable get() = MaterialTheme.colorScheme.surface.luminance() < .5f

/** Opens [kind] in the person's maps app, or on the web when they have none. */
internal fun UriHandler.openMaps(kind: BlockKind.Place, name: String) {
    runCatching { openUri(mapsLink(kind.at, kind.zoom, name)) }.onFailure { runCatching { openUri(webMapLink(kind.at, kind.zoom)) } }
}

/**
 * A place in the note: its map, kept with the note so it shows without a connection, over its name and address. A tap on
 * the map opens the real one there.
 */
@Composable
internal fun PlaceRow(block: Block, kind: BlockKind.Place, controller: EditorController, attachmentPath: suspend (String) -> String?, arrived: Int, readOnly: Boolean, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val tools = LocalPlaceTools.current
    val maps = LocalUriHandler.current
    val path by produceState<String?>(null, kind.map, arrived) { value = if (kind.map.isEmpty()) null else attachmentPath(kind.map) }
    if (kind.map.isEmpty() && !readOnly) LaunchedEffect(block.id, kind.at, kind.zoom) { tools.fetchMap(block) }
    val shape = MaterialTheme.shapes.large
    val open = tools.open?.takeIf { !readOnly }
    val where = kind.address.ifBlank { coordinates(kind.latitude, kind.longitude) }
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(shape)
            .background(colors.surfaceContainerLowest)
            .border(1.dp, colors.outlineVariant, shape),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = if (open != null) strings.changePlace else strings.openInMaps) { if (open != null) open(block) else maps.openMaps(kind, block.text) }
                .semantics { contentDescription = "${block.text.ifBlank { strings.place }}, $where" },
        ) {
            val dark = darkAround
            Box(Modifier.fillMaxWidth().height((maxWidth * MapShape).coerceAtMost(240.dp)), contentAlignment = Alignment.Center) {
                val file = path
                if (file != null) {
                    AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = mapFilter(dark), modifier = Modifier.fillMaxSize())
                    MapCredit(Modifier.align(Alignment.BottomEnd).padding(6.dp))
                } else {
                    val line = colors.outlineVariant
                    Canvas(Modifier.fillMaxSize().background(colors.surfaceContainer)) { drawContours(line) }
                }
                Canvas(Modifier.fillMaxSize()) { drawPin(Offset(size.width / 2, size.height / 2), 26.dp.toPx(), colors.primary, colors.onPrimary) }
            }
        }
        Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                NameField(block, controller, strings.place, MaterialTheme.typography.titleSmall, readOnly, Modifier.fillMaxWidth())
                Text(
                    where,
                    style = MaterialTheme.typography.bodySmall.let { it.copy(textDirection = directionOf(where) ?: it.textDirection) },
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ToolButton(Icons.Rounded.Directions, strings.openInMaps) { maps.openMaps(kind, block.text) }
        }
    }
}

/** Whose map it is: their licence asks for it on every map, and it is owed. */
@Composable
internal fun MapCredit(modifier: Modifier = Modifier) {
    Text(
        "© OpenStreetMap",
        // A name in Latin letters: the sign stays before it in an Arabic app too.
        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = .78f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** The lines of a map of hills, for a place whose own map hasn't come. */
private fun DrawScope.drawContours(color: Color) {
    val middle = Offset(size.width * .5f, size.height * .5f)
    for (i in 1..9) {
        val wide = size.height * .3f * i
        drawOval(color.copy(alpha = (1f - i * .09f)), Offset(middle.x - wide * (.9f + i % 3 * .12f), middle.y - wide * .42f), androidx.compose.ui.geometry.Size(wide * 1.9f, wide * (.8f + i % 2 * .1f)), style = Stroke(1.dp.toPx()))
    }
}
