package com.azangoo.adhan.audio

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import com.azangoo.adhan.data.SoundResolver
import com.azangoo.adhan.data.SoundSpec

/**
 * Plays the Adhan. Deliberately the only place in the app that owns a MediaPlayer.
 *
 * Two properties matter for a Go device: the player is released eagerly (a leaked MediaPlayer holds
 * tens of MB of native memory on a 1-2 GB device), and the audio path is completely independent of
 * the display path, so a denied or restricted overlay permission can never silence the call.
 */
class AdhanPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var player: MediaPlayer? = null
    private var previewPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var startedAt = 0L
    private var maxSeconds = 0

    /** Resolved length of the current real playback in seconds; 0 until one has been reported. */
    var lastPlaybackSeconds: Int = 0
        private set

    private var volume = 1f
    private var onFinished: (() -> Unit)? = null
    private var fadingOut = false

    val isPlaying: Boolean get() = player?.isPlaying == true

    val isPreviewing: Boolean get() = previewPlayer?.isPlaying == true

    private val realStopTask = Runnable { finishAfterFade() }
    private val previewStopTask = Runnable { releasePreview() }
    private val fadeTasks = mutableListOf<Runnable>()

    /**
     * @param volumeOverride 0..1, or a negative value to follow the device alarm stream.
     * @param preferSpeaker route the sound to the built-in loudspeaker even when the audio stream
     *   otherwise lands on a headset or another output. A headset-user who flips this on deliberately
     *   moves the call to the speaker while the earbuds stay plugged in; harmless when no speaker
     *   exists (best effort, failures are ignored).
     */
    fun start(
        spec: SoundSpec,
        volumeOverride: Float = -1f,
        fadeSeconds: Int = FADE_SECONDS,
        preferSpeaker: Boolean = false,
        onFinished: () -> Unit
    ): Boolean {
        stop()
        lastPlaybackSeconds = 0
        if (spec.isSilent) {
            onFinished()
            return false
        }
        this.onFinished = onFinished

        val created = runCatching { buildPlayer(spec) }.getOrNull()
        if (created == null) {
            // A missing or unreadable user sound must not lose the reminder: fall back to the
            // bundled call, and only if that also fails report completion.
            val fallback = runCatching { buildPlayer(SoundSpec.BUNDLED_ADHAN) }.getOrNull()
                ?: run {
                    onFinished()
                    return false
                }
            player = fallback
        } else {
            player = created
        }

        val media = player ?: return false
        return try {
            volume = if (volumeOverride in 0f..1f) volumeOverride else 1f
            media.setVolume(volume, volume)
            runCatching { media.setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK) }
            if (preferSpeaker) routeToSpeaker(media)
            requestFocus()
            media.prepare()
            // The player must follow the real file, so its own length is the only source of the
            // stop time; a stream that cannot report one gets the small failsafe length instead.
            val reported = runCatching { media.duration }.getOrDefault(0)
            maxSeconds = AdhanDuration.playbackSeconds(reported)
            lastPlaybackSeconds = maxSeconds
            media.setOnCompletionListener { finishAfterFade() }
            media.setOnErrorListener { _, _, _ -> finishAfterFade(); true }
            media.start()
            startedAt = SystemClock.elapsedRealtime()
            media.isLooping = false
            mainHandler.postDelayed(
                realStopTask,
                (maxSeconds + AdhanDuration.FAILSAFE_SLACK_SECONDS) * 1000L
            )
            true
        } catch (error: Exception) {
            release()
            onFinished()
            false
        }
    }

    private fun buildPlayer(spec: SoundSpec): MediaPlayer {
        val media = MediaPlayer()
        try {
            media.setAudioAttributes(SoundResolver.playbackAttributes())
            when (spec.kind) {
                SoundSpec.Kind.BUNDLED -> {
                    val resId = SoundResolver.bundledResId(appContext, spec)
                    if (resId == 0) throw IllegalStateException("unknown bundled sound ${spec.value}")
                    val resources = appContext.resources
                    resources.openRawResourceFd(resId).use { fd ->
                        media.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                    }
                }
                SoundSpec.Kind.RINGTONE, SoundSpec.Kind.FILE -> {
                    val uri = SoundResolver.uriOf(spec) ?: throw IllegalStateException("no uri")
                    media.setDataSource(appContext, uri)
                }
                SoundSpec.Kind.SILENT, SoundSpec.Kind.VIBRATE_ONLY ->
                    throw IllegalStateException("no audio for this spec")
            }
            return media
        } catch (error: Exception) {
            runCatching { media.release() }
            throw error
        }
    }

    /**
     * Pins playback to the built-in loudspeaker when one is present, instead of following whatever
     * output the stream would otherwise use. Best effort: no speaker, a denied permission, or any
     * other failure is swallowed so the call still plays on the default output.
     */
    private fun routeToSpeaker(media: MediaPlayer) {
        runCatching {
            val speaker = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            if (speaker != null) media.setPreferredDevice(speaker)
        }
    }

    /**
     * A short, focus-free preview for the settings screen.
     * @param seconds >0 caps the preview at that length; 0 or negative plays the file to its real
     *   end (the [MediaPlayer] stops on its own completion, and the post delay is only a failsafe).
     * @param volumeOverride 0..1, or a negative value to follow the current stream volume.
     * @param onError called when playback fails asynchronously after this method returns.
     * @return true only when the preview was built, prepared and started successfully.
     */
    fun preview(
        spec: SoundSpec,
        seconds: Int = 8,
        volumeOverride: Float = -1f,
        onError: (() -> Unit)? = null
    ): Boolean {
        stopPreview()
        val media = runCatching { buildPlayer(spec) }.getOrNull() ?: return false
        previewPlayer = media
        return try {
            if (volumeOverride in 0f..1f) {
                media.setVolume(volumeOverride, volumeOverride)
            }
            media.setOnCompletionListener { releasePreview() }
            media.setOnErrorListener { _, _, _ ->
                releasePreview()
                onError?.invoke()
                true
            }
            media.prepare()
            media.start()
            startedAt = SystemClock.elapsedRealtime()
            if (seconds > 0) {
                maxSeconds = seconds
                lastPlaybackSeconds = seconds
                mainHandler.postDelayed(previewStopTask, seconds * 1000L)
            } else {
                // Play to the file's real end; onCompletion frees the player. Only the duration is
                // used to crop the progress bar and to schedule a failsafe stop well past the end.
                val durationMs = (runCatching { media.duration }.getOrDefault(0).toLong())
                    .takeIf { it > 0L } ?: FULL_PREVIEW_FAILSAKE_MS
                val secondsCount = (durationMs / 1000L).toInt().coerceAtLeast(1)
                maxSeconds = secondsCount
                lastPlaybackSeconds = secondsCount
                mainHandler.postDelayed(previewStopTask, durationMs + FAILSAFE_PREVIEW_SLACK_MS)
            }
            true
        } catch (error: Exception) {
            releasePreview()
            false
        }
    }

    /** Stops the current preview, if any, leaving the real Adhan untouched. */
    fun stopPreview() {
        mainHandler.removeCallbacks(previewStopTask)
        releasePreview()
    }

    fun stop() {
        mainHandler.removeCallbacks(realStopTask)
        mainHandler.removeCallbacks(previewStopTask)
        clearFadeTasks()
        onFinished = null
        release()
        releasePreview()
    }

    private fun clearFadeTasks() {
        fadeTasks.forEach { mainHandler.removeCallbacks(it) }
        fadeTasks.clear()
    }

    private fun finishAfterFade() {
        // The file ended on its own, so the failsafe stop that was counted from its reported length
        // is no longer needed; leaving it queued would fire a second fade on the next playback.
        mainHandler.removeCallbacks(realStopTask)
        if (fadingOut || player == null) return
        fadingOut = true
        val media = player ?: return
        val steps = 8
        val current = volume
        for (i in 1..steps) {
            val factor = 1f - i / steps.toFloat()
            val stepTask = Runnable {
                runCatching { media.setVolume(current * factor, current * factor) }
            }
            fadeTasks.add(stepTask)
            mainHandler.postDelayed(stepTask, (FADE_SECONDS * 1000L / steps) * i)
        }
        val finishTask = Runnable {
            fadeTasks.clear()
            release()
            val callback = onFinished
            onFinished = null
            callback?.invoke()
        }
        fadeTasks.add(finishTask)
        mainHandler.postDelayed(finishTask, FADE_SECONDS * 1000L + 120)
    }

    private fun release() {
        fadingOut = false
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        abandonFocus()
    }

    private fun releasePreview() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
    }

    private fun elapsedSeconds(): Double = (SystemClock.elapsedRealtime() - startedAt) / 1000.0

    /** Progress of whichever player is running: the settings preview or the real Adhan. */
    fun progress(): Float {
        val active = previewPlayer ?: player ?: return 0f
        if (maxSeconds <= 0 || !active.isPlaying) return 0f
        return (elapsedSeconds() / maxSeconds).toFloat().coerceIn(0f, 1f)
    }

    // ---- audio focus --------------------------------------------------------------------------

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(SoundResolver.playbackAttributes())
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(focusListener, mainHandler)
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusListener, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
        }
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusListener)
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            mainHandler.post {
                val callback = onFinished
                stop()
                callback?.invoke()
            }
        }
    }

    companion object {
        private const val FADE_SECONDS = 2

        /** Failsafe cap when a play-to-end preview cannot report a real duration. */
        private const val FULL_PREVIEW_FAILSAKE_MS = 15 * 60 * 1000L

        /** Padding added on top of a real duration for the play-to-end failsafe stop. */
        private const val FAILSAFE_PREVIEW_SLACK_MS = 2_000L
    }
}
