// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.motion.expandVertically
import app.sheaf.core.designsystem.motion.fadeIn
import app.sheaf.core.designsystem.motion.fadeOut
import app.sheaf.core.designsystem.motion.shrinkVertically
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import app.sheaf.core.sync.ConnectResult
import app.sheaf.core.sync.SkippedFiles
import app.sheaf.core.sync.SyncControls
import app.sheaf.core.sync.SyncProblem
import app.sheaf.core.sync.SyncState
import kotlinx.coroutines.launch

/** What the sync page shows: how sync goes, the places to choose from, or a server's address and sign-in, or its encryption. */
enum class SyncStep { Status, Choose, WebDav, Protect }

/**
 * Everything about sync on one page: choosing a place and signing in while it is off; then how it goes, when it runs by
 * itself, and the way out. [onBack] leaves the page (null shows no back button at its first step), and [systemBack]
 * lets the system's Back go through its steps too. [start] is where it opens, for the capture harness.
 */
@Composable
fun SyncPage(
    controls: SyncControls,
    settings: SyncSettings,
    onChange: ((SyncSettings) -> SyncSettings) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    systemBack: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
    start: SyncStep? = null,
) {
    val strings = SheafTheme.strings
    val on = settings.provider != SyncProvider.None
    var step by rememberSaveable { mutableStateOf(start ?: if (on) SyncStep.Status else SyncStep.Choose) }
    // Connected or disconnected meanwhile, here or by a sign-in that came back late.
    LaunchedEffect(settings.provider, settings.webDavUrl, settings.webDavUser, settings.folder, settings.driveAccount, settings.encrypted) {
        if (start == null) step = if (on) SyncStep.Status else SyncStep.Choose
    }
    val scope = rememberCoroutineScope()
    var waiting by remember { mutableStateOf<SyncProvider?>(null) }
    var failure by remember { mutableStateOf<ConnectResult.Failed?>(null) }
    fun connect(to: SyncProvider, how: suspend () -> ConnectResult) {
        failure = null
        waiting = to
        scope.launch {
            val result = how()
            waiting = null
            failure = result as? ConnectResult.Failed
            // The same place again changes no setting, so nothing above would bring the state back.
            if (result == ConnectResult.Connected) step = SyncStep.Status
        }
    }

    val stepBack: (() -> Unit)? = when {
        step == SyncStep.WebDav -> ({ failure = null; controls.cancelConnecting(); step = SyncStep.Choose })
        (step == SyncStep.Choose || step == SyncStep.Protect) && on -> ({ failure = null; controls.cancelConnecting(); step = SyncStep.Status })
        else -> null
    }
    val back = stepBack ?: onBack
    systemBack(back != null) { back?.invoke() }

    BarredPage(when (step) { SyncStep.WebDav -> strings.syncWebDav; SyncStep.Protect -> strings.syncProtect; else -> strings.sync }, back, modifier, icon = SettingsPage.Sync.icon) {
        when (step) {
            SyncStep.Status -> Status(
                controls,
                settings,
                onChange,
                onSignIn = {
                    when (settings.provider) {
                        SyncProvider.WebDav -> step = SyncStep.WebDav
                        SyncProvider.GoogleDrive -> connect(SyncProvider.GoogleDrive, controls::connectDrive)
                        SyncProvider.Folder -> connect(SyncProvider.Folder, controls::connectFolder)
                        SyncProvider.None -> Unit
                    }
                },
                onChangePlace = { step = SyncStep.Choose },
                onProtect = { failure = null; step = SyncStep.Protect },
                onDisconnect = { scope.launch { controls.disconnect() } },
            )
            SyncStep.Choose -> Choose(
                controls,
                onWebDav = { failure = null; step = SyncStep.WebDav },
                onDrive = { connect(SyncProvider.GoogleDrive, controls::connectDrive) },
                onFolder = { connect(SyncProvider.Folder, controls::connectFolder) },
            )
            SyncStep.Protect -> ProtectForm(controls, settings.encrypted, busy = waiting != null, onDone = { password -> connect(settings.provider) { controls.protect(password) } })
            SyncStep.WebDav -> WebDavForm(
                settings,
                busy = waiting == SyncProvider.WebDav,
                onConnect = { address, user, password -> connect(SyncProvider.WebDav) { controls.connectWebDav(address, user, password) } },
            )
        }
        if (waiting == SyncProvider.GoogleDrive && step != SyncStep.Protect) {
            Notice(Icons.Outlined.Cloud, strings.syncWaitingForBrowser, null, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) {
                TextButton(onClick = controls::cancelConnecting, modifier = Modifier.align(Alignment.End)) { Text(strings.cancel) }
            }
        }
        AnimatedVisibility(failure != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            // Kept while it leaves.
            val shown = remember { failure } ?: return@AnimatedVisibility
            val text = strings.explain(shown.problem, shown.host)
            // It opens below the button, where the keyboard may have left no room to see it.
            val view = remember { BringIntoViewRequester() }
            LaunchedEffect(transition.currentState) { if (transition.currentState == EnterExitState.Visible) view.bringIntoView() }
            Box(Modifier.bringIntoViewRequester(view).padding(bottom = 16.dp)) {
                Notice(Icons.Outlined.ErrorOutline, text.title, text.advice, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
private fun Choose(controls: SyncControls, onWebDav: () -> Unit, onDrive: () -> Unit, onFolder: () -> Unit) {
    val strings = SheafTheme.strings
    Column(Modifier.padding(horizontal = 12.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(strings.syncIntroTitle, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(strings.syncIntro, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Title(strings.syncWhere)
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        PageRow(0, 3, Icons.Outlined.Dns, strings.syncWebDav, strings.syncWebDavHint, onClick = onWebDav)
        PageRow(1, 3, Icons.Outlined.Cloud, strings.syncDrive, if (controls.driveAvailable) strings.syncDriveHint else strings.syncDriveNotSetUp, enabled = controls.driveAvailable, onClick = onDrive)
        PageRow(2, 3, Icons.Outlined.Folder, strings.syncFolder, strings.syncFolderHint, onClick = onFolder)
    }
    Text(
        strings.syncMerges,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp),
    )
}

@Composable
private fun WebDavForm(settings: SyncSettings, busy: Boolean, onConnect: (address: String, user: String, password: String) -> Unit) {
    val strings = SheafTheme.strings
    var address by rememberSaveable { mutableStateOf(settings.webDavUrl) }
    var user by rememberSaveable { mutableStateOf(settings.webDavUser) }
    // Not saved with the screen: the system writes that to disk.
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val ready = address.isNotBlank() && password.isNotEmpty() && !busy
    val go = { if (ready) onConnect(address, user, password) }
    // Addresses and passwords read from left to right in either language.
    val latin = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr)
    val field = Modifier.fillMaxWidth()
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.replace("\n", "") },
            modifier = field,
            enabled = !busy,
            singleLine = true,
            textStyle = latin,
            label = { Text(strings.syncServerAddress) },
            placeholder = { Text(strings.syncServerAddressExample) },
            supportingText = { Text(strings.syncServerAddressHint) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            value = user,
            onValueChange = { user = it.replace("\n", "") },
            modifier = field.semantics { contentType = ContentType.Username },
            enabled = !busy,
            singleLine = true,
            textStyle = latin,
            label = { Text(strings.syncUser) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it.replace("\n", "") },
            modifier = field.semantics { contentType = ContentType.Password },
            enabled = !busy,
            singleLine = true,
            textStyle = latin,
            label = { Text(strings.syncPassword) },
            supportingText = { Text(strings.syncPasswordHint) },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = if (visible) strings.syncHidePassword else strings.syncShowPassword)
                }
            },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { go() }),
        )
        Button(onClick = go, enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            if (busy) {
                CircularProgressIndicator(Modifier.padding(end = 12.dp).size(18.dp), strokeWidth = 2.dp)
                Text(strings.syncConnecting)
            } else {
                Text(strings.syncConnect)
            }
        }
        Text(strings.syncMerges, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

/** Turning encryption on, joining a place that has it, or giving it another password: which one the place decides. */
@Composable
private fun ProtectForm(controls: SyncControls, encrypted: Boolean, busy: Boolean, onDone: (String) -> Unit) {
    val strings = SheafTheme.strings
    val state by controls.state.collectAsState()
    val joining = (state as? SyncState.Failed)?.problem == SyncProblem.KeyNeeded
    // Not saved with the screen: the system writes that to disk.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val long = password.trim().length >= 10
    val ready = !busy && if (joining) password.isNotBlank() else long && password == again
    val go = { if (ready) onDone(password) }
    val latin = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr)

    @Composable
    fun Field(value: String, onChange: (String) -> Unit, label: String, last: Boolean, wrong: String?) = OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.replace("\n", "")) },
        modifier = Modifier.fillMaxWidth().semantics { contentType = if (joining) ContentType.Password else ContentType.NewPassword },
        enabled = !busy,
        singleLine = true,
        textStyle = latin,
        label = { Text(label) },
        isError = wrong != null && value.isNotEmpty(),
        supportingText = wrong?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = if (visible) strings.syncHidePassword else strings.syncShowPassword)
            }
        },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = if (last) ImeAction.Go else ImeAction.Next),
        keyboardActions = KeyboardActions(onGo = { go() }),
    )
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (joining) strings.syncUnlockTitle else if (encrypted) strings.syncProtectChange else strings.syncProtectTitle,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                if (joining) strings.syncUnlockBody else if (encrypted) strings.syncNewPasswordBody else strings.syncProtectBody,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Field(password, { password = it }, strings.syncProtectPassword, last = joining, wrong = strings.syncProtectShort.takeIf { !joining && !long })
        if (!joining) {
            Field(again, { again = it }, strings.syncProtectAgain, last = true, wrong = strings.syncProtectDiffers.takeIf { again.isNotEmpty() && again != password })
            TextButton(onClick = { password = controls.suggestPassword(); again = password; visible = true }, enabled = !busy) { Text(strings.syncProtectSuggest) }
            Notice(Icons.Outlined.Key, strings.syncProtectLost, null, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        }
        Button(onClick = go, enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            if (busy) {
                CircularProgressIndicator(Modifier.padding(end = 12.dp).size(18.dp), strokeWidth = 2.dp)
                Text(strings.syncProtecting)
            } else {
                Text(if (joining) strings.syncUnlock else if (encrypted) strings.syncProtectChange else strings.syncProtectDo)
            }
        }
    }
}

