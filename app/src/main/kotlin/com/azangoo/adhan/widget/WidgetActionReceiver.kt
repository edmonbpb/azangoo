package com.azangoo.adhan.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.azangoo.adhan.Intents
import com.azangoo.adhan.alarm.AdhanService
import com.azangoo.adhan.data.ScheduleRepository
import com.azangoo.adhan.data.SettingsStore
import java.time.LocalDateTime

/**
 * The widget's only button entry point: mute the one next adhan, repaint now, or preview the sound.
 *
 * A broadcast receiver rather than an Activity, because a home-screen button must not open a screen.
 * Every action here is idempotent except the mute toggle, which is deliberately paired with the
 * exact instant it silences so one tap can never permanently silence every future prayer.
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            Intents.ACTION_WIDGET_TOGGLE_MUTE ->
                toggleMute(appContext, intent.getLongExtra(Intents.EXTRA_PRAYER_AT, 0L))
            Intents.ACTION_WIDGET_REFRESH -> WidgetUpdater.updateAll(appContext)
            Intents.ACTION_WIDGET_TEST_ADHAN -> previewAdhan(appContext)
            Intents.ACTION_WIDGET_ZIKR_INC -> {
                WidgetPrefs.incrementZikrCount(appContext)
                WidgetUpdater.updateAll(appContext)
            }
            Intents.ACTION_WIDGET_ZIKR_RESET -> {
                WidgetPrefs.resetZikrCount(appContext)
                WidgetUpdater.updateAll(appContext)
            }
            Intents.ACTION_WIDGET_TAQIB_INC -> {
                val prayer = currentTaqibPrayer(appContext)
                val target = ReligiousCalendar.taqibForPrayer(prayer).targetCount
                WidgetPrefs.incrementTaqibCount(appContext, target)
                WidgetUpdater.updateAll(appContext)
            }
            Intents.ACTION_WIDGET_TAQIB_RESET -> {
                WidgetPrefs.resetTaqibCount(appContext)
                WidgetUpdater.updateAll(appContext)
            }
            Intents.ACTION_WIDGET_TAQIB_NEXT -> {
                val prayer = currentTaqibPrayer(appContext)
                WidgetPrefs.cycleTaqibPrayer(appContext, prayer)
                WidgetUpdater.updateAll(appContext)
            }
            Intents.ACTION_WIDGET_TAQIB_SELECT -> {
                val prayerName = intent.getStringExtra(Intents.EXTRA_PRAYER)
                val prayer = WidgetMath.DAILY_FIVE.firstOrNull { it.name == prayerName }
                if (prayer != null) {
                    WidgetPrefs.selectTaqibPrayer(appContext, prayer)
                }
                WidgetUpdater.updateAll(appContext)
            }
            Intents.ACTION_WIDGET_D12_TAB -> {
                WidgetPrefs.setD12Tab(appContext, intent.getIntExtra(Intents.EXTRA_TAB, 0))
                WidgetUpdater.updateAll(appContext)
            }
            Intents.ACTION_WIDGET_PIN_COMPLETED -> WidgetUpdater.updateAll(appContext)
        }
    }

    private fun currentTaqibPrayer(appContext: Context): com.azangoo.adhan.core.Prayer {
        val schedule = ScheduleRepository.get(appContext)
        val now = LocalDateTime.now(schedule.zone())
        val next = runCatching { schedule.countdown(now)?.prayer }.getOrNull()
        val fallback = if (next != null && next in WidgetMath.DAILY_FIVE) next else com.azangoo.adhan.core.Prayer.FAJR
        return WidgetPrefs.selectedTaqibPrayer(appContext, fallback)
    }

    /**
     * [shownAt] is the instant the widget was displaying when the button was tapped. Using it means a
     * tap that lands a second after a prayer still silences the prayer the user saw, rather than
     * re-deriving "next" and muting tomorrow's Fajr. It falls back to a fresh read for a broadcast
     * that does not carry it.
     */
    private fun toggleMute(appContext: Context, shownAt: Long) {
        val settings = SettingsStore.get(appContext)
        val schedule = ScheduleRepository.get(appContext)
        // A card that has not been repainted since its prayer passed would carry an instant that is
        // already gone; muting it would be a tap with no effect. Anything but the future falls back
        // to a fresh read, which is also the path for a broadcast that carries no instant at all.
        val usable = shownAt > System.currentTimeMillis()
        val instant = if (usable) shownAt else {
            val next = runCatching { schedule.countdown(LocalDateTime.now(schedule.zone())) }.getOrNull()
                ?: run {
                    WidgetUpdater.updateAll(appContext)
                    return
                }
            next.at.atZone(schedule.zone()).toInstant().toEpochMilli()
        }
        settings.mutedPrayerEpochMillis =
            if (settings.mutedPrayerEpochMillis == instant) 0L else instant
        WidgetUpdater.updateAll(appContext)
    }

    private fun previewAdhan(appContext: Context) {
        if (AdhanService.Playing.active) {
            AdhanService.stop(appContext)
            WidgetUpdater.updateAll(appContext)
            return
        }
        val schedule = ScheduleRepository.get(appContext)
        val next = runCatching { schedule.countdown(LocalDateTime.now(schedule.zone())) }.getOrNull()
            ?: return
        runCatching { AdhanService.start(appContext, next.prayer, next.prayer.name.hashCode()) }
        WidgetUpdater.updateAll(appContext)
    }
}
