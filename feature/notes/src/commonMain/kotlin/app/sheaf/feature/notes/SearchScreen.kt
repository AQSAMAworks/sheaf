// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafDimens
import app.sheaf.core.designsystem.Elapsed
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.SearchHit
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay

/**
 * Search as you type. The field sits at the bottom, in reach of the thumb and above the keyboard; matches are
 * marked in titles and snippets, and Arabic matches ignore diacritics and letter variants (the engine folds them).
 */
@Composable
fun SearchScreen(notes: NoteRepository, onOpen: (NoteId) -> Unit, onCancel: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var settled by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query.isNotBlank()) delay(150) // wait for a pause in typing
        settled = query
    }
    val hits by remember(settled) { notes.search(settled) }.collectAsState(initial = emptyList())
    val now by rememberNow()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.statusBars)) {
        val heading = when {
            settled.isBlank() -> strings.search
            else -> strings.results(hits.size, settled.trim())
        }
        Text(
            heading,
            style = SheafTheme.typography.itemTitle,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = SheafDimens.screenPadding, vertical = 16.dp),
        )
        Box(Modifier.weight(1f)) {
            if (settled.isBlank()) {
                EmptyMessage(strings.searchHint)
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = SheafDimens.screenPadding, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(hits, key = { it.id.value }) { hit -> HitCard(hit, now) { onOpen(hit.id) } }
                }
            }
        }
        SearchBar(query, onQuery = { query = it }, focus = focus, onCancel = onCancel)
    }
}

@Composable
private fun HitCard(hit: SearchHit, now: Long, onClick: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val type = SheafTheme.typography
    val shape = SheafTheme.shapes.card
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(SheafDimens.hairline, colors.border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                highlighted(hit.title.ifBlank { strings.untitled }, hit.titleHighlights, colors.mark),
                style = type.itemTitle,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                strings.ago(Elapsed.between(hit.updatedAt, now)),
                style = type.label,
                color = colors.inkMuted,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (hit.snippet.isNotBlank()) {
            Text(
                highlighted(hit.snippet, hit.snippetHighlights, colors.mark),
                style = type.preview,
                color = colors.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, focus: FocusRequester, onCancel: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = SheafTheme.colors
    val shapes = SheafTheme.shapes
    Column(Modifier.fillMaxWidth().background(colors.background).imePadding()) {
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .height(SheafDimens.dockControl)
                    .clip(shapes.pill)
                    .background(colors.surface)
                    .border(1.5.dp, colors.accent, shapes.pill)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Lucide.Search, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                val style = SheafTheme.typography.control.copy(color = colors.ink)
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {}),
                    modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = strings.search },
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) Text(strings.searchYourNotes, style = style.copy(color = colors.inkMuted))
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(SheafDimens.minTouch)
                            .clip(shapes.pill)
                            .clickable(role = Role.Button) { onQuery("") }
                            .semantics { contentDescription = strings.clear },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(shapes.pill).background(colors.surfaceRaised),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Lucide.X, contentDescription = null, tint = colors.inkSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            TextAction(strings.cancel, onCancel)
        }
    }
}
