// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import app.sheaf.core.model.BlockKind

/**
 * The editor's type, taken from the Material type scale and scaled by the text size setting. Every style reads
 * its direction from its own text, so an English line in an Arabic note (or the reverse) lays out correctly.
 */
@Immutable
internal class EditorType(
    val title: TextStyle,
    val body: TextStyle,
    val heading1: TextStyle,
    val heading2: TextStyle,
    val heading3: TextStyle,
    val code: TextStyle,
) {
    fun styleFor(kind: BlockKind): TextStyle = when (kind) {
        is BlockKind.Heading -> when (kind.level) {
            1 -> heading1
            2 -> heading2
            else -> heading3
        }
        is BlockKind.Code -> code
        else -> body
    }

    /** Headings get room above them, so a note's sections read as sections. */
    fun spaceAbove(kind: BlockKind): Dp = when (kind) {
        is BlockKind.Heading -> if (kind.level == 1) 16.dp else 12.dp
        else -> 4.dp
    }
}

/** Scales a type token by [factor], keeping its line height in proportion. */
private fun TextStyle.resized(factor: Float, weight: FontWeight? = fontWeight): TextStyle = copy(
    fontSize = if (fontSize.isSpecified) fontSize * factor else fontSize,
    lineHeight = if (lineHeight.isSpecified) lineHeight * factor else lineHeight,
    fontWeight = weight,
    textDirection = TextDirection.Content,
)

@Composable
internal fun rememberEditorType(scale: Float, family: FontFamily? = null): EditorType {
    val type = MaterialTheme.typography
    // Sizes follow the theme's tokens (which may give Arabic taller lines), times the text size setting.
    return remember(type, scale, family) {
        fun TextStyle.sized(factor: Float, weight: FontWeight? = fontWeight) = resized(factor, weight).let { if (family == null) it else it.copy(fontFamily = family) }
        EditorType(
            title = type.headlineMedium.sized(scale, FontWeight.SemiBold),
            body = type.bodyLarge.sized(scale),
            heading1 = type.headlineSmall.sized(scale, FontWeight.SemiBold),
            heading2 = type.titleLarge.sized(scale * 20f / 22f, FontWeight.SemiBold),
            heading3 = type.titleMedium.sized(scale * 17f / 16f, FontWeight.SemiBold),
            // Code reads left to right in any language, as code does.
            code = type.bodyMedium.sized(scale).copy(
                fontFamily = FontFamily.Monospace,
                textDirection = TextDirection.Ltr,
                textAlign = TextAlign.Left,
            ),
        )
    }
}
