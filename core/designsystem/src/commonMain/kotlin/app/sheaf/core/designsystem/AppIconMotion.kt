// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppIconAnimation
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Renders [icon] with its choreographed opening animation ([AppIcon.animation]). Whenever [icon] or [replayKey]
 * changes (and [play] is true), the separated `ground` and `art` layers perform their signature entrance — ripples,
 * origami unfold, wax stamp press, prism light sweep, lantern halo, compass overshoot, mascot bounce, or card fan —
 * complete with a subtle luminous accent pass.
 */
@Composable
fun AnimatedAppIcon(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    mask: AppIconMask = AppIconMask.Squircle,
    shape: Shape = mask.shape(),
    parallax: Offset = Offset.Zero,
    replayKey: Int = 0,
    play: Boolean = true,
    /** Where it lies while it doesn't [play]: 1 at rest, 0 where its movement begins. */
    still: Float = 1f,
) {
    val layers = rememberAppIconLayers(icon)
    val monoGround = MaterialTheme.colorScheme.primaryContainer
    val monoInk = MaterialTheme.colorScheme.onPrimaryContainer
    val accent = MaterialTheme.colorScheme.primary
    val cameraDistancePx = with(LocalDensity.current) { 12f * density }

    val progress = remember { Animatable(if (play) 0f else still) }
    val sheen = remember { Animatable(0f) }

    LaunchedEffect(icon, replayKey, play) {
        if (!play) {
            progress.snapTo(still)
            sheen.snapTo(still)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        sheen.snapTo(0f)
        val pJob = launch {
            when (icon.animation) {
                AppIconAnimation.MascotBounce -> progress.animateTo(
                    1f,
                    spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow),
                )
                AppIconAnimation.WaxStamp -> progress.animateTo(
                    1f,
                    spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMedium),
                )
                AppIconAnimation.CompassSpin -> progress.animateTo(
                    1f,
                    spring(dampingRatio = 0.54f, stiffness = 260f),
                )
                AppIconAnimation.OrigamiUnfold -> progress.animateTo(
                    1f,
                    tween(durationMillis = 540, easing = FastOutSlowInEasing),
                )
                AppIconAnimation.TypePunch -> progress.animateTo(
                    1f,
                    spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessHigh),
                )
                else -> progress.animateTo(
                    1f,
                    spring(dampingRatio = 0.64f, stiffness = 320f),
                )
            }
        }
        val sJob = launch {
            sheen.animateTo(1f, tween(durationMillis = 680, easing = LinearEasing))
        }
        pJob.join()
        sJob.join()
    }

    // Read where it is drawn, so a frame of it moves two layers and composes nothing.
    val pose = { icon.animation.pose(progress.value, sheen.value) }

    Box(
        modifier
            .graphicsLayer {
                val now = pose()
                scaleX = now.tileScaleX
                scaleY = now.tileScaleY
                rotationY = now.tileRotY
                cameraDistance = cameraDistancePx
            }
            .clip(shape)
            .background(if (mask == AppIconMask.Monochrome) monoGround else Color.Transparent),
    ) {
        // Layer 1: Adaptive background ground (moves inversely with parallax)
        if (mask != AppIconMask.Monochrome) {
            Canvas(Modifier.fillMaxSize()) {
                val fullSize = size * 1.5f
                translate(-size.width / 4f - parallax.x * 0.35f, -size.height / 4f - parallax.y * 0.35f) {
                    with(layers.ground) { draw(fullSize) }
                }
            }
        }

        // Layer 2: Foreground art or monochrome silhouette with independent motion
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val now = pose()
                    scaleX = now.artScaleX
                    scaleY = now.artScaleY
                    rotationZ = now.artRotZ
                    translationX = now.artShiftX
                    translationY = now.artShiftY
                },
        ) {
            val fullSize = size * 1.5f
            translate(-size.width / 4f + parallax.x, -size.height / 4f + parallax.y) {
                if (mask == AppIconMask.Monochrome) {
                    with(layers.mono) { draw(fullSize, colorFilter = ColorFilter.tint(monoInk)) }
                } else {
                    with(layers.art) { draw(fullSize) }
                }
            }
        }

        // Layer 3: Signature kinetic light effect (only active while animating)
        Canvas(Modifier.fillMaxSize()) {
            val s = sheen.value
            if (s <= 0.01f || s >= 0.99f) return@Canvas
            val fade = sin(s * PI).toFloat()
            when (icon.animation) {
                AppIconAnimation.InkRipple, AppIconAnimation.WaxStamp -> {
                    val r = size.minDimension * (0.18f + 0.58f * s)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.42f * (1f - s)),
                        radius = r,
                        style = Stroke(width = size.minDimension * 0.045f * (1f - s * 0.5f)),
                    )
                }
                AppIconAnimation.LanternGlow -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFF3B0).copy(alpha = 0.45f * fade), Color.Transparent),
                            center = center,
                            radius = size.minDimension * (0.35f + 0.45f * s),
                        ),
                    )
                }
                else -> {
                    // Diagonal specular sheen sweep across the tile
                    val travel = (s * 2.2f - 0.6f) * size.width
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.30f * fade),
                                accent.copy(alpha = 0.14f * fade),
                                Color.Transparent,
                            ),
                            start = Offset(travel - size.width * 0.35f, 0f),
                            end = Offset(travel + size.width * 0.35f, size.height),
                        ),
                    )
                }
            }
        }
    }
}

