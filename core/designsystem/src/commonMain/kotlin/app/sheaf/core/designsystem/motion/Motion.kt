// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.animateColorAsState as composeColor
import androidx.compose.animation.expandHorizontally as composeExpandHorizontally
import androidx.compose.animation.expandVertically as composeExpandVertically
import androidx.compose.animation.fadeIn as composeFadeIn
import androidx.compose.animation.fadeOut as composeFadeOut
import androidx.compose.animation.scaleIn as composeScaleIn
import androidx.compose.animation.scaleOut as composeScaleOut
import androidx.compose.animation.shrinkHorizontally as composeShrinkHorizontally
import androidx.compose.animation.shrinkVertically as composeShrinkVertically
import androidx.compose.animation.slideInHorizontally as composeSlideInHorizontally
import androidx.compose.animation.slideInVertically as composeSlideInVertically
import androidx.compose.animation.slideOutHorizontally as composeSlideOutHorizontally
import androidx.compose.animation.slideOutVertically as composeSlideOutVertically
import androidx.compose.animation.core.animateDpAsState as composeDp
import androidx.compose.animation.core.animateFloatAsState as composeFloat
import androidx.compose.animation.core.animateIntAsState as composeInt
import androidx.compose.animation.core.animateOffsetAsState as composeOffset
import androidx.compose.animation.core.spring as composeSpring
import androidx.compose.animation.core.tween as composeTween
import kotlin.math.roundToInt

/**
 * How many times quicker everything in Sheaf moves than the times and springs written where it moves, which are
 * Material's. The functions of this file have the names and defaults of Compose's own and are what the app imports
 * instead, so this one number sets the pace of every screen, menu, row and press. The shape of each movement (how far,
 * how springy, in what order) stays as it is written; only the time it takes changes.
 *
 * It was 5 for a day. At that pace a note opened in four frames and a spring was over before the eye had seen it: a
 * movement of so few frames reads as a jump, and the app as one that is broken rather than quick. A little under
 * Material's own times is quick and still seen.
 */
const val PACE = 1.2f

/** Active motion pace multiplier (from Developer settings); 0 means instant transitions. */
@Volatile
var currentPace: Float = PACE

/** When true, extra cosmetic motion (overscroll stretch, press tilt) is skipped to save battery. */
@Volatile
var lowPowerMotion: Boolean = false

/** Compose-scoped low-power flag matching [lowPowerMotion]. */
val LocalLowPower = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * True only while a note's card-to-screen opening morph is actively animating. While true, the editor keeps showing
 * its lightweight frame-0 preview so heavy LazyColumn/TextField/Toolbar composition never interrupts the 120fps morph.
 */
val LocalNoteOpening = androidx.compose.runtime.compositionLocalOf { false }

/** A spring that settles [currentPace] times sooner: the time a spring takes goes with one over the root of its stiffness. */
fun <T> spring(
    dampingRatio: Float = Spring.DampingRatioNoBouncy,
    stiffness: Float = Spring.StiffnessMedium,
    visibilityThreshold: T? = null,
): SpringSpec<T> {
    val pace = currentPace
    if (pace <= 0f) return composeSpring(Spring.DampingRatioNoBouncy, 100_000f, visibilityThreshold)
    return composeSpring(dampingRatio, stiffness * pace * pace, visibilityThreshold)
}

fun <T> tween(durationMillis: Int = 300, delayMillis: Int = 0, easing: Easing = FastOutSlowInEasing): TweenSpec<T> {
    val pace = currentPace
    if (pace <= 0f) return composeTween(0, 0, easing)
    return composeTween((durationMillis / pace).roundToInt(), (delayMillis / pace).roundToInt(), easing)
}

