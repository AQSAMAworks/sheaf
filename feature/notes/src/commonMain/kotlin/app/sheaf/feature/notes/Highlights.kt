// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/** [text] with each range in [ranges] (UTF-16, as `start until end`) marked; parts past the end are cut off. */
internal fun highlighted(text: String, ranges: List<IntRange>, mark: Color, ink: Color = Color.Unspecified): AnnotatedString = buildAnnotatedString {
    append(text)
    for (range in ranges) {
        val start = range.first.coerceIn(0, text.length)
        val end = (range.last + 1).coerceIn(start, text.length)
        if (start < end) addStyle(SpanStyle(background = mark, color = ink, fontWeight = FontWeight.SemiBold), start, end)
    }
}