@Composable
private fun Status(
    controls: SyncControls,
    settings: SyncSettings,
    onChange: ((SyncSettings) -> SyncSettings) -> Unit,
    onSignIn: () -> Unit,
    onChangePlace: () -> Unit,
    onProtect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val strings = SheafTheme.strings
    val state by controls.state.collectAsState()
    var leaving by rememberSaveable { mutableStateOf(false) }
    StatusCard(state, controls, onSignIn, onProtect)

    val options = listOfNotNull<@Composable (Int, Int) -> Unit>(
        { i, n -> PageSwitch(i, n, Icons.Outlined.Sync, strings.syncAutomatic, strings.syncAutomaticHint, settings.automatic) { v -> onChange { it.copy(automatic = v) } } },
        // A folder on this device costs no data.
        if (!controls.knowsMetered || settings.provider == SyncProvider.Folder) {
            null
        } else {
            { i, n ->
                PageSwitch(i, n, Icons.Outlined.Wifi, strings.syncUnmetered, strings.syncUnmeteredHint, settings.unmeteredOnly, enabled = settings.automatic) { v ->
                    onChange { it.copy(unmeteredOnly = v) }
                }
            }
        },
    )
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        options.forEachIndexed { i, option -> option(i, options.size) }
    }

    Title(strings.syncWhere)
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        when (settings.provider) {
            SyncProvider.WebDav -> PageRow(0, 4, Icons.Outlined.Dns, serverName(settings.webDavUrl), settings.webDavUser.ifEmpty { null }?.let(strings::syncSignedInAs))
            SyncProvider.GoogleDrive -> PageRow(0, 4, Icons.Outlined.Cloud, strings.syncDrive, settings.driveAccount?.let(strings::syncSignedInAs))
            SyncProvider.Folder -> PageRow(0, 4, Icons.Outlined.Folder, strings.syncFolder, settings.folder?.let { "\u2066${controls.folderName(it)}\u2069" })
            SyncProvider.None -> Unit
        }
        PageRow(1, 4, Icons.Outlined.Lock, strings.syncProtect, if (settings.encrypted) strings.syncProtectOn else strings.syncProtectOff, onClick = onProtect)
        PageRow(2, 4, Icons.Outlined.SwapHoriz, strings.syncChangePlace, null, onClick = onChangePlace)
        PageRow(3, 4, Icons.Outlined.LinkOff, strings.syncDisconnect, null, onClick = { leaving = true })
    }

    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(strings.syncDisconnectTitle) },
            text = { Text(strings.syncDisconnectBody) },
            confirmButton = {
                TextButton(onClick = {
                    leaving = false
                    onDisconnect()
                }) { Text(strings.syncDisconnect) }
            },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text(strings.cancel) } },
        )
    }
}

