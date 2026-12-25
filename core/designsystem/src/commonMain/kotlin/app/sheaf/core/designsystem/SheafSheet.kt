// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import app.sheaf.core.designsystem.motion.SheetMotionScheme

/**
 * A sheet that rises from the foot of the screen: Material's, and a pane of glass over the whole window where there is
 * glass. What is in it stays the same either way.
 *
 * A [tall] one has more to show than half the screen holds: it stops half-way first, with the page in view over it, and
 * goes on up to the top as it is pulled or as what is in it is scrolled. Any other is as high as what it holds.
 *
 * It waits for the keyboard to go down. Raised over it, a sheet stands on the keyboard and drops as that leaves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheafSheet(
    onDismissRequest: () -> Unit,
    tall: Boolean = false,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = !tall),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!keyboardAway()) return
    val motion = MaterialTheme.motionScheme
    MaterialTheme(motionScheme = remember(motion) { SheetMotionScheme(motion) }) {
        RisingSheet(onDismissRequest, tall, sheetState, sheetMaxWidth, containerColor, scrimColor) {
            // What is on the sheet moves like everything else.
            MaterialTheme(motionScheme = motion) { content() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RisingSheet(
    onDismissRequest: () -> Unit,
    tall: Boolean,
    sheetState: SheetState,
    sheetMaxWidth: Dp,
    containerColor: Color,
    scrimColor: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    val window = LocalGlassWindow.current
    val height = if (tall) Modifier.fillMaxHeight(TALL) else Modifier
    if (!glassChosen || window == null) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            sheetMaxWidth = sheetMaxWidth,
            containerColor = containerColor,
            scrimColor = scrimColor,
            content = { Column(height, content = content) },
        )
        return
    }
    val insets = BottomSheetDefaults.modalWindowInsets
    KeepGlassRecording(window)
    val shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        scrimColor = scrimColor,
        // The glass has to lie under the handle too, so both are drawn in the content.
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        CompositionLocalProvider(LocalGlassScene provides null) {
            Column(height.fillMaxWidth().glass(shape, containerColor, GlassDepth.Sheet, scene = window).windowInsetsPadding(insets)) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).semantics {
                        dismiss {
                            onDismissRequest()
                            true
                        }
                    },
                ) { BottomSheetDefaults.DragHandle() }
                content()
            }
        }
    }
}

/** How much of the screen a tall sheet takes at most: a strip of the page stays in sight over it. */
private const val TALL = 0.94f

/** Sends the keyboard away as something is about to rise in its place, and says once it has gone. */
@Composable
private fun keyboardAway(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    var away by remember { mutableStateOf(Snapshot.withoutReadObservation { ime.getBottom(density) } == 0) }
    LaunchedEffect(Unit) {
        if (away) return@LaunchedEffect
        keyboard?.hide()
        withTimeoutOrNull(KEYBOARD_LEAVES_MS) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
        away = true
    }
    return away
}

/** The longest a sheet waits for the keyboard: one that stays anyway mustn't keep it from opening. */
private const val KEYBOARD_LEAVES_MS = 350L
