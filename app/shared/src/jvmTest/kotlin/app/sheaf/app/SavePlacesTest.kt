// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.SaveTo
import app.sheaf.feature.editor.ExportFormat
import app.sheaf.feature.editor.ExportedFile
import app.sheaf.feature.editor.Kept
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SavePlacesTest {
    private val home: File = Files.createTempDirectory("sheaf-home").toFile()
    private val file = ExportedFile("Budget", ExportFormat.Pdf, byteArrayOf(1, 2, 3))

    @Test
    fun aFileGoesToDownloadsAndNeverOverAnother() {
        val downloads = home.resolve("Downloads")
        repeat(3) { assertEquals(Kept.Saved("Downloads/Sheaf"), keepFile(file, "Budget v1.2.pdf", AppSettings(), downloads)) }
        assertEquals(listOf("Budget v1.2 (2).pdf", "Budget v1.2 (3).pdf", "Budget v1.2.pdf"), downloads.resolve("Sheaf").list()!!.sorted())
        assertContentEquals(file.bytes, downloads.resolve("Sheaf/Budget v1.2.pdf").readBytes())
    }

    @Test
    fun aChosenFolderIsUsedAndAMissingOneSaysSo() {
        val papers = home.resolve("Papers").apply { mkdirs() }
        val settings = AppSettings(saveTo = SaveTo.Folder, saveFolder = papers.path)
        assertEquals(Kept.Saved("Papers"), keepFile(file, "Budget.pdf", settings, home))
        papers.deleteRecursively()
        assertEquals(Kept.FolderGone, keepFile(file, "Budget.pdf", settings, home))
        assertEquals(false, papers.exists())
    }

    @Test
    fun askingLeavesItToTheDialog() = assertNull(keepFile(file, "Budget.pdf", AppSettings(saveTo = SaveTo.Ask), home))

    @Test
    fun downloadsHasTheNameTheSystemGivesIt() {
        assertEquals(home.resolve("Downloads"), downloadsFolder(home, home.resolve("none")))
        val config = home.resolve("config").apply { mkdirs() }
        config.resolve("user-dirs.dirs").writeText("# made by xdg\nXDG_DESKTOP_DIR=\"\$HOME/سطح المكتب\"\nXDG_DOWNLOAD_DIR=\"\$HOME/التنزيلات\"\n")
        assertEquals(home.resolve("التنزيلات"), downloadsFolder(home, config))
        // Switched off in xdg-user-dirs: the folder is the home itself.
        config.resolve("user-dirs.dirs").writeText("XDG_DOWNLOAD_DIR=\"\$HOME/\"\n")
        assertEquals(home.resolve("Downloads"), downloadsFolder(home, config))
    }
}
