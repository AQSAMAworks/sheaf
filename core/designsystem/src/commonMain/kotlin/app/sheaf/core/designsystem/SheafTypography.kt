// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The Material 3 type scale on the system font. Arabic gets its own tuning: no letter spacing (it breaks the
 * joins between letters) and about a fifth more line height for the marks above and below the line.
 */
fun sheafMaterialTypography(arabic: Boolean): Typography {
    val base = Typography()
    if (!arabic) return base
    fun TextStyle.arabic() = copy(letterSpacing = 0.sp, lineHeight = lineHeight.scaled(1.2f))
    return base.copy(
        displayLarge = base.displayLarge.arabic(),
        displayMedium = base.displayMedium.arabic(),
        displaySmall = base.displaySmall.arabic(),
        headlineLarge = base.headlineLarge.arabic(),
        headlineMedium = base.headlineMedium.arabic(),
        headlineSmall = base.headlineSmall.arabic(),
        titleLarge = base.titleLarge.arabic(),
        titleMedium = base.titleMedium.arabic(),
        titleSmall = base.titleSmall.arabic(),
        bodyLarge = base.bodyLarge.arabic(),
        bodyMedium = base.bodyMedium.arabic(),
        bodySmall = base.bodySmall.arabic(),
        labelLarge = base.labelLarge.arabic(),
        labelMedium = base.labelMedium.arabic(),
        labelSmall = base.labelSmall.arabic(),
    )
}

private fun TextUnit.scaled(by: Float): TextUnit = if (this == TextUnit.Unspecified) this else (value * by).sp

/**
 * The older names of Sheaf's text styles, mapped onto the Material scale. New code reads
 * `MaterialTheme.typography`.
 */
@Immutable
data class SheafTypography(
    val title: TextStyle,
    val section: TextStyle,
    val noteTitle: TextStyle,
    val heading1: TextStyle,
    val heading2: TextStyle,
    val heading3: TextStyle,
    val body: TextStyle,
    val itemTitle: TextStyle,
    val preview: TextStyle,
    val label: TextStyle,
    val control: TextStyle,
    val code: TextStyle,
)

fun Typography.toSheafTypography(): SheafTypography = SheafTypography(
    title = headlineMedium,
    section = titleMedium,
    noteTitle = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    heading1 = titleLarge.copy(fontWeight = FontWeight.Bold),
    heading2 = titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    heading3 = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    body = bodyLarge,
    itemTitle = titleMedium,
    preview = bodyMedium,
    label = labelMedium,
    control = bodyLarge,
    code = bodyMedium.copy(fontFamily = FontFamily.Monospace),
)
