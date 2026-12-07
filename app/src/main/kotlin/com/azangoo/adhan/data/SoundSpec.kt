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
        /** The default call. Re-pointed to the first Sibseiah recitation, the new bundled default. */
        val BUNDLED_ADHAN = SoundSpec(Kind.BUNDLED, "azan_sib_01")
        val BUNDLED_AZAN_SIB_01 = SoundSpec(Kind.BUNDLED, "azan_sib_01")
        val BUNDLED_AZAN_SIB_02 = SoundSpec(Kind.BUNDLED, "azan_sib_02")
        val BUNDLED_AZAN_SIB_03 = SoundSpec(Kind.BUNDLED, "azan_sib_03")
        val BUNDLED_AZAN_SIB_04 = SoundSpec(Kind.BUNDLED, "azan_sib_04")
        val BUNDLED_AZAN_SIB_05 = SoundSpec(Kind.BUNDLED, "azan_sib_05")
        val BUNDLED_AZAN_SIB_06 = SoundSpec(Kind.BUNDLED, "azan_sib_06")
        val BUNDLED_AZAN_SIB_07 = SoundSpec(Kind.BUNDLED, "azan_sib_07")
        val BUNDLED_AZAN_SIB_08 = SoundSpec(Kind.BUNDLED, "azan_sib_08")
        val BUNDLED_AZAN_SIB_09 = SoundSpec(Kind.BUNDLED, "azan_sib_09")
        val BUNDLED_AZAN_SIB_10 = SoundSpec(Kind.BUNDLED, "azan_sib_10")
        val BUNDLED_AZAN_SIB_11 = SoundSpec(Kind.BUNDLED, "azan_sib_11")
        val BUNDLED_AZAN_SIB_12 = SoundSpec(Kind.BUNDLED, "azan_sib_12")
        val BUNDLED_AZAN_SIB_13 = SoundSpec(Kind.BUNDLED, "azan_sib_13")
        val BUNDLED_AZAN_SIB_14 = SoundSpec(Kind.BUNDLED, "azan_sib_14")
        val BUNDLED_AZAN_SIB_15 = SoundSpec(Kind.BUNDLED, "azan_sib_15")
        val BUNDLED_AZAN_SIB_16 = SoundSpec(Kind.BUNDLED, "azan_sib_16")
        val BUNDLED_AZAN_SIB_17 = SoundSpec(Kind.BUNDLED, "azan_sib_17")
        val BUNDLED_AZAN_SIB_18 = SoundSpec(Kind.BUNDLED, "azan_sib_18")
        val BUNDLED_AZAN_SIB_19 = SoundSpec(Kind.BUNDLED, "azan_sib_19")
        val BUNDLED_AZAN_SIB_20 = SoundSpec(Kind.BUNDLED, "azan_sib_20")
        val BUNDLED_AZAN_SIB_21 = SoundSpec(Kind.BUNDLED, "azan_sib_21")
        val BUNDLED_AZAN_SIB_22 = SoundSpec(Kind.BUNDLED, "azan_sib_22")
        val BUNDLED_AZAN_SIB_23 = SoundSpec(Kind.BUNDLED, "azan_sib_23")
        val BUNDLED_AZAN_SIB_24 = SoundSpec(Kind.BUNDLED, "azan_sib_24")
        val BUNDLED_AZAN_SIB_25 = SoundSpec(Kind.BUNDLED, "azan_sib_25")
        val BUNDLED_AZAN_SIB_26 = SoundSpec(Kind.BUNDLED, "azan_sib_26")
        val BUNDLED_CHIME = SoundSpec(Kind.BUNDLED, "chime")
        val BUNDLED_BEEP = SoundSpec(Kind.BUNDLED, "beep")
        val SILENT = SoundSpec(Kind.SILENT)

        /** "No audio, only vibrate" - a per-prayer mode, not a playlist entry. */
        val VIBRATE_ONLY_SPEC = SoundSpec(Kind.VIBRATE_ONLY)

        /**
         * The picker entries, in display order: the 26 Sibseiah recitations, the two short alert
         * tones, then SILENT. The recitations are the low-bitrate MP3 the user supplies, so they are
         * bundled as-is rather than transcoded.
         */
        val bundledOptions = listOf(
            BUNDLED_AZAN_SIB_01,
            BUNDLED_AZAN_SIB_02,
            BUNDLED_AZAN_SIB_03,
            BUNDLED_AZAN_SIB_04,
            BUNDLED_AZAN_SIB_05,
            BUNDLED_AZAN_SIB_06,
            BUNDLED_AZAN_SIB_07,
            BUNDLED_AZAN_SIB_08,
            BUNDLED_AZAN_SIB_09,
            BUNDLED_AZAN_SIB_10,
            BUNDLED_AZAN_SIB_11,
            BUNDLED_AZAN_SIB_12,
            BUNDLED_AZAN_SIB_13,
            BUNDLED_AZAN_SIB_14,
            BUNDLED_AZAN_SIB_15,
            BUNDLED_AZAN_SIB_16,
            BUNDLED_AZAN_SIB_17,
            BUNDLED_AZAN_SIB_18,
            BUNDLED_AZAN_SIB_19,
            BUNDLED_AZAN_SIB_20,
            BUNDLED_AZAN_SIB_21,
            BUNDLED_AZAN_SIB_22,
            BUNDLED_AZAN_SIB_23,
            BUNDLED_AZAN_SIB_24,
            BUNDLED_AZAN_SIB_25,
            BUNDLED_AZAN_SIB_26,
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

    /** The files that actually ship in res/raw, one row per asset key. */
    private val table = mapOf(
        "azan_sib_01" to com.azangoo.adhan.R.raw.azan_sib_01,
        "azan_sib_02" to com.azangoo.adhan.R.raw.azan_sib_02,
        "azan_sib_03" to com.azangoo.adhan.R.raw.azan_sib_03,
        "azan_sib_04" to com.azangoo.adhan.R.raw.azan_sib_04,
        "azan_sib_05" to com.azangoo.adhan.R.raw.azan_sib_05,
        "azan_sib_06" to com.azangoo.adhan.R.raw.azan_sib_06,
        "azan_sib_07" to com.azangoo.adhan.R.raw.azan_sib_07,
        "azan_sib_08" to com.azangoo.adhan.R.raw.azan_sib_08,
        "azan_sib_09" to com.azangoo.adhan.R.raw.azan_sib_09,
        "azan_sib_10" to com.azangoo.adhan.R.raw.azan_sib_10,
        "azan_sib_11" to com.azangoo.adhan.R.raw.azan_sib_11,
        "azan_sib_12" to com.azangoo.adhan.R.raw.azan_sib_12,
        "azan_sib_13" to com.azangoo.adhan.R.raw.azan_sib_13,
        "azan_sib_14" to com.azangoo.adhan.R.raw.azan_sib_14,
        "azan_sib_15" to com.azangoo.adhan.R.raw.azan_sib_15,
        "azan_sib_16" to com.azangoo.adhan.R.raw.azan_sib_16,
        "azan_sib_17" to com.azangoo.adhan.R.raw.azan_sib_17,
        "azan_sib_18" to com.azangoo.adhan.R.raw.azan_sib_18,
        "azan_sib_19" to com.azangoo.adhan.R.raw.azan_sib_19,
        "azan_sib_20" to com.azangoo.adhan.R.raw.azan_sib_20,
        "azan_sib_21" to com.azangoo.adhan.R.raw.azan_sib_21,
        "azan_sib_22" to com.azangoo.adhan.R.raw.azan_sib_22,
        "azan_sib_23" to com.azangoo.adhan.R.raw.azan_sib_23,
        "azan_sib_24" to com.azangoo.adhan.R.raw.azan_sib_24,
        "azan_sib_25" to com.azangoo.adhan.R.raw.azan_sib_25,
        "azan_sib_26" to com.azangoo.adhan.R.raw.azan_sib_26,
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
