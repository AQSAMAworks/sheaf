// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.frames.FramePlace
import app.sheaf.core.designsystem.frames.FrameRun
import app.sheaf.core.designsystem.frames.FrameStats
import app.sheaf.core.designsystem.frames.FrameVerdict
import app.sheaf.core.designsystem.frames.LocalFrameWatch
import app.sheaf.core.designsystem.frames.report
import app.sheaf.core.designsystem.frames.verdict
import app.sheaf.core.designsystem.motion.squish
import kotlinx.coroutines.delay
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlin.time.Clock

/** What the last test of smoothness found, in words first and then place by place, with a report to hand on. */
@Composable
internal fun SmoothnessResults(version: String, onShare: ((title: String, text: String) -> Unit)?) {
    val watch = LocalFrameWatch.current ?: return
    val run = watch.runs.firstOrNull() ?: return
    val s = SheafTheme.strings
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(run) {
        // A test that has just ended comes back to this page, for what it found.
        if (Clock.System.now().toEpochMilliseconds() - run.at > JUST_NOW_MS) return@LaunchedEffect
        delay(ARRIVES_MS)
        view.bringIntoView()
    }
    GroupTitle(s.lastTest)
    Column(
        Modifier.bringIntoViewRequester(view).fillMaxWidth().clip(MaterialTheme.shapes.large).background(SheafTheme.extras.listContainer).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Verdict(run)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { run.places.forEach { (place, stats) -> PlaceLine(place, stats, run.fastest) } }
        watch.runs.getOrNull(1)?.let { before ->
            Text(s.testBefore(before.all.rate.whole(), before.all.latePercent()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ReportButtons(run, version, watch.source.device, onShare)
    }
}

@Composable
private fun Verdict(run: FrameRun) {
    val s = SheafTheme.strings
    val verdict = run.all.verdict(run.fastest)
    val words = when (verdict) {
        FrameVerdict.Smooth -> s.movesSmoothly to s.movesSmoothlyHint
        FrameVerdict.HeldBack -> s.movesHeldBack to s.movesHeldBackHint
        FrameVerdict.Uneven -> s.movesUnevenly to s.movesUnevenlyHint
        FrameVerdict.Unknown -> s.movedTooLittle to s.movedTooLittleHint
    }
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (verdict != FrameVerdict.Unknown) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${run.all.rate.coerceAtMost(run.fastest).whole()}", style = MaterialTheme.typography.displayMedium, color = verdictInk(verdict), modifier = Modifier.alignByBaseline())
                Text(s.ofFrames(run.fastest.whole()), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.alignByBaseline())
            }
        }
        Text(words.first, style = MaterialTheme.typography.titleMedium)
        Text(
            listOfNotNull(words.second, run.all.cause?.takeIf { verdict == FrameVerdict.Uneven }?.let(s::causeOf)).joinToString(" "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One place: its name, its frames a second as a bar of what the display can show, and how many came late. */
@Composable
private fun PlaceLine(place: FramePlace, stats: FrameStats, fastest: Float) {
    val s = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.framePlace(place), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${stats.rate.coerceAtMost(fastest).whole()}", style = MaterialTheme.typography.titleSmall)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth((stats.rate / fastest).coerceIn(0.02f, 1f)).fillMaxHeight().background(verdictInk(stats.verdict(fastest)), CircleShape))
        }
        Text(
            s.listed(listOf(s.framesLate(stats.latePercent()), s.slowestFrame(stats.worst.whole()))),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportButtons(run: FrameRun, version: String, device: List<Pair<String, String>>, onShare: ((title: String, text: String) -> Unit)?) {
    val s = SheafTheme.strings
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember(run) { mutableStateOf(false) }
    if (copied) {
        LaunchedEffect(Unit) {
            delay(COPIED_MS)
            copied = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    clipboard.setText(AnnotatedString(run.report(version, device)))
                    copied = true
                },
                modifier = Modifier.squish(),
            ) { Text(if (copied) s.copied else s.copyReport) }
            if (onShare != null) OutlinedButton(onClick = { onShare(s.pageSmoothness, run.report(version, device)) }, modifier = Modifier.squish()) { Text(s.shareReport) }
        }
        Text(s.reportHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val JUST_NOW_MS = 3_000L
private const val ARRIVES_MS = 350L
private const val COPIED_MS = 1_600L

@Composable
private fun verdictInk(verdict: FrameVerdict): Color = when (verdict) {
    FrameVerdict.Smooth -> MaterialTheme.colorScheme.primary
    FrameVerdict.HeldBack -> MaterialTheme.colorScheme.tertiary
    FrameVerdict.Uneven -> MaterialTheme.colorScheme.error
    FrameVerdict.Unknown -> MaterialTheme.colorScheme.outline
}

private fun Float.whole(): Int = (this + 0.5f).toInt()

private fun FrameStats.latePercent(): Int = (lateShare * 100).whole()

/** Only here to time CI on a change of code; the next commit takes it out. */
internal val timingProbe = "a"
