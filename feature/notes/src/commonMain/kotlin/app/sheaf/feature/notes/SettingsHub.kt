// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.GlassSurface
import app.sheaf.core.designsystem.SelectedInk
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.systemWeekStart
import app.sheaf.core.model.AppSettings
import app.sheaf.core.designsystem.motion.squish
import androidx.compose.material.icons.outlined.DeveloperMode
import app.sheaf.core.service.FeedbackKind
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.AssistChip
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.sheaf.core.designsystem.AppIconArtwork
import app.sheaf.core.designsystem.FolderColor
import app.sheaf.core.designsystem.FolderTones
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.family
import app.sheaf.core.designsystem.folderTones

/** The rows of the hub, group by group, under what is seen of the app: what is done every day, the notes themselves, and the rest. */
private val HubCards: List<Pair<(SheafStrings) -> String, List<SettingsPage>>> = listOf(
    SheafStrings::hubEveryday to listOf(SettingsPage.Notes, SettingsPage.Lists, SettingsPage.Time),
    SheafStrings::hubData to listOf(SettingsPage.Saving, SettingsPage.Privacy, SettingsPage.Sync, SettingsPage.Files),
    SheafStrings::hubMore to listOf(SettingsPage.Feedback, SettingsPage.Experiments, SettingsPage.Developer, SettingsPage.About),
)

/** Offered where a search found nothing. */
private val OftenLookedFor = listOf(Setting.Theme, Setting.TextSize, Setting.Language, Setting.AppLock, Setting.AutoBackup, Setting.DockParts)

internal val SettingsPage.icon: ImageVector
    get() = when (this) {
        SettingsPage.Appearance -> Icons.Outlined.Palette
        SettingsPage.Text -> Icons.Outlined.TextFields
        SettingsPage.Icon -> Icons.Outlined.Apps
        SettingsPage.Sidebar -> Icons.Outlined.ViewAgenda
        SettingsPage.Notes -> Icons.Outlined.EditNote
        SettingsPage.Lists -> Icons.Outlined.ViewStream
        SettingsPage.Time -> Icons.Outlined.Language
        SettingsPage.Sync -> Icons.Outlined.Sync
        SettingsPage.Saving -> Icons.Outlined.Inventory2
        SettingsPage.Files -> Icons.Outlined.FolderOpen
        SettingsPage.Privacy -> Icons.Outlined.Shield
        SettingsPage.Experiments -> Icons.Outlined.Science
        SettingsPage.Developer -> Icons.Outlined.DeveloperMode
        SettingsPage.Feedback -> Icons.AutoMirrored.Outlined.HelpOutline
        SettingsPage.About -> Icons.Outlined.Info
    }

/** The colour a page goes by, on its row and over it: one for each group of the hub, so that it says where a page belongs. */
internal val SettingsPage.tones: FolderTones
    @Composable get() {
        val scheme = MaterialTheme.colorScheme
        return remember(scheme, this) { scheme.folderTones(hue) }
    }

private val SettingsPage.hue: FolderColor
    get() = when (this) {
        SettingsPage.Appearance, SettingsPage.Text, SettingsPage.Icon, SettingsPage.Sidebar -> FolderColor.Violet
        SettingsPage.Notes, SettingsPage.Lists, SettingsPage.Time -> FolderColor.Tangerine
        SettingsPage.Sync, SettingsPage.Saving, SettingsPage.Files, SettingsPage.Privacy -> FolderColor.Green
        SettingsPage.Experiments, SettingsPage.Developer, SettingsPage.Feedback, SettingsPage.About -> FolderColor.Sky
    }

private val LookPages = listOf(SettingsPage.Appearance, SettingsPage.Text, SettingsPage.Icon, SettingsPage.Sidebar)

/**
 * The pages about how the app looks, as they look now: the theme and its colours, a letter on the paper of the notes, the
 * icon and the bottom bar. Two by two; where large text leaves too little room beside each other they are rows like the rest.
 */
