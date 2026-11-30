package com.azangoo.adhan.data

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import java.util.Locale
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

    enum class Kind { BUNDLED, RINGTONE, FILE, SILENT }

    fun encode(): String = when (kind) {
        Kind.BUNDLED -> "bundled:$value"
        Kind.RINGTONE -> "ringtone:$value"
        Kind.FILE -> "file:$value"
        Kind.SILENT -> "silent"
    }

    val isSilent: Boolean get() = kind == Kind.SILENT

    /** A stable id so RecyclerView can diff rows without comparing long URI strings. */
    val cacheKey: String get() = encode()

    companion object {
        val BUNDLED_ADHAN = SoundSpec(Kind.BUNDLED, "adhan")
        val BUNDLED_AZAN_QATAR = SoundSpec(Kind.BUNDLED, "azan_qatar")
        val BUNDLED_AZAN_SURAIHI = SoundSpec(Kind.BUNDLED, "azan_suraihi")
        val BUNDLED_AZAN_FOUAD = SoundSpec(Kind.BUNDLED, "azan_fouad")
        val BUNDLED_AZAN_HARAK = SoundSpec(Kind.BUNDLED, "azan_harak")
        val BUNDLED_AZAN_01 = SoundSpec(Kind.BUNDLED, "azan_01")
        val BUNDLED_AZAN_02 = SoundSpec(Kind.BUNDLED, "azan_02")
        val BUNDLED_AZAN_03 = SoundSpec(Kind.BUNDLED, "azan_03")
        val BUNDLED_AZAN_04 = SoundSpec(Kind.BUNDLED, "azan_04")
        val BUNDLED_AZAN_05 = SoundSpec(Kind.BUNDLED, "azan_05")
        val BUNDLED_AZAN_06 = SoundSpec(Kind.BUNDLED, "azan_06")
        val BUNDLED_AZAN_07 = SoundSpec(Kind.BUNDLED, "azan_07")
        val BUNDLED_AZAN_08 = SoundSpec(Kind.BUNDLED, "azan_08")
        val BUNDLED_AZAN_09 = SoundSpec(Kind.BUNDLED, "azan_09")
        val BUNDLED_AZAN_10 = SoundSpec(Kind.BUNDLED, "azan_10")
        val BUNDLED_AZAN_11 = SoundSpec(Kind.BUNDLED, "azan_11")
        val BUNDLED_AZAN_12 = SoundSpec(Kind.BUNDLED, "azan_12")
        val BUNDLED_CHIME = SoundSpec(Kind.BUNDLED, "chime")
        val BUNDLED_BEEP = SoundSpec(Kind.BUNDLED, "beep")
        val SILENT = SoundSpec(Kind.SILENT)

        /**
         * The Sibseiah tracks, numbered 01..34.
         *
         * The downloaded collection had 35 files, but its fifth was a byte-identical duplicate of
         * its fourth (same SHA-256), so offering it would have put one recitation in the picker
         * twice under two labels. It is dropped and the rest shift down, which keeps the numbering
         * contiguous and keeps [SoundResolver.bundledResId]'s positional lookup correct.
         */
        val sibOptions: List<SoundSpec>
            get() = (1..34).map {
                SoundSpec(Kind.BUNDLED, String.format(Locale.ROOT, "azan_sib_%02d", it))
            }

        fun sibIndex(value: String): Int? =
            Regex("azan_sib_(\\d{2})").matchEntire(value)
                ?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { it in 1..34 }

        /**
         * The picker entries, in display order: the Qatami adhan, Qatar, Suraihi and Fouad, the
         * thirty-four numbered Sib recordings, Harak, the twelve numbered adhans, then chime and
         * beep, followed by SILENT last.
         */
        val bundledOptions = listOf(
            BUNDLED_ADHAN,
            BUNDLED_AZAN_QATAR,
            BUNDLED_AZAN_SURAIHI,
            BUNDLED_AZAN_FOUAD
        ) + sibOptions + listOf(
            BUNDLED_AZAN_HARAK,
            BUNDLED_AZAN_01,
            BUNDLED_AZAN_02,
            BUNDLED_AZAN_03,
            BUNDLED_AZAN_04,
            BUNDLED_AZAN_05,
            BUNDLED_AZAN_06,
            BUNDLED_AZAN_07,
            BUNDLED_AZAN_08,
            BUNDLED_AZAN_09,
            BUNDLED_AZAN_10,
            BUNDLED_AZAN_11,
            BUNDLED_AZAN_12,
            BUNDLED_CHIME,
            BUNDLED_BEEP,
            SILENT
        )

        fun decode(raw: String): SoundSpec = when {
            raw == "silent" -> SILENT
            raw == "bundled:azan_sib" -> SoundSpec(Kind.BUNDLED, "azan_sib_01")
            raw.startsWith("bundled:") -> SoundSpec(Kind.BUNDLED, raw.removePrefix("bundled:"))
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

    private val sibResources = listOf(
        com.azangoo.adhan.R.raw.azan_sib_01,
        com.azangoo.adhan.R.raw.azan_sib_02,
        com.azangoo.adhan.R.raw.azan_sib_03,
        com.azangoo.adhan.R.raw.azan_sib_04,
        com.azangoo.adhan.R.raw.azan_sib_05,
        com.azangoo.adhan.R.raw.azan_sib_06,
        com.azangoo.adhan.R.raw.azan_sib_07,
        com.azangoo.adhan.R.raw.azan_sib_08,
        com.azangoo.adhan.R.raw.azan_sib_09,
        com.azangoo.adhan.R.raw.azan_sib_10,
        com.azangoo.adhan.R.raw.azan_sib_11,
        com.azangoo.adhan.R.raw.azan_sib_12,
        com.azangoo.adhan.R.raw.azan_sib_13,
        com.azangoo.adhan.R.raw.azan_sib_14,
        com.azangoo.adhan.R.raw.azan_sib_15,
        com.azangoo.adhan.R.raw.azan_sib_16,
        com.azangoo.adhan.R.raw.azan_sib_17,
        com.azangoo.adhan.R.raw.azan_sib_18,
        com.azangoo.adhan.R.raw.azan_sib_19,
        com.azangoo.adhan.R.raw.azan_sib_20,
        com.azangoo.adhan.R.raw.azan_sib_21,
        com.azangoo.adhan.R.raw.azan_sib_22,
        com.azangoo.adhan.R.raw.azan_sib_23,
        com.azangoo.adhan.R.raw.azan_sib_24,
        com.azangoo.adhan.R.raw.azan_sib_25,
        com.azangoo.adhan.R.raw.azan_sib_26,
        com.azangoo.adhan.R.raw.azan_sib_27,
        com.azangoo.adhan.R.raw.azan_sib_28,
        com.azangoo.adhan.R.raw.azan_sib_29,
        com.azangoo.adhan.R.raw.azan_sib_30,
        com.azangoo.adhan.R.raw.azan_sib_31,
        com.azangoo.adhan.R.raw.azan_sib_32,
        com.azangoo.adhan.R.raw.azan_sib_33,
        com.azangoo.adhan.R.raw.azan_sib_34
    )

    /** @return the raw resource id, or 0 when the spec is not a bundled asset. */
    fun bundledResId(context: Context, spec: SoundSpec): Int {
        if (spec.kind != SoundSpec.Kind.BUNDLED) return 0
        SoundSpec.sibIndex(spec.value)?.let { return sibResources[it - 1] }
        val table = mapOf(
            "adhan" to com.azangoo.adhan.R.raw.adhan,
            "azan_qatar" to com.azangoo.adhan.R.raw.azan_qatar,
            "azan_suraihi" to com.azangoo.adhan.R.raw.azan_suraihi,
            "azan_fouad" to com.azangoo.adhan.R.raw.azan_fouad,
            "azan_harak" to com.azangoo.adhan.R.raw.azan_harak,
            "azan_01" to com.azangoo.adhan.R.raw.azan_01,
            "azan_02" to com.azangoo.adhan.R.raw.azan_02,
            "azan_03" to com.azangoo.adhan.R.raw.azan_03,
            "azan_04" to com.azangoo.adhan.R.raw.azan_04,
            "azan_05" to com.azangoo.adhan.R.raw.azan_05,
            "azan_06" to com.azangoo.adhan.R.raw.azan_06,
            "azan_07" to com.azangoo.adhan.R.raw.azan_07,
            "azan_08" to com.azangoo.adhan.R.raw.azan_08,
            "azan_09" to com.azangoo.adhan.R.raw.azan_09,
            "azan_10" to com.azangoo.adhan.R.raw.azan_10,
            "azan_11" to com.azangoo.adhan.R.raw.azan_11,
            "azan_12" to com.azangoo.adhan.R.raw.azan_12,
            "chime" to com.azangoo.adhan.R.raw.chime,
            "beep" to com.azangoo.adhan.R.raw.beep
        )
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
    }
}
