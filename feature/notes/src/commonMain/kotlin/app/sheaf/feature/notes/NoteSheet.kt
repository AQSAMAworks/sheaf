// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.launch

/** The outline of a picked row or card: a picked row takes the fully rounded shape of a selected list item. */
internal val PickedShape = RoundedCornerShape(24.dp)

/** How round a row is and how far its fill has turned into the picked one, 0 to 1. Read as the row is drawn. */
@Stable
private class SheetLook(picked: Boolean) {
    val round = Animatable(if (picked) 1f else 0f)
    val tint = Animatable(if (picked) 1f else 0f)
    val lift = Animatable(0f)
    private val pressed = ArrayList<Interaction>(2)

    /** A finger or the focus is on it. */
    var busy by mutableStateOf(false)
        private set

    fun hear(what: Interaction) {
        when (what) {
            is PressInteraction.Press, is FocusInteraction.Focus -> pressed += what
            is PressInteraction.Release -> pressed -= what.press
            is PressInteraction.Cancel -> pressed -= what.press
            is FocusInteraction.Unfocus -> pressed -= what.focus
        }
        busy = pressed.isNotEmpty()
    }
}

/**
 * The sheet a note of a list lies on: a segmented list item of Material's, with its measures, shapes and movements, made
 * for a list that is thrown. Material's own puts six colours, a shape and a shadow on springs as each row is composed,
 * and hands its styles down through four slots; that is most of what a row costs, all of it in the one frame in which the row comes
 * on screen. Here nothing is animated until a finger is on the row, and what moves is only drawn anew.
 *
 * [content] is the row's title and then what is under it, one node each, and then, if there is one, what stands at its end.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteSheet(
    index: Int,
    count: Int,
    picked: Boolean,
    fill: Color,
    pickedFill: Color,
    lifted: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onLongClickLabel: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val touches = remember { MutableInteractionSource() }
    val look = remember { SheetLook(picked) }
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(touches) { touches.interactions.collect(look::hear) }
    val round = if (picked || look.busy) 1f else 0f
    val tint = if (picked) 1f else 0f
    val lift = if (lifted) 1f else 0f
    LaunchedEffect(round, tint, lift) {
        // A row that is only scrolled by has nothing to move, and asks for no frame.
        if (look.round.value != round) launch { look.round.animateTo(round, spatial) }
        if (look.tint.value != tint) launch { look.tint.animateTo(tint, effects) }
        if (look.lift.value != lift) launch { look.lift.animateTo(lift, spatial) }
    }
    val still = remember(index == 0, index == count - 1) { segmentCorners(index, count) }
    Layout(
        content = content,
        modifier = modifier
            .semantics(mergeDescendants = true) {
                selected = picked
                role = Role.RadioButton
            }
            .graphicsLayer {
                val at = look.round.value
                shape = when (at) {
                    0f -> still
                    1f -> PickedShape
                    else -> segmentCorners(index, count, at)
                }
                clip = true
                shadowElevation = LiftedBy.toPx() * look.lift.value.coerceAtLeast(0f)
            }
            .drawBehind { drawRect(lerp(fill, pickedFill, look.tint.value.coerceIn(0f, 1f))) }
            .combinedClickable(
                interactionSource = touches,
                indication = FocusRipple,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        measurePolicy = SheetMeasure,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
private val FocusRipple = ripple(focusRingShape = PickedShape)

/** How far a row that is carried about stands off the page. */
private val LiftedBy = 8.dp

/** A list item as Material measures one: at the least as tall as its lines ask for, and from two lines and a bit on set from the top. */
private object SheetMeasure : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val end = measurables.getOrNull(2)?.measure(loose)
        val beside = loose.offset(horizontal = -(if (end == null) 0 else end.width + BESIDE.roundToPx()))
        val title = measurables[0].measure(beside)
        val under = measurables[1].measure(beside)
        val several = under[FirstBaseline] != under[LastBaseline]
        val words = title.height + under.height
        val least = ((if (several) TALLEST else TALL) - PADDING).roundToPx()
        val height = constraints.constrainHeight(maxOf(words, end?.height ?: 0, least))
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(title.width, under.width) + (end?.let { it.width + BESIDE.roundToPx() } ?: 0)
        val fromTop = height >= FROM_TOP.roundToPx()
        fun at(size: Int) = if (fromTop) 0 else (height - size) / 2
        return layout(width, height) {
            title.placeRelative(0, at(words))
            under.placeRelative(0, at(words) + title.height)
            end?.placeRelative(width - end.width, at(end.height))
        }
    }

    private val BESIDE = 12.dp
    private val PADDING = 20.dp
    private val TALL = 72.dp
    private val TALLEST = 88.dp
    private val FROM_TOP = 60.dp
}