/** Where the tile and the art on it are at one moment of the opening. */
private class IconPose {
    var tileScaleX = 1f
    var tileScaleY = 1f
    var tileRotY = 0f
    var artScaleX = 1f
    var artScaleY = 1f
    var artRotZ = 0f
    var artShiftY = 0f
    var artShiftX = 0f
}

/** The pose [p] of the way through its movement and [s] through its light; both end at 1, where everything lies still. */
private fun AppIconAnimation.pose(p: Float, s: Float): IconPose = IconPose().apply {
    val inv = (1f - p).coerceAtLeast(0f)
    when (this@pose) {
        AppIconAnimation.FanBloom -> {
            tileScaleX = 0.88f + 0.12f * p
            tileScaleY = tileScaleX
            artScaleX = 0.62f + 0.38f * p
            artScaleY = artScaleX
            artRotZ = -18f * inv
        }
        AppIconAnimation.InkRipple -> {
            tileScaleX = 0.90f + 0.10f * p
            tileScaleY = tileScaleX
            artScaleX = 0.58f + 0.42f * p
            artScaleY = artScaleX
            artShiftY = -14f * inv
        }
        AppIconAnimation.WaxStamp -> {
            val press = sin(s.coerceIn(0f, 1f) * PI).toFloat()
            tileScaleX = 1.08f - 0.08f * p - 0.04f * press
            tileScaleY = tileScaleX
            artScaleX = 1.24f - 0.24f * p
            artScaleY = artScaleX
            artRotZ = 8f * inv
        }
        AppIconAnimation.OrigamiUnfold -> {
            tileRotY = -36f * inv
            tileScaleX = 0.86f + 0.14f * p
            tileScaleY = tileScaleX
            artScaleX = 0.72f + 0.28f * p
            artScaleY = artScaleX
            artRotZ = -14f * inv
            artShiftY = 16f * inv
        }
        AppIconAnimation.LanternGlow -> {
            tileScaleX = 0.92f + 0.08f * p
            tileScaleY = tileScaleX
            artScaleX = 0.78f + 0.22f * p
            artScaleY = artScaleX
            artShiftY = 12f * inv
        }
        AppIconAnimation.PrismSweep -> {
            tileScaleX = 0.88f + 0.12f * p
            tileScaleY = tileScaleX
            artScaleX = 0.76f + 0.24f * p
            artScaleY = artScaleX
            artShiftX = -10f * inv
        }
        AppIconAnimation.CompassSpin -> {
            tileScaleX = 0.90f + 0.10f * p
            tileScaleY = tileScaleX
            artRotZ = -95f * inv
            artScaleX = 0.74f + 0.26f * p
            artScaleY = artScaleX
        }
        AppIconAnimation.MascotBounce -> {
            val squash = sin(s.coerceIn(0f, 1f) * PI).toFloat() * 0.10f
            tileScaleX = (0.86f + 0.14f * p) + squash * 0.4f
            tileScaleY = (0.86f + 0.14f * p) - squash * 0.3f
            artScaleX = (0.72f + 0.28f * p) + squash
            artScaleY = (0.72f + 0.28f * p) - squash * 0.6f
            artShiftY = -20f * inv
            artRotZ = 9f * sin(s.coerceIn(0f, 1f) * 2f * PI).toFloat() * (1f - s)
        }
        AppIconAnimation.TypePunch -> {
            val punch = sin(s.coerceIn(0f, 0.7f) / 0.7f * PI).toFloat()
            tileScaleX = 0.94f + 0.06f * p
            tileScaleY = tileScaleX
            artShiftY = -12f * inv + 4f * punch
            artScaleX = 0.84f + 0.16f * p
            artScaleY = artScaleX
        }
        AppIconAnimation.CardFan -> {
            tileScaleX = 0.88f + 0.12f * p
            tileScaleY = tileScaleX
            artShiftY = 18f * inv
            artShiftX = -10f * inv
            artRotZ = -8f * inv
        }
    }
}

/** The whole icon and the ground behind it at one moment of the way from the splash screen into the app. */
class LeavingIcon internal constructor(
    val scaleX: Float,
    val scaleY: Float,
    val rotationZ: Float,
    val rotationY: Float,
    /** In dp. */
    val shiftX: Float,
    val shiftY: Float,
    val alpha: Float,
    val groundAlpha: Float,
)

/** How long an icon takes from the splash screen into the app, before [pace]. */
const val LEAVING_MS = 340f

/**
 * The icon that lies still on the system's splash screen, [ms] into leaving it. It starts and ends as that one icon, so
 * nothing is swapped: it draws itself up the way its own movement begins, springs off, and goes up into the app. The ground
 * opens from the first moment, under all of that, so nobody waits for the page to watch an icon.
 */
