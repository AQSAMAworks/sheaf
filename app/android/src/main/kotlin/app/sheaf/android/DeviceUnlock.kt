// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.withResumed
import app.sheaf.core.designsystem.DeviceLock
import kotlinx.coroutines.CompletableDeferred

/**
 * The unlock being asked for, kept in the activity's ViewModel: the system's prompt stays up while the activity is made
 * again under it (rotation), and the new one waits for the same answer instead of asking twice.
 */
internal class PendingUnlock : ViewModel() {
    var request: CompletableDeferred<Boolean>? = null
        private set
    private var cancel: CancellationSignal? = null

    fun start(cancel: CancellationSignal? = null): CompletableDeferred<Boolean> = CompletableDeferred<Boolean>().also {
        request = it
        this.cancel = cancel
    }

    fun finish(passed: Boolean) {
        val asked = request ?: return
        request = null
        cancel = null
        asked.complete(passed)
    }

    /** The activity has gone for good, so no answer is coming. */
    override fun onCleared() {
        cancel?.cancel()
        finish(false)
    }
}

/**
 * The phone's own unlock, by the platform alone:
 *
 * - From Android 11 [BiometricPrompt] takes a fingerprint, a face or the screen's PIN in one sheet.
 * - Before that it couldn't be trusted to: Android 8 has no such prompt, Android 9's takes no PIN, and Android 10's
 *   mix of the two depends on the maker. The keyguard's own confirmation screen works on all three, and offers the
 *   fingerprint itself where there is one.
 *
 * `androidx.biometric` hides that same split behind a fragment; with one use here it doesn't earn a dependency.
 *
 * Made with its activity: it registers for a result, which has to happen before the activity starts.
 */
internal class DeviceUnlock(private val activity: ComponentActivity, private val pending: () -> PendingUnlock) : DeviceLock {
    private val keyguard get() = activity.getSystemService(KeyguardManager::class.java)
    private val confirm = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        pending().finish(it.resultCode == Activity.RESULT_OK)
    }

    override val available: Boolean get() = keyguard.isDeviceSecure

    /** Whether the system is asking right now. */
    val asking: Boolean get() = pending().request != null

    /** Opened locked notes on the screen now; two for a moment while one takes the other's place. */
    var lockedShown by mutableIntStateOf(0)
        private set

    override fun showsLocked(shown: Boolean) {
        lockedShown += if (shown) 1 else -1
    }

    override suspend fun unlock(reason: String): Boolean {
        if (!available) return false
        // The prompt is refused to an activity that isn't in front yet.
        activity.lifecycle.withResumed { }
        val waiting = pending()
        waiting.request?.let { return it.await() }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) prompt(waiting, reason) else keyguardScreen(waiting, reason)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun prompt(waiting: PendingUnlock, reason: String): Boolean {
        val cancel = CancellationSignal()
        val request = waiting.start(cancel)
        val answer = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = waiting.finish(true)

            // Cancelled, too many tries, no hardware: all of them end the asking. A finger it didn't know doesn't.
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = waiting.finish(false)
        }
        runCatching {
            BiometricPrompt.Builder(activity)
                .setTitle(reason)
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
                .setConfirmationRequired(false)
                .build()
                .authenticate(cancel, activity.mainExecutor, answer)
        }.onFailure { waiting.finish(false) }
        return request.await()
    }

    @Suppress("DEPRECATION")
    private suspend fun keyguardScreen(waiting: PendingUnlock, reason: String): Boolean {
        val intent = keyguard.createConfirmDeviceCredentialIntent(reason, null) ?: return false
        val request = waiting.start()
        runCatching { confirm.launch(intent) }.onFailure { waiting.finish(false) }
        return request.await()
    }
}

/**
 * Keeps the app's picture out of recent apps while the app lock is on or a locked note is open. Android 13 can do just
 * that, and leaves the person free to take screenshots. Before it the only way is to mark the window secure, which
 * stops screenshots and screen sharing too; the settings say so.
 */
internal fun Activity.hideInRecents(hide: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        setRecentsScreenshotEnabled(!hide)
    } else if (hide) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
