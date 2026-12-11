// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.SheafTheme
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The time now in milliseconds, refreshed every minute so "5 min" moves on by itself. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun rememberNow(): State<Long> = produceState(Clock.System.now().toEpochMilliseconds()) {
    while (true) {
        delay(60_000)
        value = Clock.System.now().toEpochMilliseconds()
    }
}

/** A screen title with an optional back button before it and an action after it. */
@Composable
internal fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    count: String? = null,
    action: @Composable (() -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack != null) 8.dp else SheafDimens.screenPadding, end = 12.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconAction(Lucide.ChevronLeft, strings.back, onBack, mirrorInRtl = true)
        Text(title, style = SheafTheme.typography.title, color = colors.ink, maxLines = 1)
        if (count != null) {
            Text(count, style = SheafTheme.typography.preview, color = colors.inkMuted, modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.weight(1f))
        action?.invoke()
    }
}

/** A 44 dp round icon button. */
@Composable
internal fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, mirrorInRtl: Boolean = false) {
    val mirrored = mirrorInRtl && LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier
            .size(SheafDimens.minTouch)
            .clip(SheafTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = SheafTheme.colors.inkSecondary,
            modifier = Modifier.size(22.dp).graphicsLayer { if (mirrored) scaleX = -1f },
        )
    }
}

/** A text button in the accent colour, at least 44 dp tall. */
@Composable
internal fun TextAction(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = SheafTheme.colors
    Box(
        Modifier
            .height(SheafDimens.minTouch)
            .clip(SheafTheme.shapes.pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = SheafTheme.typography.control, color = if (enabled) colors.accentText else colors.inkMuted)
    }
}

@Composable
internal fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(SheafDimens.hairline).background(SheafTheme.colors.divider))
}

/** A short line shown where a list would be. */
@Composable
internal fun EmptyMessage(text: String) {
    Text(
        text,
        style = SheafTheme.typography.preview,
        color = SheafTheme.colors.inkMuted,
        modifier = Modifier.padding(horizontal = SheafDimens.screenPadding, vertical = 12.dp),
    )
}