@Composable
private fun LookTiles(settings: AppSettings, summary: (SettingsPage) -> String?, current: SettingsPage?, onOpen: (SettingsPage) -> Unit) {
    val strings = SheafTheme.strings
    BoxWithConstraints(Modifier.padding(top = 12.dp)) {
        if (maxWidth < 280.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                LookPages.forEachIndexed { i, page ->
                    HubRow(i, LookPages.size, page.icon, page.title(strings), summary(page), tones = page.tones, selected = page == current) { onOpen(page) }
                }
            }
            return@BoxWithConstraints
        }
        Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
            LookPages.chunked(2).forEach { pair ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                    pair.forEach { page -> LookTile(page, settings, summary(page), page == current, Modifier.weight(1f).fillMaxHeight()) { onOpen(page) } }
                }
            }
        }
    }
}

private val TileGap = 10.dp

@Composable
private fun LookTile(page: SettingsPage, settings: AppSettings, said: String?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = segmentCorners(0, 1)
    SelectedInk(selected) {
        val colors = MaterialTheme.colorScheme
        Column(
            modifier
                .squish()
                .clip(shape)
                .background(if (selected) colors.secondaryContainer else paneColors().containerColor)
                .selectable(selected, role = Role.Button, onClick = onClick)
                .paneRim(0, 1)
                .padding(8.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(52.dp).clip(MaterialTheme.shapes.large).background(SheafTheme.extras.ground).border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), MaterialTheme.shapes.large).clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) { TilePicture(page, settings) }
            Text(page.title(SheafTheme.strings), style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp))
            val words = if (page == SettingsPage.Sidebar) SheafTheme.strings.placesInBar(settings.dock.shown.size) else said
            if (words != null) Text(words, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 2.dp))
        }
    }
}

@Composable
private fun TilePicture(page: SettingsPage, settings: AppSettings) {
    val colors = MaterialTheme.colorScheme
    when (page) {
        SettingsPage.Appearance -> ThemePicture(settings.theme, settings.pureBlack)
        SettingsPage.Text -> Box(Modifier.fillMaxSize().background(SheafTheme.extras.paper).paper(settings.paper, 14.dp), contentAlignment = Alignment.Center) {
            val style = MaterialTheme.typography.displaySmall
            Text(
                if (SheafTheme.strings.rightToLeft) "أبجد" else "Aa",
                style = style.copy(fontSize = style.fontSize * settings.textSize.scale.coerceIn(0.85f, 1.15f) / LocalDensity.current.fontScale, fontFamily = settings.font.family ?: style.fontFamily),
                color = colors.primary,
                maxLines = 1,
            )
        }
        SettingsPage.Icon -> AppIconArtwork(settings.appIcon, Modifier.size(40.dp))
        else -> BoxWithConstraints(contentAlignment = Alignment.Center) {
            // Drawn small as over the notes, and larger where there is room; a full bar is drawn to fit.
            val wide = 36.dp + 22.dp * settings.dock.shown.size
            DockSample(settings.dock, Modifier.wrapContentSize(unbounded = true).scale(((maxWidth - 12.dp) / wide).coerceAtMost(1.25f)), small = true)
        }
    }
}