/** The state in human words, large, with the one thing to do about it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatusCard(state: SyncState, controls: SyncControls, onSignIn: () -> Unit, onProtect: () -> Unit) {
    val strings = SheafTheme.strings
    val colors = MaterialTheme.colorScheme
    val failed = state as? SyncState.Failed
    val stuck = failed != null && !failed.problem.passes
    val problem = failed?.let { strings.explain(it.problem) }
    Surface(color = SheafTheme.extras.listContainer, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val fill = if (stuck) colors.errorContainer else colors.primaryContainer
                val ink = if (stuck) colors.onErrorContainer else colors.onPrimaryContainer
                Box(Modifier.size(48.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(
                        when {
                            state is SyncState.Running -> Icons.Outlined.CloudSync
                            stuck -> Icons.Outlined.SyncProblem
                            failed != null -> Icons.Outlined.CloudOff
                            else -> Icons.Outlined.CloudDone
                        },
                        contentDescription = null,
                        tint = ink,
                    )
                }
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val headline = when (state) {
                        is SyncState.Running -> strings.progress(state.progress)
                        is SyncState.Failed -> problem!!.title
                        is SyncState.Idle -> when {
                            state.last == null -> strings.syncNotYet
                            state.skipped != SkippedFiles() -> strings.syncDonePartly
                            else -> strings.syncDone
                        }
                        SyncState.Off -> strings.syncOff
                    }
                    Text(headline, style = MaterialTheme.typography.titleLarge)
                    val lines = buildList {
                        problem?.let { add(it.advice) }
                        (state as? SyncState.Idle)?.last?.let { add(lastSynced(it)) }
                        failed?.last?.let { add(lastSynced(it)) }
                        (state as? SyncState.Idle)?.skipped?.let {
                            if (it.unreadable > 0) add(strings.syncSkipped(it.unreadable))
                            if (it.newer > 0) add(strings.syncNewer(it.newer))
                            if (it.refused > 0) add(strings.syncRefused(it.refused))
                        }
                    }
                    lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
                }
            }
            if (state is SyncState.Running) {
                val progress = state.progress
                if (progress.total > 0) {
                    LinearWavyProgressIndicator(progress = { progress.done / progress.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                if (failed != null && failed.problem in NeedsSignIn) {
                    TextButton(onClick = controls::syncNow) { Text(strings.syncNow) }
                    Button(onClick = onSignIn) { Text(if (failed.problem == SyncProblem.FolderMissing) strings.syncChooseFolder else strings.syncSignInAgain) }
                } else if (failed?.problem == SyncProblem.KeyNeeded) {
                    Button(onClick = onProtect) { Text(strings.syncUnlock) }
                } else if (state is SyncState.Running) {
                    FilledTonalButton(onClick = controls::stop) { Text(strings.syncStop) }
                } else {
                    Button(onClick = controls::syncNow) { Text(strings.syncNow) }
                }
            }
        }
    }
}

/** Problems that go once the place is set up again. */
private val NeedsSignIn = setOf(SyncProblem.WrongPassword, SyncProblem.SignInNeeded, SyncProblem.FolderMissing)

