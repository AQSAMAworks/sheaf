// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sheaf.core.model.GlassLook
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the glass's programs really draw, against the sums the app's promises are made of. */
@OptIn(ExperimentalTestApi::class)
class GlassPixelsTest {
    private val solid = Color(0xFFF4F8F5)

    /** A pane of 200 by 100 in the middle of a page of 300 by 300. */
    private fun over(page: DrawScope.() -> Unit, dark: Boolean = false, look: GlassLook = GlassLook.Clear, depth: GlassDepth = GlassDepth.Bar, at: () -> IntOffset = { IntOffset(50, 100) }, act: ComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width = 300, height = 300) {
            setContent {
                SheafTheme(darkTheme = dark, dynamicColor = false, glass = look) { Pane(page, depth, at) }
            }
            act()
        }

    @Composable
    private fun Pane(page: DrawScope.() -> Unit, depth: GlassDepth, at: () -> IntOffset) {
        val scene = rememberGlassScene()
        Box(Modifier.fillMaxSize().testTag("all")) {
            Box(Modifier.fillMaxSize().glassScene(scene).drawBehind(page))
            CompositionLocalProvider(LocalGlassScene provides scene) {
                Box(Modifier.offset { at() }.size(200.dp, 100.dp).glass(RoundedCornerShape(50), if (LocalSchemeMode.current.dark) MaterialTheme.colorScheme.surface else solid, depth))
            }
        }
    }

    private fun ComposeUiTest.pixels(): PixelMap {
        waitForIdle()
        return onNodeWithTag("all").captureToImage().toPixelMap()
    }

    private fun assertNear(expected: Color, seen: Color, what: String, by: Float = 0.02f) =
        assertTrue(abs(expected.red - seen.red) < by && abs(expected.green - seen.green) < by && abs(expected.blue - seen.blue) < by, "$what: $seen and not $expected")

    @Test
    fun theProgramDoesTheSumsTheContrastIsWorkedOutWith() {
        for (dark in listOf(false, true)) for (look in GlassLook.entries) for (depth in listOf(GlassDepth.Bar, GlassDepth.Card)) {
            var behind by mutableStateOf(Color.Black)
            lateinit var tone: GlassTone
            runDesktopComposeUiTest(width = 300, height = 300) {
                setContent {
                    SheafTheme(darkTheme = dark, dynamicColor = false, glass = look) {
                        val scheme = MaterialTheme.colorScheme
                        val calm = depth == GlassDepth.Card
                        tone = glassTone(look, if (dark) scheme.surface else solid, scheme.onSurface, calm, dark = dark, quiet = if (calm) scheme.onSurfaceVariant else scheme.onSurface)
                        Pane({ drawRect(behind) }, depth, { IntOffset(50, 100) })
                    }
                }
                for (color in listOf(Color.Black, Color.White, Color.Red, Color(0xFF2050C0), Color.Yellow, Color.Gray)) {
                    behind = color
                    assertNear(tone.over(color), pixels()[150, 150], "dark=$dark $look $depth over $color")
                }
            }
        }
    }

    @Test
    fun onWhitePaperTheMiddleOfClearGlassIsClear() = over({ drawRect(Color.White) }) {
        val seen = pixels()[150, 150]
        assertTrue(seen.red > 0.97f && seen.green > 0.97f && seen.blue > 0.97f, "$seen")
    }

    @Test
    fun thePaneFollowsThePageUnderIt() {
        var line by mutableIntStateOf(0)
        over({
            drawRect(Color.White)
            drawRect(Color.Black, Offset(0f, line.toFloat()), Size(size.width, 40f))
        }) {
            line = 130
            val under = pixels()[150, 150]
            line = 240
            val gone = pixels()[150, 150]
            line = 130
            val back = pixels()[150, 150]
            assertTrue(under.green < gone.green - 0.1f, "a dark line passes under it: $under, and without it $gone")
            assertEquals(under, back)
        }
    }

