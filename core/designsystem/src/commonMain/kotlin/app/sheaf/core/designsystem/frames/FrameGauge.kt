// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem.frames

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * A pill that floats over the app: frames a second, the slowest of the last frames in milliseconds, and a line for each
 * of them, tall and in the error colour when it came late. A finger carries it anywhere. It says nothing while nothing
 * moves, and is no news to a screen reader.
 */
@Composable
fun FrameGauge(watch: FrameWatch, modifier: Modifier = Modifier) {
    DisposableEffect(watch) {
        val stop = watch.listen()
        onDispose { stop() }
    }
    LaunchedEffect(watch) {
        while (true) {
            delay(PUBLISH_MS)
            watch.publish()
        }
    }
    val colors = MaterialTheme.colorScheme
    var room by remember { mutableStateOf(IntSize.Zero) }
    var own by remember { mutableStateOf(IntSize.Zero) }
    var moved by remember { mutableStateOf(Offset.Zero) }
    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp).onSizeChanged { room = it }) {
        Row(
            Modifier
                .align(AbsoluteAlignment.TopLeft)
                .absoluteOffset {
                    // Starts in the middle of the top edge.
                    IntOffset(
                        ((room.width - own.width) / 2 + moved.x).roundToInt().coerceIn(0, (room.width - own.width).coerceAtLeast(0)),
                        moved.y.roundToInt().coerceIn(0, (room.height - own.height).coerceAtLeast(0)),
                    )
                }
                .onSizeChanged { own = it }
                .pointerInput(Unit) {
                    detectDragGestures { change, by ->
                        change.consume()
                        val half = ((room.width - own.width) / 2f).coerceAtLeast(0f)
                        moved = Offset((moved.x + by.x).coerceIn(-half, half), (moved.y + by.y).coerceIn(0f, (room.height - own.height).toFloat().coerceAtLeast(0f)))
                    }
                }
                .background(colors.inverseSurface.copy(alpha = 0.9f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val live = watch.live
            Text("${live.rate}", style = MaterialTheme.typography.titleMedium, color = colors.inverseOnSurface, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 30.dp))
            val fine = colors.inversePrimary
            val late = colors.errorContainer
            Box(
                Modifier.size(96.dp, 22.dp).drawBehind {
                    val step = size.width / GAUGE_MARKS
                    val inTime = size.height * 0.5f
                    watch.live.recent.takeLast(GAUGE_MARKS).forEachIndexed { i, mark ->
                        val tall = (mark.share * inTime).coerceIn(2f, size.height)
                        drawRoundRect(if (mark.late) late else fine, Offset(i * step, size.height - tall), Size(step * 0.7f, tall), CornerRadius(step * 0.35f))
                    }
                    // What a frame may take: a line that comes up to here is on time.
                    drawRect(colors.inverseOnSurface.copy(alpha = 0.35f), Offset(0f, size.height - inTime), Size(size.width, 1f))
                },
            )
            Text("${live.worst} ms", style = MaterialTheme.typography.labelMedium, color = colors.inverseOnSurface.copy(alpha = 0.8f), textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 38.dp))
        }
    }
}

private const val PUBLISH_MS = 250L
private const val GAUGE_MARKS = 32
