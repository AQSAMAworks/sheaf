// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppIconCollection
import app.sheaf.core.model.AppSettings
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Android names the app's icons in its manifest and resources, where the compiler can't see [AppIcon]: an icon with
 * no entry there would take the app off the home screen when picked.
 */
class AppIconEntriesTest {
    private val android = File("../android/src/main")
    private val layers = File("../../core/designsystem/src/commonMain/composeResources/drawable")

    private fun parse(file: File): Element = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    private fun Element.all(tag: String): List<Element> = getElementsByTagName(tag).let { found -> List(found.length) { found.item(it) as Element } }

    private fun Element.android(name: String): String = getAttribute("android:$name")

    private val manifest = parse(File(android, "AndroidManifest.xml"))

    @Test
    fun everyIconHasALauncherEntryAndOnlyTheDefaultStartsOn() {
        val entries = manifest.all("activity-alias")
        assertEquals(AppIcon.entries.map { ".Icon${it.name}" }, entries.map { it.android("name") })
        for ((icon, entry) in AppIcon.entries.zip(entries)) {
            assertEquals("@mipmap/icon_${icon.name.lowercase()}", entry.android("icon"))
            assertEquals("@mipmap/icon_${icon.name.lowercase()}", entry.android("roundIcon"))
            assertEquals((icon == AppSettings().appIcon).toString(), entry.android("enabled"))
            assertEquals(".MainActivity", entry.android("targetActivity"))
            assertEquals(listOf("android.intent.category.LAUNCHER"), entry.all("category").map { it.android("name") })
            // The launcher reads shortcuts from the entry it shows.
            assertEquals(listOf("android.app.shortcuts"), entry.all("meta-data").map { it.android("name") })
        }
        // An entry of the activity's own would stay beside the chosen icon.
        val launchers = manifest.all("category").count { it.android("name") == "android.intent.category.LAUNCHER" }
        assertEquals(AppIcon.entries.size, launchers)
    }

    @Test
    fun everyIconHasItsLayers() {
        for (icon in AppIcon.entries) {
            val name = "icon_${icon.name.lowercase()}"
            val adaptive = parse(File(android, "res/mipmap-anydpi/$name.xml"))
            for ((tag, layer) in listOf("background" to "ground", "foreground" to "art", "monochrome" to "mono")) {
                assertEquals("@drawable/${name}_$layer", adaptive.all(tag).single().android("drawable"))
                assertTrue(File(layers, "${name}_$layer.xml").isFile, "${name}_$layer.xml")
            }
        }
    }

    @Test
    fun studioIconsCarryTheirSkillTag() {
        assertEquals(10, AppIcon.entries.count { it.collection == AppIconCollection.Classic })
        assertEquals(10, AppIcon.entries.count { it.collection == AppIconCollection.Signature })
        assertEquals(20, AppIcon.entries.count { it.collection == AppIconCollection.Studio })
        for (icon in AppIcon.entries.filter { it.collection == AppIconCollection.Studio }) {
            assertNotNull(icon.skillTag, "${icon.name} should name the skill that crafted it")
        }
    }
}
