// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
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

/** What the app takes up; a tap looks again. */
@Composable
internal fun SpaceRow(title: String, figures: AppFigures) {
    val s = SheafTheme.strings
    var looked by remember { mutableIntStateOf(0) }
    val space by produceState<AppSpace?>(null, looked) { value = figures.space?.invoke() }
    ActionRow(Icons.Outlined.Storage, title, space?.let { s.spaceParts(it.notes, it.media, it.cache) + "\n" + s.memoryUsed(it.memory, it.memoryMost) } ?: "…") { looked++ }
}

/** A piece of work a tap starts: what it does, then [busy] while it runs, then what came of it, given how many milliseconds it took. */
@Composable
internal fun <T : Any> WorkRow(icon: ImageVector, title: String, hint: String?, busy: String?, work: (suspend () -> T)?, outcome: (T, Long) -> String) {
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    ActionRow(icon, title, if (working) busy else said ?: hint) {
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
    ActionRow(Icons.Outlined.ContentCopy, title, if (copied > 0) s.copied else hint) {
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
