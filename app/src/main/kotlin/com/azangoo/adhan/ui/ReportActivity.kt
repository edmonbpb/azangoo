package com.azangoo.adhan.ui

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.widget.Button
import com.azangoo.adhan.App
import com.azangoo.adhan.BuildConfig
import com.azangoo.adhan.R
import com.azangoo.adhan.data.Diagnostics
import com.azangoo.adhan.data.ReportClient
import com.azangoo.adhan.databinding.ActivityReportBinding
import com.azangoo.adhan.util.TimeFormat

/**
 * The bug report and suggestion form.
 *
 * The draft survives a `recreate()` (the night-mode flip [LocalizedActivity] triggers) and process
 * death through [onSaveInstanceState]; a plain rotation does not need it, because orientation is in
 * this activity's `configChanges` and the fields are never re-inflated. View state is not relied on:
 * the text is written and read explicitly, so it comes back even when Android skips the view save.
 */
class ReportActivity : LocalizedActivity() {

    private lateinit var binding: ActivityReportBinding
    private val client = ReportClient()
    private val handler = Handler(Looper.getMainLooper())

    private var type = ReportClient.Type.SUGGESTION
    private var inFlight = false

    /** What the mailto fallback writes out: the draft as it was when the send failed. */
    private var unsent: ReportClient.Draft? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReportBinding.inflate(layoutInflater)
        setContentView(binding.root)

        type = typeOf(savedInstanceState?.getString(STATE_TYPE))
        val text = savedInstanceState?.getString(STATE_TEXT).orEmpty()

        binding.buttonBack.setOnClickListener { finish() }
        binding.buttonTypeBug.setOnClickListener { selectType(ReportClient.Type.BUG) }
        binding.buttonTypeSuggestion.setOnClickListener { selectType(ReportClient.Type.SUGGESTION) }
        binding.buttonSend.setOnClickListener { send() }
        binding.buttonSendEmail.setOnClickListener { openMail() }
        // The filled send button sits on colorPrimary, whose ink is azTextOnPrimary - a different
        // role from the toolbar band's azToolbarInk, which is why it is set here and not in XML.
        binding.buttonSend.setTextColor(themeColor(R.attr.azTextOnPrimary, Color.WHITE))

