// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsRepositoryTest {
    private val dir = Files.createTempDirectory("sheaf-settings").toString()

    private fun TestScope.settings(store: NoteStore) =
        SettingsRepository(store, scope = backgroundScope, io = StandardTestDispatcher(testScheduler))

    private val everythingChanged = AppSettings(
        theme = ThemeMode.Dark,
        language = AppLanguage.Arabic,
        sort = NoteSort.Title,
        groupByDate = false,
        showPreviews = false,
        checkedToBottom = false,
        newNoteStartsWith = NewNoteStyle.Body,
        textSize = TextSize.ExtraLarge,
        paper = PaperStyle.Grid,
        trashDays = 0,
        confirmDelete = false,
        defaultView = LibraryLayout.Gallery,
    )

    @Test
    fun aNewDeviceHasTheDefaults() = runTest {
        noteEngine().openStore(dir).use { store -> assertEquals(AppSettings(), settings(store).settings.value) }
    }

    @Test
    fun settingsSurviveReopeningTheStore() = runTest {
        noteEngine().openStore(dir).use { store ->
            val settings = settings(store)
            settings.update { everythingChanged }
            assertEquals(everythingChanged, settings.settings.value)
            settings.change { it.copy(trashDays = 7) }.join()
        }
        noteEngine().openStore(dir).use { store ->
            assertEquals(everythingChanged.copy(trashDays = 7), settings(store).settings.value)
        }
    }

    @Test
    fun unknownValuesFallBackToTheirDefaults() = runTest {
        noteEngine().openStore(dir).use { store ->
            store.setSettings(
                mapOf(
                    "theme" to "Purple",
                    "sort" to "Title",
                    "trashDays" to "-3",
                    "groupByDate" to "maybe",
                    "textSize" to "",
                    "someFutureSetting" to "on",
                ),
            )
            assertEquals(AppSettings(sort = NoteSort.Title), settings(store).settings.value)
        }
    }

    @Test
    fun everySettingRoundTripsThroughStorage() {
        for (settings in listOf(AppSettings(), everythingChanged)) {
            assertEquals(settings, SettingsCodec.decode(SettingsCodec.encode(settings)))
        }
        assertEquals(AppSettings(), SettingsCodec.decode(emptyMap()))
    }
}
