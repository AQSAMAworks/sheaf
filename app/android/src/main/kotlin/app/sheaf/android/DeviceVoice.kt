// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.sheaf.app.appStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.feature.editor.LevelMeter
import app.sheaf.feature.editor.MaxRecordingBytes
import app.sheaf.feature.editor.Playing
import app.sheaf.feature.editor.Recorded
import app.sheaf.feature.editor.RecordingNow
import app.sheaf.feature.editor.RecordingStart
import app.sheaf.feature.editor.SoundPlayer
import app.sheaf.feature.editor.VoiceRecorder
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Records the microphone into an AAC file, the kind every phone and computer plays: about 30 MB an hour. A service with a
 * notification keeps it going while the app is out of sight or the screen is off. Called on the main thread.
 */
internal class DeviceVoiceRecorder(private val context: Context, private val allow: suspend (List<String>) -> Boolean) : VoiceRecorder {
    override val now = MutableStateFlow<RecordingNow?>(null)

    private class Tape(val recorder: MediaRecorder, val file: File) {
        val meter = LevelMeter()
        var before = 0L
        var since = SystemClock.elapsedRealtime()
        var paused = false
        var full = false
        lateinit var listening: Job

        val elapsedMs: Long get() = before + if (paused) 0 else SystemClock.elapsedRealtime() - since
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tape: Tape? = null
    private val quiet by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { }
            .build()
    }

    override suspend fun start(): RecordingStart {
        if (!allow(listOf(Manifest.permission.RECORD_AUDIO))) return RecordingStart.Denied
        if (tape != null) return RecordingStart.Failed
        val folder = File(context.cacheDir, FOLDER)
        // From here to the end without a pause: a recording that has begun is always handed over or let go.
        // A name of its own: the last one may still be on its way into its note.
        val file = File(folder, "recording ${System.currentTimeMillis()}.m4a")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        val started = runCatching {
            folder.mkdirs()
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioChannels(1)
            recorder.setAudioSamplingRate(44_100)
            recorder.setAudioEncodingBitRate(64_000)
            recorder.setMaxFileSize(MaxRecordingBytes)
            recorder.setOutputFile(file.path)
            recorder.prepare()
            // Music and videos wait while someone speaks.
            audio.requestAudioFocus(quiet)
            recorder.start()
        }
        if (started.isFailure) {
            Log.w("Sheaf", "Recording didn't start: ${started.exceptionOrNull()?.javaClass?.name}")
            recorder.release()
            audio.abandonAudioFocusRequest(quiet)
            return RecordingStart.Failed
        }
        val made = Tape(recorder, file)
        tape = made
        recorder.setOnInfoListener { _, what, _ ->
            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING || what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) end()
        }
        recorder.setOnErrorListener { _, _, _ -> end() }
        now.value = RecordingNow(0, paused = false, recent = emptyList())
        made.listening = scope.launch {
            while (isActive) {
                delay(LISTEN_MS)
                if (!made.paused) made.meter.add((runCatching { recorder.maxAmplitude }.getOrDefault(0) / 32_767f).coerceIn(0f, 1f))
                show(made)
            }
        }
        // Without its notification the recording still goes on while the app is in front.
        runCatching { ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java)) }
        return RecordingStart.Started
    }

    /** The file being recorded into: a pause can be longer than what is left over is kept. */
    val file: File? get() = tape?.file

    private val audio get() = context.getSystemService(AudioManager::class.java)

    private fun show(tape: Tape) {
        if (this.tape === tape) now.value = RecordingNow(tape.elapsedMs, tape.paused, tape.meter.recent(), tape.full)
    }

    /** Asks whoever records to take the recording: it can't get longer, or the person said so outside the app. */
    fun end() {
        val tape = tape ?: return
        tape.full = true
        show(tape)
    }

    override fun pause() {
        val tape = tape?.takeIf { !it.paused } ?: return
        if (runCatching { tape.recorder.pause() }.isFailure) return
        tape.before = tape.elapsedMs
        tape.paused = true
        show(tape)
    }

    override fun resume() {
        val tape = tape?.takeIf { it.paused } ?: return
        if (runCatching { tape.recorder.resume() }.isFailure) return
        tape.since = SystemClock.elapsedRealtime()
        tape.paused = false
        show(tape)
    }

    override suspend fun finish(): Recorded? {
        val done = letGo() ?: return null
        // The file is all that is left of it, so it is read whatever happens to whoever asked.
        return withContext(NonCancellable + Dispatchers.IO) {
            // Stopping fails when nothing was heard yet, and leaves a file that is none.
            val stopped = runCatching { done.recorder.stop() }.isSuccess
            done.recorder.release()
            withContext(Dispatchers.Main) { now.value = null }
            val bytes = if (stopped || done.full) runCatching { done.file.readBytes() }.getOrNull() else null
            val length = length(done.file) ?: done.elapsedMs.takeIf { stopped }
            if (bytes == null || bytes.isEmpty() || length == null) {
                done.file.delete()
                null
            } else {
                Recorded(bytes, "audio/mp4", length, done.meter.levels()) { done.file.delete() }
            }
        }
    }

    override fun discard() {
        val done = letGo() ?: return
        runCatching { done.recorder.stop() }
        done.recorder.release()
        done.file.delete()
        now.value = null
    }

    private fun letGo(): Tape? {
        val done = tape ?: return null
        done.before = done.elapsedMs
        done.paused = true
        done.listening.cancel()
        tape = null
        audio.abandonAudioFocusRequest(quiet)
        // [RecordingService] sees that it is over and stops itself; stopped from here it might not have begun yet, which the
        // system takes for a fault.
        return done
    }

    private fun length(file: File): Long? = runCatching {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.path)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
        } finally {
            reader.release()
        }
    }.getOrNull()

    companion object {
        /** In the cache: what a crash leaves of a recording can't be played, and is cleared away with it. */
        const val FOLDER = "recordings"

        private const val LISTEN_MS = 50L
    }
}

