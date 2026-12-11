// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * A short type scale. Notes are read more than they are scanned, so body text is generous (16sp,
 * 1.6 line height) and UI chrome is small and quiet. One family everywhere; weight does the work.
 */
@Immutable
data class SheafTypography(
    /** Screen title: "All notes". Large, under the top bar. */
    val title: TextStyle,
    /** A group heading in a list: "Today", "Folders". */
    val section: TextStyle,
    /** A note's own title inside the editor. */
    val noteTitle: TextStyle,
    val heading1: TextStyle,
    val heading2: TextStyle,
    val heading3: TextStyle,
    /** Note body text in the editor. */
    val body: TextStyle,
    /** Row and card titles. */
    val itemTitle: TextStyle,
    /** Previews and subtitles. */
    val preview: TextStyle,
    /** Section labels, timestamps, counts. */
    val label: TextStyle,
    /** Pills and buttons. */
    val control: TextStyle,
    val code: TextStyle,
)

fun sheafTypography(family: FontFamily = FontFamily.Default): SheafTypography = SheafTypography(
    title = TextStyle(fontFamily = family, fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em),
    section = TextStyle(fontFamily = family, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    noteTitle = TextStyle(fontFamily = family, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    heading1 = TextStyle(fontFamily = family, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    heading2 = TextStyle(fontFamily = family, fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
    heading3 = TextStyle(fontFamily = family, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    body = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 25.6.sp),
    itemTitle = TextStyle(fontFamily = family, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    preview = TextStyle(fontFamily = family, fontSize = 14.sp, lineHeight = 20.sp),
    label = TextStyle(fontFamily = family, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    control = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 22.sp),
    code = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 21.sp),
)
