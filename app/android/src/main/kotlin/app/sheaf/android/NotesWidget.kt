// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import app.sheaf.app.appStrings
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import java.util.Locale
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The home screen's widget: the notes changed last, with those pinned first, and buttons to write one, make a checklist
 * and search. Anyone who picks up the phone sees it, so a locked note isn't in it, and none is while the app is locked.
 */
class NotesWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = work(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = work(context)

    private fun work(context: Context) {
        val app = context.applicationContext
        if (Starts.broken(app)) return
        val result = goAsync()
        ReceiverScope.launch {
            try {
                withTimeoutOrNull(LIMIT_MS) { show(app, Notes.open(app)) }
            } catch (e: Exception) {
                Log.e("Sheaf", "The widget wasn't drawn: ${e::class.java.name}")
            } finally {
                result.finish()
            }
        }
    }

    internal companion object {
        /** On the intents that come from here. */
        const val EXTRA_WIDGET = "app.sheaf.widget"
        private const val LIMIT_MS = 8_000L
        private const val MOST_ROWS = 8

        /** What the launcher gives in dp, less the buttons and the edges, and what a row takes of it. */
        private const val HEAD_DP = 76
        private const val ROW_DP = 60

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, NotesWidget::class.java)) ?: IntArray(0)

        /** Draws the widget once the app is up, and again some seconds after something it shows changed, for as long as the process lives. */
        @OptIn(FlowPreview::class)
        suspend fun follow(context: Context, open: Notes.Open) {
            val settings = open.settings.settings.map { it.appLock to it.language }.distinctUntilChanged()
            combine(open.notes.changes, settings) { change, look -> change to look }.debounce(3_000).collect {
                show(context, open)
            }
        }

        suspend fun show(context: Context, open: Notes.Open) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = ids(context).takeIf { it.isNotEmpty() } ?: return
            val hidden = open.settings.settings.value.appLock
            val notes = if (hidden) emptyList() else open.notes.view(NoteView.All).first().filterNot { it.details.locked || it.headline.isBlank() }.sortedByDescending { it.pinned }.take(MOST_ROWS)
            for (id in ids) {
                // In portrait a widget is as high as it can be, and rows that don't fit are cut off by the launcher.
                val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                val rows = if (height == 0) 3 else ((height - HEAD_DP) / ROW_DP).coerceIn(0, MOST_ROWS)
                manager.updateAppWidget(id, draw(context, open, notes.take(rows), rows, hidden))
            }
        }

        private fun draw(context: Context, open: Notes.Open, notes: List<NoteSummary>, rows: Int, hidden: Boolean): RemoteViews {
            val strings = appStrings(open.settings.settings.value.language, Locale.getDefault().toLanguageTag())
            return RemoteViews(context.packageName, R.layout.widget_notes).apply {
                button(context, R.id.widget_new, MainActivity.ACTION_NEW_NOTE, strings.newNote)
                button(context, R.id.widget_checklist, MainActivity.ACTION_NEW_CHECKLIST, strings.newChecklist)
                button(context, R.id.widget_search, MainActivity.ACTION_SEARCH, strings.search)
                setOnClickPendingIntent(R.id.widget_name, open(context, Intent.ACTION_MAIN))
                removeAllViews(R.id.widget_rows)
                for (note in notes) addView(R.id.widget_rows, row(context, note))
                setTextViewText(R.id.widget_empty, if (hidden) strings.widgetHidden else strings.widgetEmpty)
                setViewVisibility(R.id.widget_empty, if (notes.isEmpty() && rows > 0) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.widget_rows, if (notes.isEmpty()) View.GONE else View.VISIBLE)
            }
        }

        private fun row(context: Context, note: NoteSummary) = RemoteViews(context.packageName, R.layout.widget_note).apply {
            val under = note.underHeadline.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            setTextViewText(R.id.widget_note_title, note.headline)
            setTextViewText(R.id.widget_note_text, under.orEmpty().take(200))
            setViewVisibility(R.id.widget_note_text, if (under == null) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.widget_note, open(context, MainActivity.ACTION_OPEN_NOTE, Uri.fromParts("sheaf-note", note.id.value, null)))
        }

        private fun RemoteViews.button(context: Context, view: Int, action: String, name: String) {
            setOnClickPendingIntent(view, open(context, action))
            setContentDescription(view, name)
        }

        private fun open(context: Context, action: String, data: Uri? = null): PendingIntent = PendingIntent.getActivity(
            context,
            // Told apart from the reminders' own, which open the same notes.
            1,
            Intent(context, MainActivity::class.java)
                .setAction(action)
                .setData(data)
                .putExtra(EXTRA_WIDGET, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