    @Test
    fun aPaneThatMovesShowsWhatIsUnderItNow() {
        var at by mutableStateOf(IntOffset(50, 0))
        over({
            drawRect(Color.White)
            drawRect(Color.Blue, Offset(0f, 150f), Size(size.width, 150f))
        }, at = { at }) {
            val up = pixels()[150, 50]
            at = IntOffset(50, 190)
            val down = pixels()[150, 240]
            assertTrue(up.red > 0.95f && down.red < up.red - 0.1f, "$up over white, $down over blue")
        }
    }

    @Test
    fun theEdgeShowsWhatLiesFurtherIn() = over({
        drawRect(Color.White)
        // From just inside the pane's top edge on.
        drawRect(Color.Black, Offset(0f, 108f), Size(size.width, 60f))
    }) {
        val pixels = pixels()
        val flat = pixels[150, 140]
        // Three points in, where the page itself is still white, the line is seen: the glass has bent it out to the rim.
        assertTrue(pixels[150, 104].green < flat.green + 0.12f, "${pixels[150, 104]} at the rim, $flat within")
    }

    @Test
    fun nothingIsDrawnPastTheOutline() = over({ drawRect(Color.White) }, dark = true) {
        val pixels = pixels()
        assertTrue(pixels[52, 102].red > 0.4f, "the corner outside the round end has at most the shadow: ${pixels[52, 102]}")
        assertEquals(Color.White, pixels[5, 5])
    }

    @Test
    fun twoPanesRunTogetherOnlyWhileTheyAreFused() {
        var fuse by mutableIntStateOf(0)
        runDesktopComposeUiTest(width = 300, height = 300) {
            setContent {
                SheafTheme(darkTheme = false, dynamicColor = false, glass = GlassLook.Clear) {
                    val scene = rememberGlassScene()
                    val tone = glassTone(GlassLook.Clear, Color.Black, Color.White)
                    Box(Modifier.fillMaxSize().testTag("all")) {
                        Box(Modifier.fillMaxSize().glassScene(scene).background(Color.White))
                        Box(
                            Modifier.fillMaxSize().glassPane(rememberSights(scene, Haze.Soft), GlassCut(band = 10.dp, shadowDark = 0f), LocalGlassLight.current) {
                                fun pane(left: Float) = GlassOutline(Rect(left, 110f, left + 80f, 190f), FloatArray(4) { 40f }, tone)
                                GlassMoment(pane(65f), pane(155f), fuse.toFloat())
                            },
                        )
                    }
                }
            }
            assertEquals(Color.White, pixels()[150, 150], "a gap of ten points between them")
            fuse = 34
            assertTrue(pixels()[150, 150].red < 0.7f, "a neck joins them")
            fuse = 0
            assertEquals(Color.White, pixels()[150, 150], "and lets go")
        }
    }

    /** What Android does to a layer when the app comes back: what it holds is drawn by running its block once more. */
    @Test
    fun aShadowDrawnAgainIsStillItsOwn() {
        fun draw(shadow: DrawScope.() -> Unit) = ImageBitmap(200, 100).also {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(200f, 100f), shadow)
        }.toPixelMap()
        val tone = glassTone(GlassLook.Clear, Color.Black, Color.White)
        fun shadow(wide: Float) = shadowOf(GlassMoment(GlassOutline(Rect(20f, 30f, 20f + wide, 70f), FloatArray(4) { 20f }, tone)), 6f, 0.4f, Offset.Zero, Size(200f, 100f))
        val button = shadow(40f)
        val first = draw(button)
        assertTrue(first[40, 50].alpha > 0.3f && first[120, 50].alpha < 0.01f, "round the button and no further")
        draw(shadow(160f))
        assertContentEquals(first.buffer, draw(button).buffer, "after a wider pane has used the program")
    }

    @Test
    fun aPullGivesLessAndLess() {
        assertEquals(Offset.Zero, pull(Offset.Zero, 90f))
        val near = pull(Offset(30f, 0f), 90f).x
        val far = pull(Offset(300f, 0f), 90f).x
        assertTrue(near in 0.3f..0.34f && far in 0.99f..1f, "$near then $far")
    }
}
