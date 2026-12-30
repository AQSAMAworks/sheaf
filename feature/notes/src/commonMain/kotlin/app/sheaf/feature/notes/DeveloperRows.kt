// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.frames.AppFigures
import app.sheaf.core.designsystem.frames.AppSpace
import app.sheaf.core.designsystem.frames.LocalFrameWatch
import app.sheaf.core.model.AppSettings
import kotlin.math.roundToInt
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the app takes up, as a bar of its parts and each by name; a tap looks again. With [memory] what it holds in memory too. */
@Composable
internal fun SpaceRow(title: String, figures: AppFigures, memory: Boolean) {
    val s = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    var looked by remember { mutableIntStateOf(0) }
    val space by produceState<AppSpace?>(null, looked) { value = figures.space?.invoke() }
    val parts = space?.let { listOf(it.notes, it.media, it.cache) }
    val inks = listOf(colors.primary, colors.tertiary, colors.outline)
    WideRow(title, value = parts?.let { s.spaceOf(it.sum()) } ?: "…", onClick = { looked++ }) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp).height(12.dp).clip(CircleShape).background(colors.surfaceContainerHighest), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            // A part too small to see still gets a sliver, so that every name under the bar has its colour in it.
            val all = parts?.sum()?.takeIf { it > 0 } ?: return@Row
            parts.forEachIndexed { i, bytes -> if (bytes > 0) Box(Modifier.weight((bytes.toFloat() / all).coerceAtLeast(0.03f)).fillMaxHeight().background(inks[i])) }
        }
        parts?.forEachIndexed { i, bytes ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(inks[i], CircleShape))
                Text(s.spaceKinds[i], style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                Text(s.spaceOf(bytes), style = MaterialTheme.typography.bodyMedium)
            }
        }
        space?.takeIf { memory }?.let { Text(s.memoryUsed(it.memory, it.memoryMost), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
    }
}

/** Clears what can be made again, and says how much of it there is before and what went after. */
@Composable
internal fun ClearRow(title: String, hint: String?, figures: AppFigures) {
    val s = SheafTheme.strings
    var cleared by remember { mutableIntStateOf(0) }
    val cache by produceState<Long?>(null, cleared) { value = figures.space?.invoke()?.cache }
    WorkRow(title, hint, hint, figures.clearCache, value = cache?.let(s::spaceOf)) { freed, _ ->
        cleared++
        s.cacheCleared(freed)
    }
}

/** A piece of work a tap starts: what it does, then [busy] while it runs, then what came of it, given how many milliseconds it took. */
@Composable
internal fun <T : Any> WorkRow(title: String, hint: String?, busy: String?, work: (suspend () -> T)?, value: String? = null, outcome: (T, Long) -> String) {
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    ActionRow(title, if (working) busy else said ?: hint, value = value) {
        if (work == null || working) return@ActionRow
        working = true
        scope.launch {
            try {
                val began = TimeSource.Monotonic.markNow()
                val result = work()
                said = outcome(result, began.elapsedNow().inWholeMilliseconds)
            } finally {
                working = false
            }
        }
    }
}

/** Copies what someone looking into a problem asks first: the device, its display, how the app opened, and its settings. */
@Composable
internal fun CopyDetailsRow(title: String, hint: String?, settings: AppSettings, actions: SettingsActions) {
    val s = SheafTheme.strings
    val scope = rememberCoroutineScope()
    val source = LocalFrameWatch.current?.source
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableIntStateOf(0) }
    if (copied > 0) {
        LaunchedEffect(copied) {
            delay(COPIED_MS)
            copied = 0
        }
    }
    ActionRow(title, if (copied > 0) s.copied else hint) {
        scope.launch {
            val display = source?.let { listOf("display" to "${it.rate.toInt()} Hz now, up to ${it.fastest.toInt()} Hz") }.orEmpty()
            clipboard.setText(AnnotatedString(appDetails(actions.version, source?.device.orEmpty() + display, actions.figures, settings)))
            copied++
        }
    }
}

/** What became of the last hold, and how it went until then. */
internal fun holdSaid(report: HoldReport, s: SheafStrings): String =
    s.holdEnds[report.end.ordinal] + "\n" + s.holdFigures(report.afterMs, report.moved.roundToInt()) + if (report.early) " · " + s.holdEarly else ""

/** The same words in every language, since they are for whoever looks into it. Nothing here comes from a note, and nothing says where its files are kept. */
internal suspend fun appDetails(version: String, device: List<Pair<String, String>>, figures: AppFigures, settings: AppSettings): String {
    val lines = buildList {
        addAll(device)
        figures.opening()?.let { add("opened" to "first screen ${it.screen} ms, notes ${it.notes} ms") }
        figures.space?.invoke()?.let { add("space" to "notes ${it.notes / KB} KB, media ${it.media / KB} KB, cache ${it.cache / KB} KB, memory ${it.memory / KB} of ${it.memoryMost / KB} KB") }
        LastHold.report?.let { add("last hold" to "${it.end.name} after ${it.afterMs} ms${if (it.early) " (early)" else ""}, moved ${it.moved.roundToInt()} dp") }
        add("theme" to listOf(settings.theme.name, if (settings.dynamicColor) "wallpaper" else settings.accent.name, if (settings.pureBlack) "black" else "").filter { it.isNotEmpty() }.joinToString(", "))
        add("text" to listOf(settings.font.name, settings.arabicFont?.name ?: "system", settings.latinFont?.name ?: "system", settings.textSize.name).joinToString(", "))
        add("list" to listOf(settings.defaultView.name, settings.sort.name).joinToString(", "))
        add("bar" to settings.dock.toString())
        add("experiments" to settings.experiments.joinToString(", ") { it.name }.ifEmpty { "none" })
        add("glass" to settings.glass.name)
        add("motion" to settings.motionPace.name)
        add("lighter effects" to onOff(settings.lighterEffects))
        add("full display speed" to onOff(settings.fullRate))
        add("sync" to settings.sync.provider.name)
        add("backups" to settings.backups.every.name)
    }
    return "Sheaf ${version.ifBlank { "(development)" }}\n" + lines.joinToString("\n") { (name, value) -> "$name: $value" }
}

private fun onOff(on: Boolean) = if (on) "on" else "off"

private const val KB = 1024
private const val COPIED_MS = 1_600L
