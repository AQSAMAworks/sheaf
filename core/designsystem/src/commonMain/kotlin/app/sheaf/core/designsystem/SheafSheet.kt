// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A sheet that rises from the foot of the screen: Material's, and a pane of glass over the whole window where there is
 * glass. What is in it stays the same either way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheafSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    val window = LocalGlassWindow.current
    if (!glassChosen || window == null) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            sheetMaxWidth = sheetMaxWidth,
            containerColor = containerColor,
            scrimColor = scrimColor,
            content = content,
        )
        return
    }
    val insets = BottomSheetDefaults.modalWindowInsets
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
            Column(Modifier.fillMaxWidth().glass(shape, containerColor, GlassDepth.Sheet, scene = window).windowInsetsPadding(insets)) {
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
