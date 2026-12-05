package com.azangoo.adhan.data

import android.os.Build
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * The one network door the report form uses: a small JSON POST to the Worker that stores reports.
 *
 * The screen has to tell the user *why* a send failed - "wait a minute" is a different instruction
 * from "check your text" - so the Worker's status code is kept as a named [Result] instead of a
 * boolean. A connection that never opened is [Result.Offline]; a code the Worker does not use is
 * [Result.ServerError], because from here those are the same thing: try again later.
 *
 * Everything runs on one daemon thread, exactly like [CitySearchOnline], so a hung connection
 * cannot outlive the process and a second send always cancels the first.
 */
class ReportClient {

    enum class Type(val wire: String) {
        BUG("bug"),
        SUGGESTION("suggestion")
    }

    data class Draft(val type: Type, val text: String)

    sealed class Result {
        object Ok : Result()
        object TooLong : Result()
        object RateLimited : Result()
        object Rejected : Result()
        object Offline : Result()
        object ServerError : Result()
    }

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "report-post").apply { isDaemon = true }
    }
    private var inFlight: Future<*>? = null

    /**
     * Compact JSON with the four keys the Worker requires, plus a diagnostics block when the caller
     * has one. The fifth key is omitted rather than sent empty, because an old caller - or a
     * snapshot that failed to build - should produce exactly the payload the Worker already accepts.
     * Built here so escaping is never hand-rolled.
     */
    fun buildPayload(draft: Draft, appVersion: String, device: String, diagnostics: String): String {
        val base = JSONObject()
            .put("type", draft.type.wire)
            .put("text", draft.text)
            .put("app_version", appVersion)
            .put("device", device)
        var extra = if (diagnostics.isBlank()) "" else diagnostics.take(DiagnosticsFormat.MAX_BLOCK)
        // The relay measures UTF-8 bytes, not characters: escaping can triple a block that looked
        // small in the form. Shrink the diagnostics first so the user's own words are never cut.
        while (extra.isNotEmpty()) {
            base.put("diagnostics", extra)
            val encoded = base.toString()
            if (encoded.toByteArray(Charsets.UTF_8).size <= MAX_WIRE_BYTES) return encoded
            base.remove("diagnostics")
            extra = if (extra.length <= MIN_DIAGNOSTICS) "" else shrinkToLine(extra.take(extra.length / 2))
        }
        return base.toString()
    }

    /** Drops a possibly half-cut last line so the block never ends mid-entry. */
    private fun shrinkToLine(text: String): String {
        val cut = text.lastIndexOf('\n')
        return if (cut > 0) text.substring(0, cut) else text
    }

    /** Kept so a caller with nothing to attach still sends the original four-key body. */
    fun buildPayload(draft: Draft, appVersion: String, device: String): String =
        buildPayload(draft, appVersion, device, "")

    fun deviceLabel(): String =
        deviceLabel("${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}")

    /** The pure half of [deviceLabel]: collapse the whitespace a model name may carry, then cap. */
    fun deviceLabel(raw: String): String =
        raw.replace(WHITESPACE, " ").trim().take(MAX_DEVICE)

    /**
     * What actually goes on the wire.
     *
     * The cap is 4000 rather than the Worker's 8000 because the form's counter says 4000: a field
     * that visually accepts more text than it sends would silently drop the end of a report. Blank
     * runs collapse to one blank line, which is the only whitespace a reader of the report misses.
     */
    fun trimText(raw: String): String {
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val collapsed = BLANK_RUN.replace(normalized, "\n\n").trim()
        return if (collapsed.length <= MAX_TEXT) collapsed else collapsed.substring(0, MAX_TEXT)
    }

    /**
     * Starts a send, cancelling the previous one.
     *
     * [callback] runs on the worker thread, so the caller posts to the main thread itself.
     */
    fun post(payload: String, callback: (Result) -> Unit) {
        inFlight?.cancel(true)
        if (executor.isShutdown) return
        inFlight = executor.submit {
            val result = runCatching { request(payload) }
                .getOrElse { if (it is IOException) Result.Offline else Result.ServerError }
            if (!Thread.currentThread().isInterrupted) callback(result)
        }
    }

    fun cancel() {
        inFlight?.cancel(true)
        inFlight = null
    }

    fun shutdown() {
        cancel()
        executor.shutdownNow()
    }

    private fun request(payload: String): Result {
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            return mapStatus(connection.responseCode)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    /** Status code to outcome. Pure on purpose: the mapping is testable with no socket at all. */
    fun mapStatus(code: Int): Result = when (code) {
        in 200..299 -> Result.Ok
        413 -> Result.TooLong
        429 -> Result.RateLimited
        400 -> Result.Rejected
        else -> Result.ServerError
    }

    companion object {
        private const val ENDPOINT = "https://azangoo-reports.sbedmon13379.workers.dev/"
        private const val TIMEOUT_MS = 8_000

        /** Matches the counter on the form, and leaves half the Worker's 8000 for its own margins. */
        const val MAX_TEXT = 4000

        const val MAX_DEVICE = 120

        /** The relay's body cap is 32768 bytes; stay well under it for headers and escaping slack. */
        const val MAX_WIRE_BYTES = 30000

        /** Below this, a diagnostics block tells the reader nothing, so it is dropped entirely. */
        private const val MIN_DIAGNOSTICS = 400

        private val WHITESPACE = Regex("\\s+")
        private val BLANK_RUN = Regex("\n(?:[ \t]*\n)+")
    }
}
