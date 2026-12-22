// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.SheafTheme
import kotlinx.coroutines.launch

/**
 * What a locked note shows until this device's own unlock is passed. It asks once by itself, as the note opens, and
 * then only when pressed. Nothing of the note is composed under it, so nothing of it can be seen or read aloud.
 */
@Composable
internal fun LockedNote(onOpened: () -> Unit, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val strings = SheafTheme.strings
    val lock = LocalDeviceLock.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    suspend fun ask() {
        if (lock.unlock(strings.openLockedReason)) onOpened()
    }
    LaunchedEffect(Unit) { if (lock.available) ask() }
    Surface(modifier.fillMaxSize(), color = SheafTheme.extras.paper) {
        Box(Modifier.safeDrawingPadding()) {
            if (onBack != null) {
                FilledIconButton(
                    onClick = onBack,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = SheafTheme.extras.paperFloat, contentColor = scheme.onSurface),
                    modifier = Modifier.padding(8.dp).size(48.dp),
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.backToNotes) }
            }
            Column(
                Modifier.align(Alignment.Center).widthIn(max = 360.dp).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.padding(24.dp).size(36.dp))
                }
                Text(strings.noteLocked, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    if (lock.available) strings.noteLockedHint else strings.noteLockedElsewhere,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (lock.available) Button(onClick = { scope.launch { ask() } }) { Text(strings.openLocked) }
            }
        }
    }
}
