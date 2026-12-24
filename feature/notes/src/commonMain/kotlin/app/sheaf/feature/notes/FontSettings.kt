// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SelectedInk
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.bundledFamily
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateDpAsState
import app.sheaf.core.designsystem.motion.pop
import app.sheaf.core.designsystem.motion.spring
import app.sheaf.core.designsystem.motion.squish
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.LatinFont
import androidx.compose.material3.ExperimentalMaterial3Api

/** One font to pick; without a [family] it is the system's. */
internal class FontChoice<T>(val value: T?, val name: String, val family: FontFamily?)

internal fun arabicFontChoices(system: String): List<FontChoice<ArabicFont>> =
    listOf(FontChoice<ArabicFont>(null, system, null)) + ArabicFont.entries.map { FontChoice(it, it.title, bundledFamily(it, null)) }

internal fun latinFontChoices(system: String): List<FontChoice<LatinFont>> =
    listOf(FontChoice<LatinFont>(null, system, null)) + LatinFont.entries.map { FontChoice(it, it.title, bundledFamily(null, it)) }

/** What each font is shown writing. In the font's own letters whatever the app's language, so in neither catalog. */
internal const val ARABIC_SAMPLE = "ما كُتب قَرّ، وما حُفظ فَرّ ١٢٣"
internal const val LATIN_SAMPLE = "Write it down 123"

/**
 * The font for one kind of letter: its name, written in it, and a sheet with all of them. A pick shows at once and the
 * sheet stays, so several can be tried one after the other.
 */
@Composable
internal fun <T> FontRow(icon: ImageVector, title: String, hint: String?, choices: List<FontChoice<T>>, current: T?, sample: String, rightToLeft: Boolean, onPick: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val now = choices.firstOrNull { it.value == current } ?: choices.first()
    SettingRow(
        icon,
        title,
        supporting = {
            Column {
                Text(now.name)
                if (hint != null) Text(hint)
            }
        },
        trailing = { Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = { open = true },
    )
    if (open) FontSheet(title, choices, now.value, sample, rightToLeft, onPick) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> FontSheet(title: String, choices: List<FontChoice<T>>, current: T?, sample: String, rightToLeft: Boolean, onPick: (T?) -> Unit, onDismiss: () -> Unit) {
    SheafSheet(onDismissRequest = onDismiss, tall = true) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp).semantics { heading() })
        val list = rememberLazyListState(initialFirstVisibleItemIndex = (choices.indexOfFirst { it.value == current } - 1).coerceAtLeast(0))
        LazyColumn(
            Modifier.fillMaxSize().selectableGroup(),
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(choices, key = { i, _ -> i }) { _, choice -> FontCard(choice, choice.value == current, sample, rightToLeft) { onPick(choice.value) } }
        }
    }
}

@Composable
private fun <T> FontCard(choice: FontChoice<T>, chosen: Boolean, sample: String, rightToLeft: Boolean, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (chosen) colors.secondaryContainer else SheafTheme.extras.listContainer, label = "font")
    val corner by animateDpAsState(if (chosen) 28.dp else 16.dp, spring(0.6f, Spring.StiffnessMediumLow), label = "font corner")
    SelectedInk(chosen) {
        Row(
            Modifier
                .fillMaxWidth()
                .squish()
                .clip(RoundedCornerShape(corner))
                .background(fill)
                .selectable(chosen, role = Role.RadioButton, onClick = onPick)
                .heightIn(min = 84.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(choice.name, style = MaterialTheme.typography.labelLarge, color = if (chosen) colors.onSecondaryContainer else colors.onSurfaceVariant)
                // The sample runs the way its letters do, and starts where the name does.
                CompositionLocalProvider(LocalLayoutDirection provides if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                    Text(
                        sample,
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = choice.family,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                    )
                }
            }
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = if (chosen) colors.primary else colors.primary.copy(alpha = 0f), modifier = Modifier.pop(chosen, most = 1.3f).size(24.dp))
        }
    }
}