/** The first page of the settings: a search over every one of them, how the app looks, and a row for each page with its present state. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SettingsHub(
    query: String,
    onQuery: (String) -> Unit,
    offer: SettingsOffer,
    settings: AppSettings,
    actions: SettingsActions,
    summary: (SettingsPage) -> String?,
    current: SettingsPage?,
    /** Pages with something in them that could do with the person's attention. */
    wanting: Set<SettingsPage>,
    scroll: ScrollState,
    onBack: (() -> Unit)?,
    attention: @Composable () -> Unit,
    onHit: (SettingHit) -> Unit,
) {
    val strings = SheafTheme.strings
    val hits = remember(query, strings, offer) { searchSettings(query, strings, offer) }
    BarredPage(
        strings.settings,
        onBack,
        position = scroll,
        above = {
            GlassSurface(CircleShape, SheafTheme.extras.searchBar, Modifier.fillMaxWidth(), elevation = 0.dp) {
                SearchBarDefaults.InputField(
                    query = query,
                    onQueryChange = onQuery,
                    onSearch = { hits.firstOrNull()?.let(onHit) },
                    expanded = false,
                    onExpandedChange = {},
                    placeholder = { Text(strings.searchSettings, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    // Large text on a small phone needs the room for the hint while there is nothing to clear.
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, contentDescription = strings.clear) }
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        when {
            query.isBlank() -> {
                attention()
                LookTiles(settings, summary, current) { onHit(SettingHit(it, null)) }
                HubCards.map { (name, pages) -> name(strings) to pages.filter(offer::has) }.filter { it.second.isNotEmpty() }.forEach { (name, card) ->
                    GroupTitle(name)
                    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                        card.forEachIndexed { i, page ->
                            HubRow(
                                i,
                                card.size,
                                page.icon,
                                page.title(strings),
                                summary(page),
                                tones = page.tones,
                                selected = page == current,
                                trailing = if (page in wanting) ({ WantsDot() }) else null,
                            ) { onHit(SettingHit(page, null)) }
                        }
                    }
                }
            }
            hits.isEmpty() -> Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(strings.noSettingFound(query.trim()), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(
                    strings.noSettingFoundHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    OftenLookedFor.filter(offer::has).forEach { setting -> AssistChip(onClick = { onHit(SettingHit(setting.page, setting)) }, label = { Text(setting.title(strings)) }) }
                }
            }
            else -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                hits.forEachIndexed { i, hit -> HitRow(i, hits.size, hit, settings, actions, summary) { onHit(hit) } }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HubRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    supporting: String?,
    tones: FolderTones? = null,
    selected: Boolean = false,
    /** It could do with the person's attention. */
    wants: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    SelectedInk(selected) {
        SegmentedListItem(
            selected = selected,
            onClick = onClick,
            shapes = paneShapes(index, count),
            colors = paneColors(),
            modifier = Modifier.squish().paneRim(index, count),
            leadingContent = {
                val colors = MaterialTheme.colorScheme
                Surface(
                    Modifier.size(40.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) colors.primary else if (wants) colors.tertiaryContainer else tones?.container ?: colors.secondaryContainer,
                    contentColor = if (selected) colors.onPrimary else if (wants) colors.onTertiaryContainer else tones?.onContainer ?: colors.onSecondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp)) }
                }
            },
            // Large text needs a line more to say the same.
            supportingContent = supporting?.let { { Text(it, maxLines = if (LocalDensity.current.fontScale > LARGE_TEXT) 3 else 2, overflow = TextOverflow.Ellipsis) } },
            trailingContent = trailing,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** A small mark at the end of a row whose words say what it is about. */
@Composable
private fun WantsDot() = Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape))

/**
 * One answer of the search: where it is and what it is set to now. What is only on or off is changed here, and what
 * starts something (it asks before doing anything) starts here; the rest opens its page.
 */
@Composable
private fun HitRow(index: Int, count: Int, hit: SettingHit, settings: AppSettings, actions: SettingsActions, summary: (SettingsPage) -> String?, onOpen: () -> Unit) {
    val strings = SheafTheme.strings
    val setting = hit.setting ?: return HubRow(index, count, hit.page.icon, hit.page.title(strings), summary(hit.page), tones = hit.page.tones, onClick = onOpen)
    val title = setting.title(strings)
    val onOff = setting.onOff
    val rests = setting.rests(settings, strings)
    HubRow(
        index,
        count,
        hit.page.icon,
        title,
        listOfNotNull(hit.page.title(strings), setting.value(settings, strings, systemWeekStart(), actions.folderName), rests).joinToString(" · "),
        tones = hit.page.tones,
        trailing = onOff?.let {
            {
                Switch(
                    checked = it.isOn(settings),
                    enabled = rests == null,
                    onCheckedChange = { on -> actions.onChange { now -> it.turn(now, on) } },
                    modifier = Modifier.semantics { contentDescription = title },
                )
            }
        },
        onClick = when (setting) {
            Setting.BackUp -> actions.onBackUp
            Setting.Restore -> actions.onRestore
            Setting.Import -> actions.onImport
            Setting.Export -> actions.onExport
            Setting.TestSmoothness -> actions.onTestSmoothness
            Setting.ImportZip -> actions.onRestore
            Setting.ImportKeep -> actions.onImportKeep
            Setting.Learn -> actions.onLearn
            Setting.WriteFeedback -> actions.onWrite?.let { write -> { write(null, null) } }
            Setting.SendThanks -> actions.onWrite?.let { write -> { write(FeedbackKind.Thanks, null) } }
            else -> null
        } ?: onOpen,
    )
}
