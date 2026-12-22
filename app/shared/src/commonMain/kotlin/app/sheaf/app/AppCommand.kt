// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

/**
 * Things the platform asks the app to do: a desktop menu item, a launcher shortcut, a keyboard shortcut. Send them
 * to [SheafApp] through its `commands` flow.
 */
enum class AppCommand {
    NewNote,
    NewChecklist,
    Search,
    Settings,
    ImportMarkdown,
    ExportAll,
    ToggleLayout,
}
