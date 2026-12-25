// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ComponentEnabledSetting
import android.os.Build
import android.util.Log
import app.sheaf.core.model.AppIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The app's icon in the launcher: one manifest entry (`activity-alias`) for each [AppIcon], one of them turned on. */
internal object LauncherIcon {
    private const val PREFS = "sheaf_launcher"
    private const val KEY_ICON = "icon"

    /** Turns on [icon]'s entry and the others off, without ending the app. Does nothing when it is so already. */
    suspend fun show(context: Context, icon: AppIcon) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_ICON, null) == icon.name) return@withContext
        // A phone that refuses keeps the icon it has; that is no reason to stop the app.
        runCatching { switch(context, icon) }
            .onSuccess { prefs.edit().putString(KEY_ICON, icon.name).apply() }
            .onFailure { Log.w("Sheaf", "The launcher icon could not be changed", it) }
        Unit
    }

    private fun switch(context: Context, icon: AppIcon) {
        val packages = context.packageManager
        // The new one first, so the app is never without an entry where they can't change together.
        val changes = AppIcon.entries.sortedByDescending { it == icon }.mapNotNull { entry ->
            val name = ComponentName(context, "app.sheaf.android.Icon${entry.name}")
            val on = when (packages.getComponentEnabledSetting(name)) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> entry == AppIcon.Sheaf // As the manifest has it.
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> false
            }
            val wanted = entry == icon
            val state = if (wanted) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            if (on == wanted) null else name to state
        }
        if (changes.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packages.setComponentEnabledSettings(changes.map { (name, state) -> ComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP) })
        } else {
            changes.forEach { (name, state) -> packages.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP) }
        }
    }
}
