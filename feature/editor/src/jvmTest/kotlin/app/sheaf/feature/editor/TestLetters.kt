// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Measures text outside of a screen. Compose has its text only once a screen was shown in the process, so one is. */
@OptIn(ExperimentalTestApi::class)
internal val TestLetters: TextMeasurer by lazy {
    var measurer: TextMeasurer? = null
    runDesktopComposeUiTest(10, 10) { setContent { measurer = TextMeasurer(LocalFontFamilyResolver.current, Density(1f), LayoutDirection.Ltr, 0) } }
    measurer!!
}
