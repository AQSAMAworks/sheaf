// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/** Android's text actions: Translate, a dictionary, whatever the person has installed that takes selected text. */
@Composable
internal actual fun rememberTextActions(): List<TextAction> {
    val context = LocalContext.current
    return remember(context) {
        val packages = context.packageManager
        packages.queryIntentActivities(processText(), 0).filter { it.isOpenTo(context) }.map { app ->
            TextAction(app.loadLabel(packages).toString()) { text ->
                val intent = processText()
                    .setClassName(app.activityInfo.packageName, app.activityInfo.name)
                    .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                    .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    // Uninstalled since the list was made.
                }
            }
        }
    }
}

private fun processText() = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")

private fun ResolveInfo.isOpenTo(context: Context): Boolean = activityInfo.packageName == context.packageName ||
    activityInfo.exported && activityInfo.permission.let { it == null || context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

private object SelectNoteKey

@Composable
internal actual fun Modifier.selectsWholeNote(label: String, quiet: () -> Boolean, onSelectAll: () -> Unit): Modifier {
    val hidden by rememberUpdatedState(quiet)
    val select by rememberUpdatedState(onSelectAll)
    return this then remember(label) {
        Modifier
            .filterTextContextMenuComponents { !hidden() && it.key != TextContextMenuKeys.SelectAllKey }
            .appendTextContextMenuComponents {
                item(SelectNoteKey, label) {
                    select()
                    close()
                }
            }
    }
}
