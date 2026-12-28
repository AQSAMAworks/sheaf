// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.material.icons.rounded.Crop
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.MenuBox
import app.sheaf.core.designsystem.SheafMenu
import app.sheaf.core.designsystem.SheafMenuItem
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.CoverLook
import app.sheaf.core.model.NoteDetails
import coil3.compose.AsyncImage
import kotlin.math.abs

/** What can be done with a note's cover. What changes it is null where the note is only read, or nothing brings pictures. */
internal class CoverTools(
    val attachmentPath: suspend (String) -> String?,
    val arrived: Int,
    val open: (String) -> Unit,
    val change: (((NoteDetails) -> NoteDetails) -> Unit)?,
    val add: (() -> Unit)?,
    val edit: ((String) -> Unit)? = null,
    /** Whether the small marks that open its options show now. */
    val marked: () -> Boolean = { true },
)

/** Where one picture of a cover lies, in dp from the start and the top. */
internal data class CoverTile(val x: Float, val y: Float, val width: Float, val height: Float)

/** Between the pictures of a cover, in dp: as between those of a note. */
internal const val CoverGap = MosaicGap

/** How many small pictures stand beside the large one; the last of them counts those that have no room. */
internal const val CoverSquares = 3

/**
 * How a cover [width] dp wide and at most [most] tall shows pictures of these [aspects]: the first large and in its own
 * shape as far as that goes, the others as squares in a column beside it, down its whole height.
 */
internal fun coverTiles(aspects: List<Float>, width: Float, most: Float): List<CoverTile> {
    val shape = (aspects.firstOrNull() ?: return emptyList()).coerceIn(.4f, 4f)
    val small = minOf(aspects.size - 1, CoverSquares)
    if (small == 0) return listOf(CoverTile(0f, 0f, width, (width / shape).coerceIn(minOf(width * .36f, most), most)))
    val gaps = (small - 1) * CoverGap
    // Squares as tall together as the large picture is beside them.
    val exact = (width - CoverGap - shape * gaps) / (1 + shape * small)
    val side = exact.coerceIn(width * .2f, width * .36f).coerceAtMost((most - gaps) / small)
    val column = side * small + gaps
    // Few squares beside an upright picture are let grow taller, up to a point, so it is not cut too much.
    val tall = if (exact > side) ((width - CoverGap - side) / shape).coerceIn(column, maxOf(column, minOf(most, column * 1.6f))) else column
    val each = (tall - gaps) / small
    return listOf(CoverTile(0f, 0f, width - CoverGap - side, tall)) +
        (0 until small).map { CoverTile(width - side, it * (each + CoverGap), side, each) }
}

/** The pictures a note opens with, above its title. A tap opens one, a hold has what can be done with it. */
@Composable
internal fun CoverPictures(covers: List<String>, look: CoverLook, tools: CoverTools, most: Dp, modifier: Modifier = Modifier) {
    if (covers.isEmpty()) return
    val aspects = rememberShapes(covers, tools.attachmentPath, tools.arrived)
    if (look == CoverLook.Pages && covers.size > 1) return CoverPages(covers, aspects, tools, most, modifier)
    BoxWithConstraints(modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        val room = maxWidth.value
        val tiles = remember(covers, aspects, room, most) { coverTiles(covers.map { aspects[it] ?: 1.5f }, room, most.value) }
        Box(Modifier.fillMaxWidth().height(tiles.first().height.dp)) {
            tiles.forEachIndexed { i, tile ->
                key(covers[i]) {
                    val more = if (i == tiles.lastIndex) covers.size - tiles.size else 0
                    CoverPicture(
                        covers, i, tools, CoverLook.Collage,
                        Modifier.offset(tile.x.dp, tile.y.dp).size(tile.width.dp, tile.height.dp),
                        corner = if (i == 0) 20.dp else 14.dp,
                        more = more,
                    )
                }
            }
        }
    }
}