        binding.editReport.setText(text)
        binding.editReport.setSelection(binding.editReport.text?.length ?: 0)
        binding.editReport.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (s == null) return
                unsent = null
                render()
            }
        })
        if (savedInstanceState?.getBoolean(STATE_IN_FLIGHT) == true) reloadAfterRecreate()
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_TEXT, rawText())
        outState.putString(STATE_TYPE, type.wire)
        outState.putBoolean(STATE_IN_FLIGHT, inFlight)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        client.shutdown()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /**
     * A recreate during a send leaves a request that no longer has a listener, and the button would
     * stay locked. The new instance owns a different client, so it starts clean and says so.
     */
    private fun reloadAfterRecreate() {
        inFlight = false
        binding.textStatus.setText(R.string.report_interrupted)
        binding.textStatus.visibility = View.VISIBLE
        unsent = ReportClient.Draft(type, client.trimText(rawText()))
    }

    private fun selectType(next: ReportClient.Type) {
        if (type == next) return
        type = next
        render()
    }

    private fun rawText(): String = binding.editReport.text?.toString().orEmpty()

    /**
     * Paints the two type rows and the send button. Absolute rather than diffed, the same way
     * MainActivity applies a layout style: both buttons are drawn on every call, so "bug then
     * suggestion" restores the first row instead of leaving it filled forever.
     */
    private fun render() {
        paint(binding.buttonTypeBug, type == ReportClient.Type.BUG)
        paint(binding.buttonTypeSuggestion, type == ReportClient.Type.SUGGESTION)
        binding.textCounter.text = counter(rawText().length)
        binding.buttonSend.isEnabled = !inFlight && rawText().isNotBlank()
        binding.buttonSend.setText(if (inFlight) R.string.report_sending else R.string.report_send)
    }

    /** The chosen type keeps the row shape every button on this app has; the other one loses it. */
    private fun paint(button: Button, selected: Boolean) {
        button.setBackgroundResource(if (selected) buttonDrawable() else 0)
        button.setTextColor(
            if (selected) themeColor(android.R.attr.textColorPrimary)
            else themeColor(android.R.attr.textColorSecondary, Color.GRAY)
        )
    }

    private fun buttonDrawable(): Int {
        val value = TypedValue()
        return if (theme.resolveAttribute(R.attr.azButton, value, true)) value.resourceId else 0
    }

    private fun themeColor(attr: Int, fallback: Int = Color.BLACK): Int {
        val value = TypedValue()
        return if (theme.resolveAttribute(attr, value, true)) value.data else fallback
    }

    /**
     * Raw length, not the trimmed one: the field's own 4000 cap counts what is typed, so a counter
     * that reported the trimmed draft would let the field hold text the send would never carry.
     */
    private fun counter(length: Int): String = getString(
        R.string.report_counter,
        TimeFormat.toArabicIndicDigits(length.toString(), App.locale()),
        TimeFormat.toArabicIndicDigits(ReportClient.MAX_TEXT.toString(), App.locale())
    )

    private fun send() {
        if (inFlight) return
        val draft = ReportClient.Draft(type, client.trimText(rawText()))
        if (draft.text.isBlank()) return
        val diagnostics = Diagnostics.block(this)
        val payload = client.buildPayload(draft, BuildConfig.VERSION_NAME, client.deviceLabel(), diagnostics)
        inFlight = true
        unsent = draft
        hideStatus()
        render()
        client.post(payload) { result ->
            handler.post {
                if (isFinishing || isDestroyed) return@post
                inFlight = false
                onResult(draft, result)
            }
        }
    }

    private fun onResult(draft: ReportClient.Draft, result: ReportClient.Result) {
        if (result == ReportClient.Result.Ok) {
            binding.editReport.setText("")
            unsent = null
        } else {
            unsent = draft
        }
        binding.textStatus.setText(
            when (result) {
                ReportClient.Result.Ok -> R.string.report_sent
                ReportClient.Result.TooLong -> R.string.report_too_long
                ReportClient.Result.RateLimited -> R.string.report_rate_limited
                ReportClient.Result.Rejected -> R.string.report_rejected
                ReportClient.Result.Offline -> R.string.report_offline
                ReportClient.Result.ServerError -> R.string.report_server_error
            }
        )
        binding.textStatus.visibility = View.VISIBLE
        // The email fallback is the way out whenever the server could not take the report: offline,
        // a rate limit, or a server error all hand the same draft to a mail app. A code the upload
        // could not reach or a rejected/too-long client report are not offered that route.
        binding.buttonSendEmail.visibility =
            if (result == ReportClient.Result.Offline ||
                result == ReportClient.Result.ServerError ||
                result == ReportClient.Result.RateLimited
            ) View.VISIBLE else View.GONE
        render()
    }

    private fun hideStatus() {
        binding.textStatus.visibility = View.GONE
        binding.buttonSendEmail.visibility = View.GONE
    }

    /**
     * The offline fallback: hand the same draft to a mail app.
     *
     * The address is one resource so it can be replaced in one place; until then it is the
     * placeholder, which is why this is a fallback and not the primary route.
     */
    private fun openMail() {
        val draft = unsent ?: ReportClient.Draft(type, client.trimText(rawText()))
        if (draft.text.isBlank()) return
        val subject = getString(R.string.report_mail_subject, getString(typeLabel(draft.type)))
        val mailto = Uri.parse(
            "mailto:" + getString(R.string.support_email) +
                "?subject=" + Uri.encode(subject) +
                "&body=" + Uri.encode(draft.text)
        )
        val opened = runCatching { startActivity(Intent(Intent.ACTION_SENDTO, mailto)) }.isSuccess
        if (!opened) {
            binding.textStatus.setText(R.string.report_no_mail_app)
            binding.textStatus.visibility = View.VISIBLE
            binding.buttonSendEmail.visibility = View.GONE
        }
    }

    private fun typeLabel(type: ReportClient.Type): Int = when (type) {
        ReportClient.Type.BUG -> R.string.report_type_bug
        ReportClient.Type.SUGGESTION -> R.string.report_type_suggestion
    }

    private fun typeOf(wire: String?): ReportClient.Type =
        if (wire == ReportClient.Type.BUG.wire) ReportClient.Type.BUG
        else ReportClient.Type.SUGGESTION

    private companion object {
        const val STATE_TEXT = "report_text"
        const val STATE_TYPE = "report_type"
        const val STATE_IN_FLIGHT = "report_in_flight"
    }
}
