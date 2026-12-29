// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import android.view.ViewTreeObserver
import android.window.SplashScreenView
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import app.sheaf.core.designsystem.LEAVING_MS
import app.sheaf.core.designsystem.leaving
import app.sheaf.core.designsystem.motion.Curtain
import app.sheaf.core.designsystem.motion.pace
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The way from Android's splash screen into the app, as one movement of one icon. The splash stays until the first page
 * can be drawn whole ([hold]), so there is no empty window between the two. Then the very icon that lay on it moves
 * ([leaving]) while its ground opens over a page that is already there, and what is on that page rises as it does ([curtain]).
 *
 * It starts with the first frame that comes on time: the first ones of an app are slow, and a movement would jump over them. Before
 * Android 12 there is no such icon, and Sheaf draws its own ([drawsItself]). [begins] is false for an activity made again.
 */
internal class LaunchScreen(private val activity: ComponentActivity, begins: Boolean, private val quick: Boolean) {
    private val system = begins && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val drawsItself = begins && !system

    /** Not for a [quick] launch, from another app or a notification: those may come with no splash screen at all. */
    val curtain = if (system && !quick) Curtain(lowered = true) else null

    private val over = CompletableDeferred<Unit>().apply { if (!begins) complete(Unit) }
    private var ready = false
    private var lifted = false
    private var remove: (() -> Unit)? = null

    /** The first page is composed; it is laid out in this same frame, and may be drawn. */
    fun pageReady() {
        ready = true
        if (lifted) curtain?.lift()
    }

    /** What is on the page rises from here on, or as soon as there is a page. */
    private fun lift() {
        lifted = true
        if (ready) curtain?.lift()
    }

    /** Until the opening is over, so that nothing else takes its frames. */
    suspend fun awaitEnd() {
        withTimeoutOrNull(if (system) END_WITHIN_MS else OWN_MS) { over.await() }
    }

    /** Draws nothing until the first page is there, or the wait is long enough to say so. To be called once the content is set. */
    fun hold() {
        val content = activity.findViewById<View>(android.R.id.content)
        val began = SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!ready && SystemClock.uptimeMillis() - began < HOLD_MS) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    // Some launches have no splash screen, and some phones don't hand it over.
                    if (system) content.postDelayed({ if (remove == null) finish() }, HANDED_WITHIN_MS)
                    return true
                }
            },
        )
        if (system) takeOver()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun takeOver() = activity.splashScreen.setOnExitAnimationListener { splash ->
        remove = splash::remove
        // Whatever happens to the frames, the app doesn't stay behind it.
        splash.postDelayed(::finish, END_WITHIN_MS)
        val settings = Notes.ready()?.settings?.settings?.value
        when {
            pace <= 0f -> finish()
            // Without the icon's own movement it is still a way into the app, and not a cut.
            quick || !ready || settings == null || !settings.launchAnimation || settings.lighterEffects || savesBattery() -> leave(splash, null)
            else -> leave(splash, settings.appIcon)
        }
    }

    /** Moves the splash away: with the movement of [moving], or as a plain fade. */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun leave(splash: SplashScreenView, moving: AppIcon?) {
        val icon = splash.iconView
        val ground = splash.background?.mutate()
        val density = splash.resources.displayMetrics.density
        icon?.cameraDistance = CAMERA * density * maxOf(icon?.width ?: 0, 1)
        // On time for a screen of 60 is on time enough.
        val screen = 1_000f / (splash.display?.refreshRate ?: 60f)
        val onTime = maxOf(screen, 1_000f / 60f) * 1.5f
        val handed = System.nanoTime()
        var last = 0L
        var ms = -1f
        Choreographer.getInstance().postFrameCallback(
            object : Choreographer.FrameCallback {
                override fun doFrame(now: Long) {
                    if (remove == null) return
                    val step = (now - last) / 1_000_000f
                    val first = last == 0L
                    last = now
                    if (ms >= 0f) {
                        // A late frame holds the movement back rather than having it jump.
                        ms += minOf(step, onTime) * pace
                    } else if (!first && (step < onTime || now - handed > STEADY_WITHIN_NANOS)) {
                        ms = 0f
                        lift()
                    }
                    if (ms >= if (moving != null) LEAVING_MS else FADE_MS) return finish()
                    if (ms > 0f) {
                        val at = moving?.leaving(ms)
                        val faded = 1f - ms / FADE_MS
                        ground?.alpha = ((at?.groundAlpha ?: faded) * 255).toInt()
                        icon?.alpha = at?.alpha ?: faded
                        if (at != null) icon?.run {
                            scaleX = at.scaleX
                            scaleY = at.scaleY
                            rotation = at.rotationZ
                            rotationY = at.rotationY
                            translationX = at.shiftX * density
                            translationY = at.shiftY * density
                        }
                    }
                    Choreographer.getInstance().postFrameCallback(this)
                }
            },
        )
    }

    private fun savesBattery() = (activity.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

    /** The app has the window to itself. Also called when the activity goes. */
    fun finish() {
        lift()
        remove?.invoke()
        remove = null
        // The last rows are still on their way up.
        activity.window.decorView.postDelayed({ over.complete(Unit) }, ROWS_MS)
    }

    private companion object {
        /** How long the splash may stay for the first page; after that the app says it is still opening. */
        const val HOLD_MS = 700L
        const val HANDED_WITHIN_MS = 700L
        const val END_WITHIN_MS = 1_500L

        /** About how long Sheaf's own opening takes. */
        const val OWN_MS = 700L
        const val ROWS_MS = 250L
        const val FADE_MS = 200f
        const val STEADY_WITHIN_NANOS = 50_000_000L
        const val CAMERA = 12f
    }
}

/** Has Android's next splash screen lie on the ground the app will have: it is drawn before any setting is read. */
internal suspend fun ComponentActivity.rememberSplashGround(settings: AppSettings) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val dynamic = settings.dynamicColor
    val black = settings.pureBlack
    val style = when (settings.theme) {
        ThemeMode.System -> if (dynamic) (if (black) R.style.Splash_Black else R.style.Splash) else if (black) R.style.Splash_Own_Black else R.style.Splash_Own
        ThemeMode.Light -> if (dynamic) R.style.Splash_Light else R.style.Splash_Own_Light
        ThemeMode.Dark -> if (black) R.style.Splash_Dark_Black else if (dynamic) R.style.Splash_Dark else R.style.Splash_Own_Dark
    }
    // Android keeps it by its name, across starts and updates, so it is only told of a change.
    val name = resources.getResourceEntryName(style)
    val told = withContext(Dispatchers.IO) { getSharedPreferences("launch", Context.MODE_PRIVATE).also { it.getString("splash", null) } }
    if (told.getString("splash", null) == name) return
    splashScreen.setSplashScreenTheme(style)
    told.edit().putString("splash", name).apply()
}