/** [base], as Material's own components move with it, at Sheaf's pace. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class PacedMotionScheme(private val base: MotionScheme) : MotionScheme {
    override fun <T> defaultSpatialSpec() = paced<T>(base.defaultSpatialSpec())

    override fun <T> fastSpatialSpec() = paced<T>(base.fastSpatialSpec())

    override fun <T> slowSpatialSpec() = paced<T>(base.slowSpatialSpec())

    override fun <T> defaultEffectsSpec() = paced<T>(base.defaultEffectsSpec())

    override fun <T> fastEffectsSpec() = paced<T>(base.fastEffectsSpec())

    override fun <T> slowEffectsSpec() = paced<T>(base.slowEffectsSpec())

    private fun <T> paced(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
        if (spec is SpringSpec<T>) spring(spec.dampingRatio, spec.stiffness, spec.visibilityThreshold) else spec
}

/**
 * [base] for a bottom sheet. Material sends a sheet off with the spring of a small fade, so that a panel of half the
 * screen is gone in three frames; here it is seen to go, and a rising one settles with the least give.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class SheetMotionScheme(private val base: MotionScheme) : MotionScheme by base {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 420f)

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spring(stiffness = 620f)
}

fun fadeIn(animationSpec: FiniteAnimationSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow), initialAlpha: Float = 0f): EnterTransition =
    composeFadeIn(animationSpec, initialAlpha)

fun fadeOut(animationSpec: FiniteAnimationSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow), targetAlpha: Float = 0f): ExitTransition =
    composeFadeOut(animationSpec, targetAlpha)

fun scaleIn(
    animationSpec: FiniteAnimationSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow),
    initialScale: Float = 0f,
    transformOrigin: TransformOrigin = TransformOrigin.Center,
): EnterTransition = composeScaleIn(animationSpec, initialScale, transformOrigin)

fun scaleOut(
    animationSpec: FiniteAnimationSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow),
    targetScale: Float = 0f,
    transformOrigin: TransformOrigin = TransformOrigin.Center,
): ExitTransition = composeScaleOut(animationSpec, targetScale, transformOrigin)

private fun places() = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)

private fun sizes() = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntSize.VisibilityThreshold)

fun slideInHorizontally(animationSpec: FiniteAnimationSpec<IntOffset> = places(), initialOffsetX: (fullWidth: Int) -> Int = { -it / 2 }): EnterTransition =
    composeSlideInHorizontally(animationSpec, initialOffsetX)

fun slideOutHorizontally(animationSpec: FiniteAnimationSpec<IntOffset> = places(), targetOffsetX: (fullWidth: Int) -> Int = { -it / 2 }): ExitTransition =
    composeSlideOutHorizontally(animationSpec, targetOffsetX)

fun slideInVertically(animationSpec: FiniteAnimationSpec<IntOffset> = places(), initialOffsetY: (fullHeight: Int) -> Int = { -it / 2 }): EnterTransition =
    composeSlideInVertically(animationSpec, initialOffsetY)

fun slideOutVertically(animationSpec: FiniteAnimationSpec<IntOffset> = places(), targetOffsetY: (fullHeight: Int) -> Int = { -it / 2 }): ExitTransition =
    composeSlideOutVertically(animationSpec, targetOffsetY)

fun expandVertically(animationSpec: FiniteAnimationSpec<IntSize> = sizes(), expandFrom: Alignment.Vertical = Alignment.Bottom): EnterTransition =
    composeExpandVertically(animationSpec, expandFrom)

fun shrinkVertically(animationSpec: FiniteAnimationSpec<IntSize> = sizes(), shrinkTowards: Alignment.Vertical = Alignment.Bottom): ExitTransition =
    composeShrinkVertically(animationSpec, shrinkTowards)

fun expandHorizontally(animationSpec: FiniteAnimationSpec<IntSize> = sizes(), expandFrom: Alignment.Horizontal = Alignment.End): EnterTransition =
    composeExpandHorizontally(animationSpec, expandFrom)

fun shrinkHorizontally(animationSpec: FiniteAnimationSpec<IntSize> = sizes(), shrinkTowards: Alignment.Horizontal = Alignment.End): ExitTransition =
    composeShrinkHorizontally(animationSpec, shrinkTowards)

@Composable
fun animateFloatAsState(targetValue: Float, animationSpec: AnimationSpec<Float> = spring(), label: String = "FloatAnimation"): State<Float> =
    composeFloat(targetValue, animationSpec, label = label)

@Composable
fun animateDpAsState(targetValue: Dp, animationSpec: AnimationSpec<Dp> = spring(visibilityThreshold = Dp.VisibilityThreshold), label: String = "DpAnimation"): State<Dp> =
    composeDp(targetValue, animationSpec, label = label)

@Composable
fun animateIntAsState(targetValue: Int, animationSpec: AnimationSpec<Int> = spring(visibilityThreshold = Int.VisibilityThreshold), label: String = "IntAnimation"): State<Int> =
    composeInt(targetValue, animationSpec, label = label)

@Composable
fun animateOffsetAsState(
    targetValue: Offset,
    animationSpec: AnimationSpec<Offset> = spring(visibilityThreshold = Offset.VisibilityThreshold),
    label: String = "OffsetAnimation",
): State<Offset> = composeOffset(targetValue, animationSpec, label = label)

@Composable
fun animateColorAsState(targetValue: Color, animationSpec: AnimationSpec<Color> = spring(), label: String = "ColorAnimation"): State<Color> =
    composeColor(targetValue, animationSpec, label = label)

/** How a container's bounds move to where it is going, for shared bounds. */
fun boundsSpec(dampingRatio: Float = Spring.DampingRatioNoBouncy, stiffness: Float = Spring.StiffnessMediumLow): FiniteAnimationSpec<Rect> =
    spring(dampingRatio, stiffness, Rect.VisibilityThreshold)

/** How something grows to its new size, for `animateContentSize`. */
fun sizeSpec(): FiniteAnimationSpec<IntSize> = sizes()

/** The row fades in and out and glides to its place as the list around it changes. */
fun LazyItemScope.movingItem(): Modifier = Modifier.animateItem(fades(), places(), fades())

/** The card fades in and out and glides to its place as the grid around it changes. */
fun LazyStaggeredGridItemScope.movingItem(): Modifier = Modifier.animateItem(fades(), places(), fades())

private fun fades() = spring<Float>(stiffness = Spring.StiffnessMediumLow)
