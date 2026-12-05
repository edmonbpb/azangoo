package com.azangoo.adhan.ui

import com.azangoo.adhan.R

/**
 * The one place a key from `assets/events.csv` becomes a real string resource.
 *
 * The mapping is written out as an explicit `when` rather than looked up by name at runtime,
 * because a lookup by name (`getIdentifier`, reflection) fails silently the moment a key is
 * renamed or dropped: the screen would show a blank line and nothing in the build or the logs
 * would say why.
 *
 * Adding a new occasion means adding a row to `assets/events.csv`, a matching string in
 * `res/values/strings.xml`, and one arm here. The test in CalendarEventsTest keeps the
 * three lists in step.
 */
object CalendarText {

    /** Title resource for an occasion key, or `0` when the key is unknown. */
    fun titleRes(key: String): Int = when (key) {
        "event_nowruz_1" -> R.string.event_nowruz_1
        "event_nowruz_2" -> R.string.event_nowruz_2
        "event_nowruz_3" -> R.string.event_nowruz_3
        "event_nowruz_4" -> R.string.event_nowruz_4
        "event_hope_day" -> R.string.event_hope_day
        "event_republic" -> R.string.event_republic
        "event_nature" -> R.string.event_nature
        "event_nowruz_end" -> R.string.event_nowruz_end
        "event_saadi_day" -> R.string.event_saadi_day
        "event_earth_day" -> R.string.event_earth_day
        "event_persian_gulf" -> R.string.event_persian_gulf
        "event_ferdowsi_day" -> R.string.event_ferdowsi_day
        "event_beneficence_day" -> R.string.event_beneficence_day
        "event_khorramshahr" -> R.string.event_khorramshahr
        "event_khomeini" -> R.string.event_khomeini
        "event_revolt_khordad" -> R.string.event_revolt_khordad
        "event_father_day_ir" -> R.string.event_father_day_ir
        "event_martyrdom_beheshti" -> R.string.event_martyrdom_beheshti
        "event_industry_day" -> R.string.event_industry_day
        "event_constitution_day" -> R.string.event_constitution_day
        "event_literature_day" -> R.string.event_literature_day
        "event_defense_industry" -> R.string.event_defense_industry
        "event_doctor_day" -> R.string.event_doctor_day
        "event_worker_day_ir" -> R.string.event_worker_day_ir
        "event_welfare_day" -> R.string.event_welfare_day
        "event_fallujah_day" -> R.string.event_fallujah_day
        "event_banking_day" -> R.string.event_banking_day
        "event_ryazi_day" -> R.string.event_ryazi_day
        "event_poetry_day" -> R.string.event_poetry_day
        "event_defense_week" -> R.string.event_defense_week
        "event_sarv_day" -> R.string.event_sarv_day
        "event_firefighting_day" -> R.string.event_firefighting_day
        "event_veterinary_day" -> R.string.event_veterinary_day
        "event_sharif_day" -> R.string.event_sharif_day
        "event_teen_poetry" -> R.string.event_teen_poetry
        "event_exports_day" -> R.string.event_exports_day
        "event_statistics_day" -> R.string.event_statistics_day
        "event_cyrus_day" -> R.string.event_cyrus_day
        "event_students_day" -> R.string.event_students_day
        "event_book_day" -> R.string.event_book_day
        "event_bazaar_day" -> R.string.event_bazaar_day
        "event_navy_day_ir" -> R.string.event_navy_day_ir
        "event_students_day_ir" -> R.string.event_students_day_ir
        "event_research_day" -> R.string.event_research_day
        "event_yalda" -> R.string.event_yalda
        "event_education_day" -> R.string.event_education_day
        "event_basij_day" -> R.string.event_basij_day
        "event_islamic_revolution_victory_anniv" -> R.string.event_islamic_revolution_victory_anniv
        "event_airforce_day" -> R.string.event_airforce_day
        "event_revolution_victory" -> R.string.event_revolution_victory
        "event_engineer_day_ir" -> R.string.event_engineer_day_ir
        "event_councils_day" -> R.string.event_councils_day
        "event_mosque_day" -> R.string.event_mosque_day
        "event_oil_national" -> R.string.event_oil_national
        "event_hijri_new_year" -> R.string.event_hijri_new_year
        "event_tasua" -> R.string.event_tasua
        "event_ruqayyah_martyrdom" -> R.string.event_ruqayyah_martyrdom
        "event_kadhim_birth" -> R.string.event_kadhim_birth
        "event_hasan_martyrdom" -> R.string.event_hasan_martyrdom
        "event_ashura" -> R.string.event_ashura
        "event_arbain_shahadat" -> R.string.event_arbain_shahadat
        "event_sajjad_martyrdom" -> R.string.event_sajjad_martyrdom
        "event_arbaeen" -> R.string.event_arbaeen
        "event_prophet_demise" -> R.string.event_prophet_demise
        "event_reza_martyrdom" -> R.string.event_reza_martyrdom
        "event_hasan_askari_martyrdom" -> R.string.event_hasan_askari_martyrdom
        "event_hasan_askari_shahadat" -> R.string.event_hasan_askari_shahadat
        "event_prophet_arrival_medina" -> R.string.event_prophet_arrival_medina
        "event_prophet_birth" -> R.string.event_prophet_birth
        "event_sadiq_birth" -> R.string.event_sadiq_birth
        "event_hasan_askari_birth" -> R.string.event_hasan_askari_birth
        "event_masumeh_birth" -> R.string.event_masumeh_birth
        "event_zaynab_birth" -> R.string.event_zaynab_birth
        "event_fatima_martyrdom" -> R.string.event_fatima_martyrdom
        "event_fatima_martyrdom_40" -> R.string.event_fatima_martyrdom_40
        "event_zaynab_martyrdom" -> R.string.event_zaynab_martyrdom
        "event_ammal_baneen_martyrdom" -> R.string.event_ammal_baneen_martyrdom
        "event_fatima_birth" -> R.string.event_fatima_birth
        "event_baqir_birth" -> R.string.event_baqir_birth
        "event_hadi_martyrdom" -> R.string.event_hadi_martyrdom
        "event_jawad_birth" -> R.string.event_jawad_birth
        "event_jawad_martyrdom" -> R.string.event_jawad_martyrdom
        "event_ali_birth" -> R.string.event_ali_birth
        "event_kadhim_martyrdom" -> R.string.event_kadhim_martyrdom
        "event_sadiq_martyrdom" -> R.string.event_sadiq_martyrdom
        "event_mabath" -> R.string.event_mabath
        "event_husayn_birth" -> R.string.event_husayn_birth
        "event_abbas_birth" -> R.string.event_abbas_birth
        "event_sajjad_birth" -> R.string.event_sajjad_birth
        "event_ali_akbar_birth" -> R.string.event_ali_akbar_birth
        "event_mahdi_birth" -> R.string.event_mahdi_birth
        "event_qaim_half" -> R.string.event_qaim_half
        "event_khadijah_demise" -> R.string.event_khadijah_demise
        "event_abutalib_demise" -> R.string.event_abutalib_demise
        "event_hasan_birth" -> R.string.event_hasan_birth
        "event_qadr_night_1" -> R.string.event_qadr_night_1
        "event_ali_wounded" -> R.string.event_ali_wounded
        "event_qadr_night_2" -> R.string.event_qadr_night_2
        "event_ali_martyrdom" -> R.string.event_ali_martyrdom
        "event_qadr_night_3" -> R.string.event_qadr_night_3
        "event_fitr_1" -> R.string.event_fitr_1
        "event_fitr_2" -> R.string.event_fitr_2
        "event_fitr_3" -> R.string.event_fitr_3
        "event_sadiq_martyrdom2" -> R.string.event_sadiq_martyrdom2
        "event_masumeh_martyrdom" -> R.string.event_masumeh_martyrdom
        "event_reza_birth" -> R.string.event_reza_birth
        "event_dahwul_arz" -> R.string.event_dahwul_arz
        "event_ali_fatima_marriage" -> R.string.event_ali_fatima_marriage
        "event_baqir_martyrdom" -> R.string.event_baqir_martyrdom
        "event_arafa_day" -> R.string.event_arafa_day
        "event_muslim_martyrdom" -> R.string.event_muslim_martyrdom
        "event_eid_adha" -> R.string.event_eid_adha
        "event_hadi_birth" -> R.string.event_hadi_birth
        "event_ghadir" -> R.string.event_ghadir
        "event_mubahala_day" -> R.string.event_mubahala_day
        "event_mubahala" -> R.string.event_mubahala
        "event_dhulhijjah_25" -> R.string.event_dhulhijjah_25
        "event_ghadir_celebration" -> R.string.event_ghadir_celebration
        else -> 0
    }
}
