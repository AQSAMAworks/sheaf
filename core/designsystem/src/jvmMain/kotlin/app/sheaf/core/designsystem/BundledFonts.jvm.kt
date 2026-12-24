// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.LatinFont

actual val mixesFonts: Boolean = false

internal actual fun platformFamily(arabic: ArabicFont?, latin: LatinFont?): FontFamily {
    val file = arabic?.file ?: latin!!.file
    val upright = listOf(Font("$FONT_FOLDER/${file}_regular.ttf", FontWeight.Normal), Font("$FONT_FOLDER/${file}_bold.ttf", FontWeight.Bold))
    // No Arabic font has an italic; the system slants the letters.
    return FontFamily(if (arabic == null) upright + Font("$FONT_FOLDER/${file}_italic.ttf", FontWeight.Normal, FontStyle.Italic) else upright)
}