/** Each picture whole, a page of its own: the next one shows at the edge, and dots say how many there are. */
@Composable
private fun CoverPages(covers: List<String>, aspects: Map<String, Float>, tools: CoverTools, most: Dp, modifier: Modifier) {
    val pager = rememberPagerState { covers.size }
    BoxWithConstraints(modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        val peek = 28.dp
        val room = (maxWidth - peek).value
        fun tall(i: Int): Float = (room / (aspects[covers.getOrNull(i) ?: return 0f] ?: 1.5f)).coerceAtMost(most.value)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                pager,
                // As tall as the picture shown, and between two of them on the way from one to the other.
                Modifier.fillMaxWidth().layout { measurable, constraints ->
                    val at = pager.currentPage
                    val off = pager.currentPageOffsetFraction
                    val next = (if (off < 0) at - 1 else at + 1).coerceIn(covers.indices)
                    val height = (tall(at) + (tall(next) - tall(at)) * abs(off)).dp.roundToPx()
                    val placed = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    layout(placed.width, height) { placed.place(0, 0) }
                },
                contentPadding = PaddingValues(end = peek),
                pageSpacing = CoverGap.dp,
                verticalAlignment = Alignment.Top,
                key = { covers[it] },
            ) { page ->
                val shape = aspects[covers[page]] ?: 1.5f
                val height = tall(page)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    CoverPicture(covers, page, tools, CoverLook.Pages, Modifier.width(minOf(room, height * shape).dp).height(height.dp), corner = 20.dp)
                }
            }
            Dots(pager, Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun Dots(pager: PagerState, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(pager.pageCount) { i ->
            Box(
                Modifier.size(7.dp).graphicsLayer {
                    val near = (1f - abs(pager.currentPage + pager.currentPageOffsetFraction - i)).coerceIn(0f, 1f)
                    alpha = .28f + .72f * near
                    scaleX = .8f + .3f * near
                    scaleY = scaleX
                }.background(ink, CircleShape),
            )
        }
    }
}

/** One picture of the cover, the [at]th of [covers]; [more] are left that have no place of their own. */
@Composable
private fun CoverPicture(covers: List<String>, at: Int, tools: CoverTools, look: CoverLook, modifier: Modifier, corner: Dp, more: Int = 0) {
    val strings = SheafTheme.strings
    val hash = covers[at]
    val path by produceState<String?>(null, hash, tools.arrived) { value = tools.attachmentPath(hash).orEmpty() }
    var menu by remember { mutableStateOf(false) }
    val change = tools.change
    MenuBox({ menu = it }, modifier, enabled = change != null) {
        Box(
            Modifier
                .fillMaxSize()
                .squish()
                .clip(RoundedCornerShape(corner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Image, onClickLabel = strings.openPicture) { tools.open(hash) }
                .semantics { contentDescription = strings.coverPicture(at + 1, covers.size) },
            contentAlignment = Alignment.Center,
        ) {
            val file = path
            if (!file.isNullOrEmpty()) {
                AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else if (file != null) {
                Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (more > 0) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)), contentAlignment = Alignment.Center) {
                    Text(strings.moreCovers(more), color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        // A hold opens the same menu, but nothing says so.
        if (change != null && (at == 0 || look == CoverLook.Pages)) {
            AnimatedVisibility(tools.marked(), Modifier.align(Alignment.TopEnd), enter = fadeIn(), exit = fadeOut()) {
                Row {
                    tools.add?.takeIf { covers.size < NoteDetails.MAX_COVERS }?.let { MoreMark(strings.addToCover, icon = Icons.Outlined.AddPhotoAlternate, onClick = it) }
                    MoreMark(strings.coverOptions) { menu = true }
                }
            }
        }
        if (change != null) {
            SheafMenu(expanded = menu, onDismissRequest = { menu = false }) {
                @Composable
                fun item(label: String, icon: ImageVector, danger: Boolean = false, run: () -> Unit) {
                    val ink = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    SheafMenuItem(
                        text = { Text(label, color = ink) },
                        leadingIcon = { Icon(icon, contentDescription = null, tint = ink) },
                        onClick = {
                            menu = false
                            run()
                        },
                    )
                }
                tools.edit?.let { edit -> item(strings.editPicture, Icons.Rounded.Crop) { edit(hash) } }
                if (at > 0) item(strings.coverFirst, Icons.Rounded.LooksOne) { change { d -> d.copy(covers = listOf(hash) + (d.covers - hash)) } }
                if (covers.size > 1) {
                    if (look == CoverLook.Collage) {
                        item(strings.coverPages, Icons.Rounded.ViewCarousel) { change { it.copy(coverLook = CoverLook.Pages.name) } }
                    } else {
                        item(strings.coverCollage, Icons.Rounded.AutoAwesomeMosaic) { change { it.copy(coverLook = null) } }
                    }
                }
                tools.add?.takeIf { covers.size < NoteDetails.MAX_COVERS }?.let { item(strings.addToCover, Icons.Outlined.AddPhotoAlternate, run = it) }
                HorizontalDivider()
                item(strings.removeFromCover, Icons.Outlined.HideImage, danger = true) { change { it.copy(covers = it.covers - hash) } }
            }
        }
    }
}

/** A cover's pictures as the blocks they would be in the note, for what shows blocks. */
internal fun coverBlocks(covers: List<String>): List<Block> = covers.map { Block(id = coverId(it), parent = null, depth = 0, kind = BlockKind.Image(it), spans = emptyList()) }

internal fun coverId(hash: String) = BlockId("cover:$hash")
