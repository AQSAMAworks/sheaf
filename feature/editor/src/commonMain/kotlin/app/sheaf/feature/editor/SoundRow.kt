// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.clock
import app.sheaf.core.designsystem.motion.PACE
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.tween
import app.sheaf.core.designsystem.tick
import app.sheaf.core.designsystem.toggle
import app.sheaf.core.model.Block
import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What plays a note's recordings; null where nothing can. */
internal val LocalSoundPlayer = staticCompositionLocalOf<SoundPlayer?> { null }

/** A recording in the note: played, scrubbed and named in place. */
@Composable
internal fun SoundRow(block: Block, kind: BlockKind.Audio, controller: EditorController, attachmentPath: suspend (String) -> String?, arrived: Int, readOnly: Boolean, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val player = LocalSoundPlayer.current
    val path by produceState<String?>(null, kind.attachment, arrived) { value = attachmentPath(kind.attachment).orEmpty() }
    val key = "${block.id.value}/${kind.attachment}"
    val playing = player?.now?.collectAsState()?.value?.takeIf { it.key == key }
    // Where the finger holds it, or where it has got to.
    var at by remember(key) { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(playing != null, playing?.playing) {
        if (playing == null) at = 0
        if (player == null || playing == null) return@LaunchedEffect
        at = player.positionMs().coerceAtMost(kind.durationMs)
        while (playing.playing) {
            // Not with every frame: over a few minutes most of them wouldn't move it by a pixel, and the screen would have to
            // be drawn at full speed for as long as it plays.
            delay((kind.durationMs / PLAYED_STEPS).coerceIn(16L, 100L))
            at = player.positionMs().coerceAtMost(kind.durationMs)
        }
    }
    fun part() = held ?: if (kind.durationMs > 0) (at.toFloat() / kind.durationMs).coerceIn(0f, 1f) else 0f
    fun start(from: Long) {
        scope.launch {
            val file = attachmentPath(kind.attachment) ?: return@launch
            player?.play(key, file, from)
        }
    }
    // Moves it there, or starts it from there when it isn't loaded. What is loaded changes while the finger's own work, begun
    // once, goes on, so it asks for this each time.
    val goTo by rememberUpdatedState { ms: Long -> if (playing == null) start(ms) else player.seek(ms) }
    val missing = path?.isEmpty() == true
    val shape = MaterialTheme.shapes.large
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(shape)
            .background(SheafTheme.extras.paperCard)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(start = 12.dp, end = 14.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledIconButton(
                enabled = player != null && !missing,
                onClick = {
                    haptics.tick()
                    when {
                        playing == null || playing.failed -> start(0)
                        playing.playing -> player.pause()
                        else -> player.resume()
                    }
                },
                modifier = Modifier.size(48.dp),
            ) {
                val on = playing?.playing == true
                Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (on) strings.pausePlaying else strings.play)
            }
            // Time runs from the left on every recorder there is, in Arabic too.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Canvas(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .semantics {
                            contentDescription = strings.recording
                            stateDescription = strings.playedOf(clock((part() * kind.durationMs).toLong()), clock(kind.durationMs))
                            progressBarRangeInfo = ProgressBarRangeInfo(part(), 0f..1f)
                            setProgress { to ->
                                goTo((to.coerceIn(0f, 1f) * kind.durationMs).toLong())
                                true
                            }
                        }
                        .then(
                            if (player == null || missing) Modifier else Modifier.scrubbed(
                                haptics,
                                onHold = { held = it },
                                onLetGo = { to ->
                                    held = null
                                    at = (to * kind.durationMs).toLong()
                                    goTo(at)
                                },
                            ),
                        ),
                ) {
                    drawLevels(kind.levels, size, colors.primary, 3.dp.toPx(), part(), colors.outlineVariant)
                }
            }
        }
        // As tall with the speed in it as without, so the note doesn't move when a recording starts.
        Row(Modifier.heightIn(min = SpeedHeight), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NameField(block, controller, strings.recording, MaterialTheme.typography.titleSmall, readOnly, Modifier.weight(1f).padding(start = 4.dp))
            if (playing != null && !playing.failed) {
                SpeedChip(playing.speed) {
                    haptics.tick()
                    player.setSpeed(PlayingSpeeds[(PlayingSpeeds.indexOf(playing.speed) + 1) % PlayingSpeeds.size])
                }
            }
            // Only this follows the playing, not the whole row.
            SoundClock({ if (playing == null && held == null) null else (part() * kind.durationMs).toLong() }, kind.durationMs)
        }
        if (missing || playing?.failed == true) {
            Text(
                if (missing) strings.recordingMissing else strings.recordingUnplayable,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun SoundClock(at: () -> Long?, length: Long) {
    val current by rememberUpdatedState(at)
    // Changes once a second, however often the place does.
    val words by remember(length) { derivedStateOf { "\u2066" + (current()?.let { "${clock(it)} / ${clock(length)}" } ?: clock(length)) + "\u2069" } }
    Text(
        words,
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SpeedChip(speed: Float, onClick: () -> Unit) {
    val name = "\u2066${if (speed % 1f == 0f) speed.toInt() else speed}×\u2069"
    val label = SheafTheme.strings.playingSpeed(name)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides SpeedHeight) {
        Surface(
            onClick = onClick,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.semantics { contentDescription = label },
        ) { Text(name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
    }
}

private val SpeedHeight = 44.dp

/** In how many steps a recording is played along its row, about a pixel each. */
private const val PLAYED_STEPS = 1_000

/** Takes a tap or a sideways drag along the sound; an upright one still scrolls the note. */
private fun Modifier.scrubbed(haptics: HapticFeedback, onHold: (Float) -> Unit, onLetGo: (Float) -> Unit): Modifier = this then Modifier.pointerInput(Unit) {
    awaitEachGesture {
        fun part(x: Float) = (x / size.width).coerceIn(0f, 1f)
        val down = awaitFirstDown()
        var to = part(down.position.x)
        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
        if (drag == null) {
            // Not a drag along it: a tap if the finger is up where it was, a scroll if someone else has taken it.
            val up = currentEvent.changes.firstOrNull { it.id == down.id }
            if (up != null && !up.pressed && !up.isConsumed) {
                haptics.tick()
                onLetGo(to)
            }
            return@awaitEachGesture
        }
        to = part(drag.position.x)
        onHold(to)
        val whole = horizontalDrag(drag.id) {
            to = part(it.position.x)
            onHold(to)
            it.consume()
        }
        if (whole) haptics.tick()
        onLetGo(to)
    }
}

/**
 * The recording being made, over the toolbar so the note can still be written in: how long it is, how loud it is just
 * now, and what ends it.
 */
@Composable
internal fun RecordingBar(recorder: VoiceRecorder, onFinish: () -> Unit, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val live by recorder.now.collectAsState()
    // Stays as it was while it fades away.
    var last by remember { mutableStateOf(RecordingNow(0, false, emptyList())) }
    live?.let { last = it }
    var asking by remember { mutableStateOf(false) }
    AnimatedVisibility(live != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        GlassSurface(
            shape = MaterialTheme.shapes.extraLarge as CornerBasedShape,
            solid = colors.surfaceContainerHigh,
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Said as it begins, pauses and goes on; how long it is so far, only when asked.
                RecordDot(
                    last.paused,
                    Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = if (last.paused) strings.recordingPaused else strings.recording
                    },
                )
                Text(clock(last.elapsedMs), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                val ink = if (last.paused) colors.outline else colors.error
                Canvas(Modifier.weight(1f).height(32.dp)) {
                    val thick = 3.dp.toPx()
                    val step = thick * 1.9f
                    // The newest is always at the far end, and the sound runs away from it.
                    val fits = ((size.width + step - thick) / step).toInt()
                    last.recent.takeLast(fits).asReversed().forEachIndexed { i, level ->
                        val tall = maxOf(thick, size.height * level)
                        val x = size.width - thick - i * step
                        drawRoundRect(ink, androidx.compose.ui.geometry.Offset(x, (size.height - tall) / 2), androidx.compose.ui.geometry.Size(thick, tall), androidx.compose.ui.geometry.CornerRadius(thick / 2), alpha = (1f - i.toFloat() / fits).coerceIn(.15f, 1f))
                    }
                }
                ToolButton(Icons.Rounded.DeleteOutline, strings.discardRecording) {
                    // A few seconds are said again sooner than a question is read.
                    if (last.elapsedMs < 5_000) recorder.discard() else asking = true
                }
                ToolButton(if (last.paused) Icons.Rounded.FiberManualRecord else Icons.Rounded.Pause, if (last.paused) strings.resumeRecording else strings.pauseRecording) {
                    haptics.toggle(last.paused)
                    if (last.paused) recorder.resume() else recorder.pause()
                }
                FilledIconButton(onClick = onFinish, modifier = Modifier.size(44.dp)) { Icon(Icons.Rounded.Check, contentDescription = strings.finishRecording) }
            }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(strings.discardRecordingQuestion) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    recorder.discard()
                }) { Text(strings.discard) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(strings.cancel) } },
        )
    }
}

/** The red light of a recorder: it breathes while it listens. The system stills it where animations are off. */
@Composable
private fun RecordDot(paused: Boolean, modifier: Modifier) {
    val breath = if (paused) {
        null
    } else {
        // It breathes, for as long as the recording goes on: nobody waits for it, so it keeps its own time.
        rememberInfiniteTransition().animateFloat(1f, .35f, infiniteRepeatable(tween((900 * PACE).toInt(), easing = LinearEasing), RepeatMode.Reverse))
    }
    val color = if (paused) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error
    Canvas(modifier.size(10.dp).graphicsLayer { alpha = breath?.value ?: 1f }) { drawCircle(color) }
}
