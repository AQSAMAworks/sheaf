// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassDepth
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SheafTheme

/** The result of the sum just typed, by its "=": a tap, Tab or Enter writes it. */
@Composable
internal fun rememberSumChip(controller: EditorController, sum: SumResult): CaretMenu = remember(controller, sum) {
    CaretMenu(sum.at, count = 1, single = true, choose = { controller.applySum() }, dismiss = controller::dismissSum) {
        SumChip(sum.text, onTake = controller::applySum)
    }
}

@Composable
private fun SumChip(result: String, onTake: () -> Unit) {
    val spoken = SheafTheme.strings.insertResult(result)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr
    GlassSurface(
        MaterialTheme.shapes.large,
        MaterialTheme.colorScheme.secondaryContainer,
        Modifier.semantics {
            contentDescription = spoken
            liveRegion = LiveRegionMode.Polite
        },
        depth = GlassDepth.Button,
        ink = MaterialTheme.colorScheme.onSecondaryContainer,
        colored = true,
        onClick = onTake,
    ) {
        Box(Modifier.sizeIn(minWidth = 64.dp, minHeight = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(
                // The "=" reads the way the line does; the number keeps its own order inside it.
                "= \u2066$result\u2069",
                style = MaterialTheme.typography.titleMedium.copy(textDirection = direction),
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}