fun AppIcon.leaving(ms: Float): LeavingIcon {
    val back = ((ms - WIND_MS) / (SPRUNG_MS - WIND_MS)).coerceIn(0f, 1f)
    val wound = if (ms < WIND_MS) {
        FastOutSlowInEasing.transform((ms / WIND_MS).coerceAtLeast(0f))
    } else {
        // Back past where it lay, and then to it.
        val t = back - 1f
        -t * t * (2.7f * t + 1.7f)
    }
    val pose = animation.pose(p = 1f - WOUND * wound, s = back)
    val gone = FastOutSlowInEasing.transform(((ms - GOES_MS) / (LEAVING_MS - GOES_MS)).coerceIn(0f, 1f))
    val lift = 1f + 0.18f * gone
    return LeavingIcon(
        // The art moves on its tile where it is drawn in two; here the whole of it takes half of that.
        scaleX = pose.tileScaleX * (1f + pose.artScaleX) / 2f * lift,
        scaleY = pose.tileScaleY * (1f + pose.artScaleY) / 2f * lift,
        rotationZ = pose.artRotZ / 2f,
        rotationY = pose.tileRotY,
        shiftX = pose.artShiftX / 2f,
        shiftY = pose.artShiftY / 2f,
        alpha = 1f - gone,
        groundAlpha = 1f - Opens.transform((ms / OPEN_MS).coerceIn(0f, 1f)),
    )
}

/** When it is drawn up, when it has sprung back, when it starts to go, and when the ground is open. */
private const val WIND_MS = 80f
private const val SPRUNG_MS = 320f
private const val GOES_MS = 155f
private const val OPEN_MS = 180f

/** Most of the way in the first third: the app is what someone came for. */
private val Opens = CubicBezierEasing(0.25f, 0.35f, 0.3f, 1f)

/** How far back into its own entrance an icon goes before it leaves. */
private const val WOUND = 0.5f

/**
 * Full-screen animated opening reveal for [icon]: its signature choreography on Sheaf's ground surface, which then blooms
 * out into the app. For the desktop, for Android before its own splash screens (12), whose icon goes into the app by
 * itself ([leaving]), and for the previews inside Settings. It lies over an app that is already there, begins once that
 * app has taken its first, slow frames, and a touch goes through to what is under it. [onOpens] is when the ground starts to go.
 */
@Composable
fun AppIconLaunchSplash(
    icon: AppIcon,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    onOpens: () -> Unit = {},
    iconSize: Dp = 116.dp,
) {
    val strings = SheafTheme.strings
    val exit = remember { Animatable(0f) }
    val labelAlpha = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }

    var plays by remember { mutableStateOf(false) }

    LaunchedEffect(icon) {
        awaitSteadyFrames()
        plays = true
        launch { ring.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing)) }
        launch { labelAlpha.animateTo(1f, tween(durationMillis = 120)) }
        // On the frames' clock, as the movement it waits for.
        Animatable(0f).animateTo(1f, tween(LaunchHold, easing = LinearEasing))
        onOpens()
        exit.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
        onFinished()
    }

    val primary = MaterialTheme.colorScheme.primary

    // What moves is read as it is drawn, so the reveal composes once and leaves the frames to the app opening under it.
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (1f - exit.value).coerceIn(0f, 1f) }
            .background(SheafTheme.extras.ground)
            .semantics { contentDescription = strings.appName },
        contentAlignment = Alignment.Center,
    ) {
        // Subtle expanding ambient halo behind the launching icon
        Canvas(Modifier.size(iconSize * 2.4f)) {
            val r = ring.value
            drawCircle(
                color = primary.copy(alpha = 0.16f * (1f - r) * labelAlpha.value),
                radius = size.minDimension * (0.22f + 0.28f * r),
                style = Stroke(width = 3.dp.toPx() * (1f - r * 0.4f)),
            )
        }
        // The icon is in the middle, wherever its name goes.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.graphicsLayer {
                val zoomOut = 1f + 0.16f * exit.value
                scaleX = zoomOut
                scaleY = zoomOut
            },
        ) {
            AnimatedAppIcon(
                icon = icon,
                modifier = Modifier.size(iconSize).graphicsLayer { alpha = labelAlpha.value },
                mask = AppIconMask.Squircle,
                shape = RoundedCornerShape(28),
                play = plays,
                still = 0f,
            )
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.offset(y = iconSize / 2 + 30.dp).graphicsLayer { alpha = labelAlpha.value * (1f - exit.value) },
            )
        }
    }
}

/** How long the icon's own movement has to itself before the ground opens. */
private const val LaunchHold = 270

/** Until two frames in a row came on time: an app's first ones are slow, and a movement would jump over them. */
private suspend fun awaitSteadyFrames() {
    val began = withFrameNanos { it }
    var last = began
    var steady = 0
    while (steady < 2 && last - began < STEADY_WITHIN_NANOS) {
        val now = withFrameNanos { it }
        steady = if (now - last < ON_TIME_NANOS) steady + 1 else 0
        last = now
    }
}

private const val ON_TIME_NANOS = 25_000_000L
private const val STEADY_WITHIN_NANOS = 150_000_000L
