package com.azangoo.adhan.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.azangoo.adhan.App
import com.azangoo.adhan.Intents
import com.azangoo.adhan.R
import com.azangoo.adhan.alarm.AdhanService
import com.azangoo.adhan.core.Prayer
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import com.azangoo.adhan.ui.Fonts
import com.azangoo.adhan.ui.Skins
import com.azangoo.adhan.util.TimeFormat
import java.time.LocalDateTime

/**
 * A small, draggable next-prayer ticker drawn over other apps.
 *
 * This is the *only* place SYSTEM_ALERT_WINDOW is used, and it is an enhancement: if the user never
 * grants it, nothing else in the app changes. That inversion is what makes the Android 10
 * restriction a non-issue here - the overlay was never load-bearing, so the platform taking it away
 * cannot break a prayer alert.
 *
 * The window type is TYPE_APPLICATION_OVERLAY (API 26+, and this app's minSdk) with FLAG_NOT_FOCUSABLE
 * so the ticker can never swallow input from the app underneath it, and it is deliberately *not*
 * TYPE_APPLICATION_ADDED_ABove_LOCKSCREEN, which Android 10 ignores anyway.
 */
class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var view: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private var dragging = false
    private var touchOffsetX = 0f
    private var touchOffsetY = 0f
    private var startX = 0
    private var startY = 0

    private val ticker = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (!OverlayAccess.canDrawOverlays(this)) {
            // BootReceiver may race the permission state after an update; do not crash on it.
            stopSelf()
            return
        }
        addView()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Intents.ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == Intents.ACTION_REFRESH_OVERLAY) {
            render()
            return START_STICKY
        }
        if (view == null && OverlayAccess.canDrawOverlays(this)) addView()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        return START_STICKY
    }

    /**
     * The chosen app language, for a Service context which never sees AppCompat's per-Activity
     * wrapping. Falls back to this if the cast ever fails.
     */
    private fun l10n(): Context = runCatching {
        (applicationContext as App).localized()
    }.getOrElse { Fonts.withTypefaceScale(this, SettingsStore.get(this).fontSize) }

    /**
     * The same context, wearing the chosen skin and typeface.
     *
     * A Service never goes through LocalizedActivity, so without this the ticker would inflate
     * against the manifest theme and stay glass-coloured whichever skin the user picked. The theme
     * is applied to a fresh ContextThemeWrapper rather than the service itself so the language
     * wrapping from [l10n] survives underneath it.
     *
     * The text-size step is deliberately not applied here: [l10n] already returns
     * `App.localized()`, which folds it into the configuration. Scaling again would square the
     * multiplier and draw the ticker at 1.32x for a 1.15 step.
     */
    private fun themed(base: Context): Context = runCatching {
        val store = SettingsStore.get(this)
        androidx.appcompat.view.ContextThemeWrapper(
            base, Skins.theme(store.skin)
        ).apply {
            Fonts.overrideStyle(store.fontFamily)?.let {
                theme.applyStyle(it, true)
            }
        }
    }.getOrDefault(base)

    private fun addView() {
        val inflated = runCatching {
            LayoutInflater.from(themed(l10n())).inflate(R.layout.overlay_ticker, null)
        }.getOrNull() ?: return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = OverlaySettings.x
            y = OverlaySettings.y.coerceAtLeast(statusBarHeight())
        }
        view = inflated
        attachDrag(inflated, params)
        inflated.setOnClickListener { openMain() }
        runCatching { windowManager?.addView(inflated, params) }
            .onFailure {
                android.util.Log.w(TAG, "overlay refused", it)
                stopSelf()
            }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else 24
    }

    /**
     * Drag support writes the offset back to storage, because a ticker the user cannot move out of
     * the way of a game button is a ticker they uninstall.
     */
    private fun attachDrag(content: View, params: WindowManager.LayoutParams) {
        val touch = View.OnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = false
                    touchOffsetX = event.rawX
                    touchOffsetY = event.rawY
                    startX = params.x
                    startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchOffsetX
                    val dy = event.rawY - touchOffsetY
                    if (!dragging && kotlin.math.hypot(dx.toDouble(), dy.toDouble()) > TOUCH_SLOP) {
                        dragging = true
                    }
                    if (dragging) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        runCatching { windowManager?.updateViewLayout(content, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        OverlaySettings.save(params.x, params.y)
                        // Consumed as a drag: the click listener must not also fire.
                    } else {
                        content.performClick()
                    }
                    dragging = false
                    true
                }
                else -> false
            }
        }
        content.findViewById<View>(R.id.overlay_root)?.setOnTouchListener(touch)
            ?: content.setOnTouchListener(touch)
    }

    private fun render() {
        val text = view?.findViewById<TextView>(R.id.overlay_text) ?: return
        val ctx = l10n()
        if (AdhanService.Playing.active) {
            val prayer = AdhanService.Playing.prayer
            text.text = if (prayer == null) ctx.getString(R.string.overlay_playing_generic)
            else ctx.getString(R.string.overlay_playing, ctx.getString(labelOf(prayer)))
            return
        }
        val schedule = ScheduleRepository.get(this)
        val next = runCatching {
            schedule.countdown(LocalDateTime.now(schedule.zone()))
        }.getOrNull() ?: return
        text.text = ctx.getString(
            R.string.overlay_next,
            ctx.getString(labelOf(next.prayer)),
            TimeFormat.countdown(next.duration, ctx.resources.configuration.locales[0])
        )
    }

    private fun labelOf(prayer: Prayer): Int = when (prayer) {
        Prayer.FAJR -> R.string.fajr
        Prayer.SUNRISE -> R.string.sunrise
        Prayer.DHUHR -> R.string.dhuhr
        Prayer.ASR -> R.string.asr
        Prayer.MAGHRIB -> R.string.maghrib
        Prayer.ISHA -> R.string.isha
    }

    private fun openMain() {
        runCatching {
            // Harmless from a service: an overlay-hosting app already has the SAW grant that
            // Android 10 exempts from background-Activity-start limits.
            startActivity(Intents.main(this))
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        runCatching { view?.let { windowManager?.removeView(it) } }
        view = null
        isRunning = false
        instance = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "OverlayService"
        private const val REFRESH_MS = 1_000L
        private const val TOUCH_SLOP = 12.0

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var instance: OverlayService? = null

        /** Re-reads the countdown right now, e.g. when the Adhan starts and the ticker must say so. */
        fun refresh() {
            instance?.handler?.post { instance?.render() }
        }

        fun show(context: Context) {
            runCatching { context.startService(Intents.overlay(context, true)) }
                .onFailure { android.util.Log.w(TAG, "overlay could not start", it) }
        }

        fun hide(context: Context) {
            runCatching { context.startService(Intents.overlay(context, false)) }
        }
    }
}
