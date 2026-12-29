// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.LocalUsage
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.NoticeKind
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.say
import app.sheaf.core.designsystem.motion.elastic
import app.sheaf.core.designsystem.onWindowGround
import app.sheaf.core.designsystem.windowGround
import app.sheaf.core.model.Feature
import app.sheaf.core.service.Feedback
import app.sheaf.core.service.FeedbackDraft
import app.sheaf.core.service.FeedbackKind
import app.sheaf.core.service.FeedbackPictures
import app.sheaf.core.service.FeedbackReply
import app.sheaf.core.service.FeedbackStatus
import app.sheaf.core.service.FeedbackThread
import coil3.compose.AsyncImage
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

private fun FeedbackStatus.words(s: SheafStrings) = s.feedbackStatuses[ordinal]

private fun whenSaid(at: Long, s: SheafStrings) = s.stamp(stamp(at, Clock.System.now().toEpochMilliseconds(), TimeZone.currentSystemDefault()))

/** What [about] is called: an experiment by its name in the settings, else as it is. */
private fun aboutName(about: String, s: SheafStrings) = Setting.entries.firstOrNull { it.name == about }?.title(s) ?: about

/** Everything written to the makers and what came of it, on the settings' page for it. */
@Composable
internal fun FeedbackList(feedback: Feedback, onWrite: () -> Unit, onOpen: (String) -> Unit) {
    val s = SheafTheme.strings
    val threads by feedback.threads.collectAsState()
    val draft by feedback.draft.collectAsState()
    LaunchedEffect(feedback) { feedback.look() }
    Text(s.feedbackIntro, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        val waiting = draft?.takeUnless { it.empty }
        HubRow(0, 1, SettingsPage.Feedback.icon, if (waiting == null) s.writeFeedback else s.draftWaits, waiting?.text?.takeIf { it.isNotBlank() } ?: s.writeFeedbackHint, wants = waiting != null, onClick = onWrite)
    }
    if (threads.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(s.noFeedbackYet, style = MaterialTheme.typography.titleMedium)
            Text(s.noFeedbackYetHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        threads.forEachIndexed { i, thread ->
            HubRow(
                i,
                threads.size,
                thread.kind.icon,
                thread.text.lineSequence().firstOrNull { it.isNotBlank() } ?: s.feedbackKinds[thread.kind.ordinal],
                listOf(if (thread.unread) s.answerCame else thread.status.words(s), whenSaid(thread.replies.lastOrNull()?.at ?: thread.at, s)).joinToString(" · "),
                wants = thread.unread,
                onClick = { onOpen(thread.id) },
            )
        }
    }
}

/**
 * A message to the makers: with [thread] null the one being written, a page of paper like a note's, else what was sent and
 * the answers under it. [onSent] leaves the page once a message is on its way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(
    feedback: Feedback,
    thread: String?,
    pictures: FeedbackPictures,
    snackbar: SnackbarHostState,
    actionScope: CoroutineScope,
    onBack: () -> Unit,
    onSent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = SheafTheme.strings
    val threads by feedback.threads.collectAsState()
    val draft by feedback.draft.collectAsState()
    val open = threads.firstOrNull { it.id == thread }
    var deleting by remember { mutableStateOf(false) }

    fun say(words: String, kind: NoticeKind = NoticeKind.Done) = actionScope.launch { snackbar.say(words, kind) }

    Scaffold(
        modifier = modifier.fillMaxSize().windowGround(),
        containerColor = onWindowGround,
        topBar = {
            TopAppBar(
                title = { Text(open?.let { s.feedbackKinds[it.kind.ordinal] } ?: s.writeFeedback, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.back) } },
                actions = {
                    if (thread != null) {
                        if (open != null) IconButton(onClick = { deleting = true }) { Icon(Icons.Outlined.Delete, contentDescription = s.delete) }
                    } else if (draft?.empty == false) {
                        IconButton(onClick = {
                            actionScope.launch { feedback.throwAway() }
                            onBack()
                        }) { Icon(Icons.Outlined.Delete, contentDescription = s.throwMessageAway) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = onWindowGround),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                if (thread == null) {
                    draft?.let { Writing(it, feedback, pictures, actionScope, ::say, onSent) }
                } else {
                    open?.let { Conversation(it, feedback, actionScope, ::say) }
                }
            }
        }
    }
    if (thread == null) LaunchedEffect(feedback) { if (feedback.draft.value == null) feedback.begin() }
    if (deleting && open != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(s.deleteMessage) },
            text = { Text(s.deleteMessageHint) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    actionScope.launch { if (feedback.delete(open.id)) onBack() else say(s.couldNotDelete, NoticeKind.Problem) }
                }) { Text(s.delete) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(s.cancel) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Writing(draft: FeedbackDraft, feedback: Feedback, pictures: FeedbackPictures, actionScope: CoroutineScope, say: (String, NoticeKind) -> Unit, onSent: () -> Unit) {
    val s = SheafTheme.strings
    val usage = LocalUsage.current
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    // What is typed is kept a moment later, and at once when the page goes.
    var text by rememberSaveable { mutableStateOf(draft.text) }
    var sending by remember { mutableStateOf(false) }
    var covering by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(text)
    LaunchedEffect(text) {
        delay(400)
        feedback.write { it.copy(text = latest) }
    }
    DisposableEffect(feedback) { onDispose { if (!sending) actionScope.launch { feedback.write { it.copy(text = latest) } } } }
    LaunchedEffect(Unit) { if (draft.text.isBlank() && draft.kind != FeedbackKind.Thanks) runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).elastic().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedbackKind.entries.forEach { kind ->
                    FilterChip(
                        selected = draft.kind == kind,
                        onClick = { scope.launch { feedback.write { it.copy(kind = kind) } } },
                        label = { Text(s.feedbackKinds[kind.ordinal]) },
                        leadingIcon = { Icon(kind.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
            }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = SheafTheme.extras.paper) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    draft.about?.let { about ->
                        Text(s.feedbackAbout(aboutName(about, s)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    val prompt = s.feedbackPrompts[draft.kind.ordinal]
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(MOST_WORDS) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, textDirection = TextDirection.Content),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).focusRequester(focus).semantics { contentDescription = prompt },
                        decorationBox = { field ->
                            Box {
                                if (text.isEmpty()) Text(prompt, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                field()
                            }
                        },
                    )
                    draft.picture?.let { path ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AsyncImage(path, contentDescription = s.feedbackPicture, contentScale = ContentScale.Fit, modifier = Modifier.heightIn(max = 320.dp).clip(MaterialTheme.shapes.large))
                            Text(s.feedbackPicture, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (draft.picture != null) {
                            if (pictures.cover != null) PictureButton(Icons.Outlined.FormatPaint, s.coverParts) { covering = true }
                            PictureButton(Icons.Outlined.HideImage, s.takePictureOut) { scope.launch { feedback.picture(null) } }
                        } else {
                            pictures.choose?.let { choose -> PictureButton(Icons.Outlined.AddPhotoAlternate, s.addPicture) { actionScope.launch { choose()?.let { feedback.picture(it) } } } }
                        }
                    }
                }
            }
            Alongside(feedback)
        }
        Button(
            enabled = !sending && (text.isNotBlank() || draft.picture != null || draft.kind == FeedbackKind.Thanks),
            onClick = {
                sending = true
                actionScope.launch {
                    feedback.write { it.copy(text = latest) }
                    usage.did(if (draft.kind == FeedbackKind.Thanks) Feature.Thanks else Feature.Feedback)
                    onSent()
                    say(if (feedback.send()) s.messageSent else s.messageWaits, NoticeKind.Done)
                }
            },
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).heightIn(min = 52.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(if (sending) s.sendingMessage else s.send, modifier = Modifier.padding(start = 8.dp))
        }
    }
    val path = draft.picture
    val cover = pictures.cover
    if (covering && path != null && cover != null) {
        CoverPicture(path, onDone = { parts ->
            covering = false
            if (parts.isNotEmpty()) scope.launch { cover(path, parts)?.let { feedback.picture(it) } }
        })
    }
}

@Composable
private fun PictureButton(icon: ImageVector, words: String, onClick: () -> Unit) = TextButton(onClick = onClick) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(words, modifier = Modifier.padding(start = 8.dp))
}

/** What is sent besides the words, to be read before sending and not found out after. */
@Composable
private fun Alongside(feedback: Feedback) {
    val s = SheafTheme.strings
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 4.dp).padding(bottom = 16.dp)) {
        PictureButton(Icons.Outlined.Info, s.feedbackAlongside) { open = !open }
        if (open) {
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                feedback.alongside.forEach { (name, value) -> Text("$name: $value", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Text(s.feedbackNoAccount, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

@Composable
private fun Conversation(thread: FeedbackThread, feedback: Feedback, actionScope: CoroutineScope, say: (String, NoticeKind) -> Unit) {
    val s = SheafTheme.strings
    LaunchedEffect(thread.id, thread.unread) { if (thread.unread) feedback.seen(thread.id) }
    LaunchedEffect(thread.id) { feedback.look() }
    val scroll = rememberScrollState()
    LaunchedEffect(thread.replies.size) { scroll.animateScrollTo(scroll.maxValue) }
    var more by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).elastic().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            thread.about?.let { Text(s.feedbackAbout(aboutName(it, s)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
            Said(FeedbackReply(thread.id, thread.text, thread.at, mine = true), thread.picture)
            Text(thread.status.words(s), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
            thread.replies.forEach { Said(it, null) }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(more, { more = it.take(MOST_WORDS) }, Modifier.weight(1f), textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), placeholder = { Text(s.writeMore) }, shape = MaterialTheme.shapes.extraLarge, maxLines = 5)
            IconButton(
                enabled = more.isNotBlank() && !sending,
                onClick = {
                    sending = true
                    actionScope.launch {
                        if (feedback.answer(thread.id, more)) more = "" else say(s.couldNotSend, NoticeKind.Problem)
                        sending = false
                    }
                },
                modifier = Modifier.size(56.dp),
            ) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = s.send) }
        }
    }
}

@Composable
private fun ColumnScope.Said(reply: FeedbackReply, picture: String?) {
    val s = SheafTheme.strings
    val scheme = MaterialTheme.colorScheme
    Surface(
        Modifier.align(if (reply.mine) Alignment.End else Alignment.Start).widthIn(max = 480.dp).padding(if (reply.mine) androidx.compose.foundation.layout.PaddingValues(start = 40.dp) else androidx.compose.foundation.layout.PaddingValues(end = 40.dp)),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (reply.mine) scheme.primaryContainer else SheafTheme.extras.paper,
        contentColor = if (reply.mine) scheme.onPrimaryContainer else scheme.onSurface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${if (reply.mine) s.yourMessage else s.fromSheaf} · ${whenSaid(reply.at, s)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            // Someone's own words go their own way: an Arabic answer in an English app ends at its left.
            if (reply.text.isNotBlank()) Text(reply.text, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
            if (picture != null) AsyncImage(picture, contentDescription = s.feedbackPicture, modifier = Modifier.heightIn(max = 240.dp).clip(MaterialTheme.shapes.medium))
        }
    }
}

private const val MOST_WORDS = 5_000