/** The server without the path only it cares about, kept in its own direction inside Arabic. */
internal fun serverName(url: String): String = "\u2066" + url.substringAfter("://").substringBefore('/') + "\u2069"

@Composable
private fun Title(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** Something to know, in a card of its own. */
@Composable
private fun Notice(icon: ImageVector, title: String, body: String?, fill: Color, ink: Color, more: (@Composable ColumnScope.() -> Unit)? = null) {
    Surface(color = fill, contentColor = ink, shape = MaterialTheme.shapes.large, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium)
                more?.invoke(this)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PageRow(index: Int, count: Int, icon: ImageVector, title: String, hint: String?, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    val leading: @Composable () -> Unit = { Icon(icon, contentDescription = null) }
    val supporting: (@Composable () -> Unit)? = hint?.let { { Text(it) } }
    if (onClick != null) {
        SegmentedListItem(onClick = onClick, enabled = enabled, shapes = paneShapes(index, count), colors = paneColors(), modifier = Modifier.paneRim(index, count), leadingContent = leading, supportingContent = supporting) { Text(title) }
    } else {
        SegmentedListItem(shapes = paneShapes(index, count), colors = paneColors(), modifier = Modifier.paneRim(index, count), leadingContent = leading, supportingContent = supporting) { Text(title) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PageSwitch(index: Int, count: Int, icon: ImageVector, title: String, hint: String, checked: Boolean, enabled: Boolean = true, onChecked: (Boolean) -> Unit) {
    val shapes = paneShapes(index, count)
    SegmentedListItem(
        shapes = shapes,
        colors = paneColors(),
        modifier = Modifier.paneRim(index, count).clip(shapes.shape).toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChecked),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        supportingContent = { Text(hint) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    ) { Text(title) }
}
