// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily as SystemFamily
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.LatinFont

actual val mixesFonts: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

internal actual fun platformFamily(arabic: ArabicFont?, latin: LatinFont?): FontFamily {
    // Latin first: an Arabic font has Latin letters of its own, which would win.
    val files = listOfNotNull(latin?.file, arabic?.file).let { if (mixesFonts) it else listOf(arabic?.file ?: latin!!.file) }
    fun font(cut: String, weight: FontWeight, style: FontStyle = FontStyle.Normal) =
        BundledFont(files.map { "$FONT_FOLDER/${it}_$cut.ttf" }, weight, style)
    val upright = listOf(font("regular", FontWeight.Normal), font("bold", FontWeight.Bold))
    if (latin == null || files.first() != latin.file) return FontFamily(upright)
    // Only the Latin font has an italic; the Arabic letters beside it stay upright, as Arabic does.
    val italic = listOf("$FONT_FOLDER/${latin.file}_italic.ttf") + files.drop(1).map { "$FONT_FOLDER/${it}_regular.ttf" }
    return FontFamily(upright + BundledFont(italic, FontWeight.Normal, FontStyle.Italic))
}

/** One cut out of the app's own files, the first that has a letter giving it. Two of the same files are the same font, so each is loaded once. */
private data class BundledFont(val files: List<String>, override val weight: FontWeight, override val style: FontStyle) :
    AndroidFont(FontLoadingStrategy.Blocking, Loader, FontVariation.Settings())

private object Loader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
        val files = (font as BundledFont).files
        // A file that can't be read leaves the text to the system's font, rather than ending the app.
        return runCatching {
            if (files.size > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) mixed(context, files) else Typeface.createFromAsset(context.assets, files.first())
        }.getOrNull()
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? = loadBlocking(context, font)

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun mixed(context: Context, files: List<String>): Typeface {
        val families = files.map { SystemFamily.Builder(Font.Builder(context.assets, it).build()).build() }
        return Typeface.CustomFallbackBuilder(families.first()).apply { families.drop(1).forEach(::addCustomFallback) }.setSystemFallback("sans-serif").build()
    }
}
