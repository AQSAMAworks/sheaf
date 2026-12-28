// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.TextFieldValue
import app.sheaf.core.data.FileName
import app.sheaf.core.designsystem.LocalUsage
import app.sheaf.core.designsystem.motion.animateColorAsState
import app.sheaf.core.designsystem.motion.animateDpAsState
import app.sheaf.core.designsystem.motion.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.SheafSheet
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.Feature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import app.sheaf.core.designsystem.motion.squish

/** The format chosen last, kept while the app runs so the next export starts from it. */
private var lastFormat = ExportFormat.Pdf

/**
 * Export: choose PDF or a picture, then share it or save it. The note is drawn only when one of those is pressed;
 * meanwhile that button shows it is working. [export] makes the file; [keep] puts it where the settings say, and when
 * those don't ask every time ([asks]) a quieter button picks another place. The file has the name [suggest] gives until someone
 * writes another; [onNamed] is told when that name was used and [keep] wasn't. [onResult] reports a save or a failure.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExportSheet(
    delivery: ExportDelivery,
    keep: suspend (ExportedFile, FileName?) -> Boolean,
    suggest: suspend () -> FileName,
    onNamed: suspend (FileName) -> Unit,
    asks: Boolean,
    export: suspend (ExportFormat) -> ExportedFile,
    onResult: (message: String, failed: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onShareText: (() -> Unit)? = null,
) {
    val strings = SheafTheme.strings
    val usage = LocalUsage.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var format by remember { mutableStateOf(lastFormat) }
    // Which action is running: share or save; null when idle.
    var working by remember { mutableStateOf<Boolean?>(null) }
    var suggested by remember { mutableStateOf<FileName?>(null) }
    var name by remember { mutableStateOf(TextFieldValue()) }
    LaunchedEffect(Unit) {
        suggested = suggest().also { name = TextFieldValue(it.name) }
    }
    val focus = LocalFocusManager.current

    fun run(share: Boolean, elsewhere: Boolean = false) {
        if (working != null) return
        working = share
        lastFormat = format
        focus.clearFocus()
        scope.launch {
            try {
                val made = export(format)
                val file = name.text.trim().let { if (it.isEmpty()) suggested?.name ?: made.title else it }.let(made::named)
                val used = suggested?.takeIf { it.name == file.title }
                usage.did(if (format == ExportFormat.Pdf) Feature.ExportPdf else Feature.ExportPicture)
                if (share) {
                    delivery.share(file)
                    used?.let { onNamed(it) }
                    sheetState.hide()
                    onDismiss()
                } else if (if (elsewhere) delivery.save(file) else keep(file, used)) {
                    sheetState.hide()
                    // Keeping it says where it went.
                    if (elsewhere) {
                        used?.let { onNamed(it) }
                        onResult(strings.exportSaved, false)
                    }
                    onDismiss()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Out of memory included: a note too big to draw says so rather than closing the app.
                onResult(strings.exportNoteFailed, true)
            } finally {
                working = null
            }
        }
    }

    SheafSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            // The keyboard for the name leaves little of a small phone.
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(if (onShareText != null) strings.share else strings.exportNote, style = MaterialTheme.typography.headlineSmall)
            if (onShareText != null) {
                // The quickest way out first: a row that sends the words at once, with nothing to prepare.
                Surface(
                    onClick = {
                        onShareText()
                        onDismiss()
                    },
                    enabled = working == null,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Notes, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(strings.shareText, style = MaterialTheme.typography.titleMedium)
                            Text(strings.shareTextDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FormatCard(ExportFormat.Pdf, Icons.Rounded.PictureAsPdf, strings.exportPdf, strings.exportPdfDetail, format, Modifier.weight(1f)) { format = it }
                FormatCard(ExportFormat.Image, Icons.Rounded.Image, strings.exportImage, strings.exportImageDetail, format, Modifier.weight(1f)) { format = it }
            }
            FileNameField(name, format.extension, Modifier.fillMaxWidth(), onDone = { focus.clearFocus() }, label = strings.fileName) { name = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val saveBusy = working == false
                val shareBusy = working == true
                if (delivery.canShare) {
                    OutlinedButton(
                        onClick = { run(share = false) },
                        enabled = working == null,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    ) { ActionLabel(Icons.Rounded.SaveAlt, if (saveBusy) strings.exportPreparing else (if (asks) strings.exportSaveTo else strings.saveNote), saveBusy) }
                    Button(
                        onClick = { run(share = true) },
                        enabled = working == null,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    ) { ActionLabel(Icons.Rounded.Share, if (shareBusy) strings.exportPreparing else strings.exportShare, shareBusy) }
                } else {
                    Button(
                        onClick = { run(share = false) },
                        enabled = working == null,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    ) { ActionLabel(Icons.Rounded.SaveAlt, if (saveBusy) strings.exportPreparing else (if (asks) strings.exportSaveTo else strings.saveNote), saveBusy) }
                }
            }
            if (!asks) {
                TextButton(onClick = { run(share = false, elsewhere = true) }, enabled = working == null, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(strings.saveElsewhere)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionLabel(icon: ImageVector, label: String, busy: Boolean) {
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        if (busy) LoadingIndicator(Modifier.size(24.dp)) else Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
    }
    Spacer(Modifier.width(8.dp))
    Text(label, maxLines = 1)
}

/**
 * One format to choose: a card whose icon sits in a shape that turns from a circle into a soft square when chosen,
 * on the theme's expressive spring, with the card's colour and outline following.
 */
@Composable
private fun FormatCard(
    value: ExportFormat,
    icon: ImageVector,
    label: String,
    detail: String,
    chosen: ExportFormat,
    modifier: Modifier,
    onChoose: (ExportFormat) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val selected = value == chosen
    val container by animateColorAsState(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh, motion.defaultEffectsSpec())
    val outline by animateColorAsState(if (selected) colors.primary else colors.surfaceContainerHigh, motion.defaultEffectsSpec())
    val corner by animateDpAsState(if (selected) 16.dp else 28.dp, motion.defaultSpatialSpec())
    val grow by animateFloatAsState(if (selected) 1f else .92f, motion.fastSpatialSpec())
    Surface(
        selected = selected,
        onClick = { onChoose(value) },
        color = container,
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(2.dp, outline),
        modifier = modifier.fillMaxHeight().squish(tilt = 3f).semantics { role = Role.RadioButton },
    ) {
        Column(Modifier.padding(16.dp).heightIn(min = 132.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                color = if (selected) colors.primary else colors.secondaryContainer,
                contentColor = if (selected) colors.onPrimary else colors.onSecondaryContainer,
                shape = RoundedCornerShape(corner),
                modifier = Modifier.size(56.dp).scale(grow),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp)) }
            }
            Spacer(Modifier.size(2.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
