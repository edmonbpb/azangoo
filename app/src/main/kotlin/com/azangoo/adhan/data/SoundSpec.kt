package com.azangoo.adhan.data

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import java.util.UUID

/**
 * Where the sound for one prayer comes from. Encoded as a compact string so a pick made in
 * Settings survives a process kill and can be replayed by the alarm path without any extra state.
 *
 * Formats:
 *  - `bundled:<asset>`  a sound shipped in res/raw (no storage permission needed)
 *  - `ringtone:<uri>`   any URI RingtoneManager knows about (notification/alarm picker result)
 *  - `file:<uri>`       a document the user chose with the system picker (persistable URI)
 *  - `silent`           show the visual alert only
 */
data class SoundSpec(val kind: Kind, val value: String = "") {

    enum class Kind { BUNDLED, RINGTONE, FILE, SILENT, VIBRATE_ONLY }

    fun encode(): String = when (kind) {
        Kind.BUNDLED -> "bundled:$value"
        Kind.RINGTONE -> "ringtone:$value"
        Kind.FILE -> "file:$value"
        Kind.SILENT -> "silent"
        Kind.VIBRATE_ONLY -> "vibrateonly"
    }

    val isSilent: Boolean get() = kind == Kind.SILENT || kind == Kind.VIBRATE_ONLY

    /** True when this spec plays no audio: the caller should skip the player and vibrate instead. */
    val isVibrateOnly: Boolean get() = kind == Kind.VIBRATE_ONLY

    /** A stable id so RecyclerView can diff rows without comparing long URI strings. */
    val cacheKey: String get() = encode()

    companion object {
        val BUNDLED_ADHAN = SoundSpec(Kind.BUNDLED, "adhan")
        val BUNDLED_AZAN_QATAR = SoundSpec(Kind.BUNDLED, "azan_qatar")
        val BUNDLED_AZAN_SURAIHI = SoundSpec(Kind.BUNDLED, "azan_suraihi")
        val BUNDLED_AZAN_FOUAD = SoundSpec(Kind.BUNDLED, "azan_fouad")
        val BUNDLED_CHIME = SoundSpec(Kind.BUNDLED, "chime")
        val BUNDLED_BEEP = SoundSpec(Kind.BUNDLED, "beep")
        val SILENT = SoundSpec(Kind.SILENT)

        /** "No audio, only vibrate" - a per-prayer mode, not a playlist entry. */
        val VIBRATE_ONLY_SPEC = SoundSpec(Kind.VIBRATE_ONLY)

        /**
         * The picker entries, in display order: four recitations, two alert tones, SILENT last.
         *
         * Four is deliberate. The app ships one default call, three alternative recitations and two
         * short alert tones, so `res/raw` stays around 1.5 MB and the release APK fits comfortably
         * on a 1-2 GB device. The wider collections this list used to offer (twelve numbered adhans
         * and thirty-four Sibseiah recitations) added tens of megabytes for choices most users never
         * opened, so they are no longer shipped.
         */
        val bundledOptions = listOf(
            BUNDLED_ADHAN,
            BUNDLED_AZAN_QATAR,
            BUNDLED_AZAN_SURAIHI,
            BUNDLED_AZAN_FOUAD,
            BUNDLED_CHIME,
            BUNDLED_BEEP,
            SILENT
        )

        /**
         * A choice saved by an older build whose track is no longer shipped (a numbered adhan, the
         * Sibseiah set, or the Egypt recording) falls back to the default call. Resolving it to an
         * unknown asset would hand the media layer a resource id of 0 and play nothing at all.
         */
        fun decode(raw: String): SoundSpec = when {
            raw == "silent" -> SILENT
            raw == "vibrateonly" -> VIBRATE_ONLY_SPEC
            raw.startsWith("bundled:") -> {
                val asset = raw.removePrefix("bundled:")
                bundledOptions.firstOrNull { it.kind == Kind.BUNDLED && it.value == asset }
                    ?: BUNDLED_ADHAN
            }
            raw.startsWith("ringtone:") -> SoundSpec(Kind.RINGTONE, raw.removePrefix("ringtone:"))
            raw.startsWith("file:") -> SoundSpec(Kind.FILE, raw.removePrefix("file:"))
            else -> BUNDLED_ADHAN
        }

        fun fromRingtoneUri(uri: Uri?): SoundSpec =
            if (uri == null) SILENT else SoundSpec(Kind.RINGTONE, uri.toString())

        fun fromDocumentUri(uri: Uri?): SoundSpec =
            if (uri == null) BUNDLED_ADHAN else SoundSpec(Kind.FILE, uri.toString())

        fun randomDeviceSound(context: Context): SoundSpec {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            return if (uri == null) BUNDLED_CHIME else SoundSpec(Kind.RINGTONE, uri.toString())
        }

        fun newPickId(): String = UUID.randomUUID().toString()
    }
}

/**
 * Resolves a [SoundSpec] into something the media layer can play, and describes how loud it should
 * be. Kept free of MediaPlayer state so the UI can preview a sound without touching the alarm.
 */
object SoundResolver {

    /** The six files that actually ship in res/raw, one row per asset key. */
    private val table = mapOf(
        "adhan" to com.azangoo.adhan.R.raw.adhan,
        "azan_qatar" to com.azangoo.adhan.R.raw.azan_qatar,
        "azan_suraihi" to com.azangoo.adhan.R.raw.azan_suraihi,
        "azan_fouad" to com.azangoo.adhan.R.raw.azan_fouad,
        "chime" to com.azangoo.adhan.R.raw.chime,
        "beep" to com.azangoo.adhan.R.raw.beep
    )

    /** @return the raw resource id, or 0 when the spec is not a bundled asset. */
    fun bundledResId(context: Context, spec: SoundSpec): Int {
        if (spec.kind != SoundSpec.Kind.BUNDLED) return 0
        return table[spec.value] ?: 0
    }

    fun uriOf(spec: SoundSpec): Uri? = when (spec.kind) {
        SoundSpec.Kind.RINGTONE, SoundSpec.Kind.FILE -> runCatching { Uri.parse(spec.value) }.getOrNull()
        else -> null
    }

    /**
     * A `android.resource://` URI for a bundled sound, which is what a notification channel needs.
     * Returns null for silent or externally-sourced specs, and the caller then leaves the channel
     * sound untouched rather than pointing at a non-existent resource.
     */
    fun bundledUri(context: Context, spec: SoundSpec): Uri? {
        if (spec.kind == SoundSpec.Kind.SILENT) return null
        if (spec.kind != SoundSpec.Kind.BUNDLED) return uriOf(spec)
        val resId = bundledResId(context, spec)
        if (resId == 0) return null
        return Uri.parse(
            "${android.content.ContentResolver.SCHEME_ANDROID_RESOURCE}://" +
                "${context.packageName}/$resId"
        )
    }

    /** Alarm stream + the attributes that let it duck media and wake a locked device. */
    fun playbackAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun ringtoneModeName(spec: SoundSpec): String = when (spec.kind) {
        SoundSpec.Kind.BUNDLED -> "bundled"
        SoundSpec.Kind.RINGTONE -> "ringtone"
        SoundSpec.Kind.FILE -> "file"
        SoundSpec.Kind.SILENT -> "silent"
        SoundSpec.Kind.VIBRATE_ONLY -> "silent"
    }
}
