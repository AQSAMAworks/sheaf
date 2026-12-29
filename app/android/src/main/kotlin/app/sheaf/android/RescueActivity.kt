// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import app.sheaf.app.appStrings
import app.sheaf.core.data.BackupRequest
import app.sheaf.core.data.writeBackup
import app.sheaf.core.model.AppLanguage
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What comes up when the app broke at its start again and again: a way to get the notes out, and ways to go on. It is made
 * of the system's plainest parts, in one file, because anything it shared with the app might be what breaks.
 */
class RescueActivity : ComponentActivity() {
    private val strings by lazy { appStrings(AppLanguage.System, Locale.getDefault().toLanguageTag()) }
    private lateinit var said: TextView

    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { place ->
        if (place == null) return@registerForActivityResult
        said.text = strings.rescueSaving
        val app = applicationContext
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                // A whole backup, unless opening the notes is what ends the app; then the files they are in, as they lie.
                val whole = !Starts.rescueBroke(app) && runCatching {
                    val notes = Notes.open(app).notes
                    notes.writeBackup(app.contentResolver.openOutputStream(place, "wt") ?: throw IOException(), BackupRequest(null, locked = true, strings.untitled))
                }.onFailure { (app as SheafApplication).reports.crashes.handled(it) }.isSuccess
                (whole || runCatching { saveFiles(app.contentResolver.openOutputStream(place, "wt") ?: throw IOException()) }.isSuccess).also { Starts.rescueWorked(app) }
            }
            said.text = if (saved) strings.rescueSaved else strings.rescueNotSaved
        }
    }

    private fun saveFiles(out: java.io.OutputStream) = ZipOutputStream(out.buffered()).use { zip ->
        val root = File(filesDir, "notes")
        root.walkTopDown().filter { it.isFile }.forEach { file ->
            zip.putNextEntry(ZipEntry("files/" + file.relativeTo(root).invariantSeparatorsPath))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val s = strings
        val reports = (application as SheafApplication).reports
        val pad = (24 * resources.displayMetrics.density).toInt()
        said = TextView(this).apply {
            textSize = 15f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        fun text(words: String, size: Float, bold: Boolean = false) = TextView(this).apply {
            this.text = words
            textSize = size
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, pad / 2)
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = if (s.rightToLeft) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            fun button(words: String, act: (Button) -> Unit) = addView(
                Button(this@RescueActivity).apply {
                    text = words
                    isAllCaps = false
                    setOnClickListener { act(this) }
                },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
            )
            addView(text(s.rescueTitle, 26f, bold = true))
            addView(text(s.rescueText, 16f))
            button(s.rescueSave) { createZip.launch("Sheaf ${LocalDate.now()}.zip") }
            button(s.rescueRetry) { goOn(plain = false) }
            button(s.rescuePlain) { goOn(plain = true) }
            if (reports.sender.offered) {
                button(s.sendReport) { button ->
                    button.isEnabled = false
                    lifecycleScope.launch { said.text = if (reports.sender.sendCrash()) s.reportSent else s.reportWaits.also { button.isEnabled = true } }
                }
            }
            addView(said)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(column, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(scroll)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left + pad, bars.top + pad, bars.right + pad, bars.bottom + pad)
            WindowInsetsCompat.CONSUMED
        }
        // What Android knows of how it ended, so that the report has it.
        lifecycleScope.launch(Dispatchers.IO) { runCatching { reports.readExits() } }
    }

    /** Tries the app again, which counts from nothing; [plain] without anything that is on trial. */
    private fun goOn(plain: Boolean) {
        Starts.settled(applicationContext)
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_PLAIN, plain)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        finish()
    }
}
