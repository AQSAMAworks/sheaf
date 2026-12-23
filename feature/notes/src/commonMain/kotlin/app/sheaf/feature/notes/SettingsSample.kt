// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.sizeSpec
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.PaperStyle

/** A small note in the look being chosen: every setting of the page shows on it the moment it changes. */
@Composable
internal fun LookSample(settings: AppSettings, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val scale = settings.textSize.scale
    val body = type.bodyLarge.sampled(scale, settings.font)
    val line = with(LocalDensity.current) { body.lineHeight.toDp() }
    Surface(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = strings.samplePage },
        shape = MaterialTheme.shapes.large,
        color = SheafTheme.extras.paper,
        contentColor = colors.onSurface,
        // On true black the page and the ground are one colour, and an edge tells them apart.
        border = if (SheafTheme.extras.paper == SheafTheme.extras.ground) BorderStroke(1.dp, colors.outlineVariant) else null,
    ) {
        Column(Modifier.paper(settings.paper, line).animateContentSize(sizeSpec()).padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(strings.sampleTitle, style = type.titleLarge.sampled(scale, settings.font).copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (settings.showNoteDate) Text(strings.sampleDate, style = type.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
            Text(strings.textSample, style = body, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.CheckBox, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Text(strings.sampleTodo, style = body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun TextStyle.sampled(scale: Float, font: NoteFont): TextStyle = copy(
    fontSize = if (fontSize.isSpecified) fontSize * scale else fontSize,
    lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight,
    fontFamily = font.family,
)

/** The system's typeface for this choice. */
internal val NoteFont.family: FontFamily
    get() = when (this) {
        NoteFont.Default -> FontFamily.Default
        NoteFont.Serif -> FontFamily.Serif
        NoteFont.Mono -> FontFamily.Monospace
        NoteFont.Hand -> FontFamily.Cursive
    }

/** The ruled lines or the grid of [style], [step] apart. */
@Composable
internal fun Modifier.paper(style: PaperStyle, step: Dp): Modifier {
    if (style == PaperStyle.Plain) return this
    val ink: Color = SheafTheme.extras.paperLine
    return drawBehind {
        val gap = step.toPx()
        val stroke = 1.dp.toPx()
        var y = gap
        while (y < size.height) {
            drawLine(ink, Offset(0f, y), Offset(size.width, y), stroke)
            y += gap
        }
        if (style == PaperStyle.Grid) {
            var x = gap
            while (x < size.width) {
                drawLine(ink, Offset(x, 0f), Offset(x, size.height), stroke)
                x += gap
            }
        }
    }
}