/**
 * Says that the microphone is on for as long as it is, wherever the person is on the phone. The recording itself belongs to
 * [DeviceVoiceRecorder]; this lets the system know it is wanted.
 */
internal class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val recorder = Notes.ready()?.recorder
        if (intent?.action == ACTION_KEEP) {
            recorder?.end()
            return START_NOT_STICKY
        }
        // Promised to the system as the service was started, even if the recording is over by now.
        val now = recorder?.now?.value
        if (!announce(now?.paused == true, now?.elapsedMs ?: 0) || now == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch { recorder.now.map { it?.paused }.distinctUntilChanged().collect { paused -> if (paused == null) stopSelf() else announce(paused, recorder.now.value?.elapsedMs ?: 0) } }
        // Not started again on its own: there would be no recording to go on with.
        return START_NOT_STICKY
    }

    /** The app was swiped away: what was said so far is kept in the note. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Notes.ready()?.recorder?.end()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun announce(paused: Boolean, elapsedMs: Long): Boolean {
        val s: SheafStrings = appStrings(Notes.ready()?.settings?.settings?.value?.language ?: return false, Locale.getDefault().toLanguageTag())
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW).setName(s.recordVoice).setShowBadge(false).build(),
        )
        val back = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val keep = PendingIntent.getService(this, 1, Intent(this, RecordingService::class.java).setAction(ACTION_KEEP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_recording)
            .setContentTitle(if (paused) s.recordingPaused else s.recording)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setUsesChronometer(!paused)
            .setShowWhen(!paused)
            .setWhen(System.currentTimeMillis() - elapsedMs)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(back)
            .addAction(0, s.finishRecording, keep)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        return runCatching { ServiceCompat.startForeground(this, NOTIFICATION, notification, type) }.isSuccess
    }

    private companion object {
        const val CHANNEL = "recording"
        const val NOTIFICATION = 7
        const val ACTION_KEEP = "app.sheaf.action.KEEP_RECORDING"
    }
}

/** Plays a note's recordings. Falls silent for a call, another app's sound, or headphones pulled out. Called on the main thread. */
internal class DeviceSoundPlayer(private val context: Context) : SoundPlayer {
    override val now = MutableStateFlow<Playing?>(null)

    private var player: MediaPlayer? = null
    private var ready = false
    private var speed = 1f

    /** Where to start once the file is ready. */
    private var from = 0L

    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(sound)
        // Speech at half the loudness is speech unheard: it waits rather than play under another sound.
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { if (it < 0) pause() }
        .build()
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pause()
    }
    private var listening = false

    override fun play(key: String, path: String, fromMs: Long) {
        unload()
        from = fromMs
        now.value = Playing(key, playing = true, speed = speed)
        val made = MediaPlayer()
        player = made
        made.setAudioAttributes(sound)
        made.setOnPreparedListener {
            if (player !== it) return@setOnPreparedListener
            ready = true
            if (from > 0) it.seekTo(from, MediaPlayer.SEEK_CLOSEST)
            if (now.value?.playing == true) go()
        }
        made.setOnCompletionListener { if (player === it) stop() }
        made.setOnErrorListener { it, _, _ ->
            if (player === it) fail()
            true
        }
        runCatching {
            made.setDataSource(path)
            made.prepareAsync()
        }.onFailure { fail() }
    }

    private fun fail() {
        val was = now.value ?: return
        unload()
        now.value = was.copy(playing = false, failed = true)
    }

    private fun go() {
        val player = player ?: return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            now.value = now.value?.copy(playing = false)
            return
        }
        if (!listening) {
            ContextCompat.registerReceiver(context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            listening = true
        }
        // Setting a speed starts it, so only now; a phone that can't change the speed plays it as it is.
        runCatching { player.playbackParams = player.playbackParams.setSpeed(speed) }
        runCatching { player.start() }.onFailure { fail() }
    }

    override fun pause() {
        val was = now.value?.takeIf { it.playing } ?: return
        if (ready) runCatching { player?.pause() }
        now.value = was.copy(playing = false)
        hush()
    }

    override fun resume() {
        val was = now.value?.takeIf { !it.playing && !it.failed } ?: return
        now.value = was.copy(playing = true)
        if (ready) go()
    }

    override fun seek(ms: Long) {
        from = ms
        if (ready) runCatching { player?.seekTo(ms, MediaPlayer.SEEK_CLOSEST) }
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed
        val was = now.value ?: return
        now.value = was.copy(speed = speed)
        if (ready && was.playing) runCatching { player?.let { it.playbackParams = it.playbackParams.setSpeed(speed) } }
    }

    override fun stop() {
        unload()
        now.value = null
    }

    override fun positionMs(): Long = if (ready) runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: from else from

    private fun unload() {
        ready = false
        player?.release()
        player = null
        hush()
    }

    private fun hush() {
        audio.abandonAudioFocusRequest(focus)
        if (listening) runCatching { context.unregisterReceiver(unplugged) }
        listening = false
    }
}
