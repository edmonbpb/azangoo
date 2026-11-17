package com.azangoo.adhan.ui

import com.azangoo.adhan.R

/**
 * The one place a key from `assets/events.csv` becomes a real string resource.
 *
 * The mapping is written out as an explicit `when` rather than looked up by name at runtime,
 * because a lookup by name (`getIdentifier`, reflection) fails silently the moment a key is
 * renamed or dropped: the screen would show a blank line and no build would complain. Here a
 * missing key is a compile error instead, so the table in the CSV and the strings in the
 * project can only drift apart by being edited together.
 */
object CalendarText {

    /** Title resource for an occasion key, or `0` when the key is unknown. */
    fun titleRes(key: String): Int = when (key) {
        "event_nowruz_1" -> R.string.event_nowruz_1
        "event_nowruz_2" -> R.string.event_nowruz_2
        "event_nowruz_3" -> R.string.event_nowruz_3
        "event_nowruz_4" -> R.string.event_nowruz_4
        "event_republic" -> R.string.event_republic
        "event_nature" -> R.string.event_nature
        "event_khomeini" -> R.string.event_khomeini
        "event_khordad15" -> R.string.event_khordad15
        "event_bahman22" -> R.string.event_bahman22
        "event_oil" -> R.string.event_oil
        "event_muharram_1" -> R.string.event_muharram_1
        "event_tasua" -> R.string.event_tasua
        "event_ashura" -> R.string.event_ashura
        "event_arbaeen" -> R.string.event_arbaeen
        "event_safar_28" -> R.string.event_safar_28
        "event_rabi1_8" -> R.string.event_rabi1_8
        "event_rabi1_17" -> R.string.event_rabi1_17
        "event_jumada2_3" -> R.string.event_jumada2_3
        "event_rajab_13" -> R.string.event_rajab_13
        "event_rajab_27" -> R.string.event_rajab_27
        "event_shaban_15" -> R.string.event_shaban_15
        "event_fitr_1" -> R.string.event_fitr_1
        "event_fitr_2" -> R.string.event_fitr_2
        "event_fitr_3" -> R.string.event_fitr_3
        "event_ghadir" -> R.string.event_ghadir
        "event_dhulhijjah_25" -> R.string.event_dhulhijjah_25
        else -> 0
    }
}
