package com.azangoo.adhan.widget

import com.azangoo.adhan.core.HijriDate
import com.azangoo.adhan.core.JalaliDate
import com.azangoo.adhan.core.PersianCalendarText
import com.azangoo.adhan.core.Prayer
import java.time.LocalDate

/** Pure-JVM calendar, occasions, daily Zikr, Ayah, and prayer Ta'qibat data for home widgets. */
object ReligiousCalendar {

    data class WeekDaySlot(
        val weekdayIndex: Int,
        val date: LocalDate,
        val jalali: JalaliDate,
        val hijri: HijriDate,
        val isToday: Boolean,
        val hasOccasion: Boolean
    )

    data class Occasion(
        val titleFa: String,
        val titleEn: String,
        val isReligious: Boolean
    )

    data class NearestReligiousOccasion(
        val titleFa: String,
        val titleEn: String,
        val daysLeft: Int
    )

    data class PrayerTaqib(
        val prayer: Prayer,
        val arabic: String,
        val translationFa: String,
        val translationEn: String,
        val targetCount: Int
    )

    private val SHAMSI_OCCASIONS: Map<Pair<Int, Int>, Occasion> = mapOf(
        (1 to 1) to Occasion("جشن نوروز و آغاز سال نو", "Nowruz (Persian New Year)", false),
        (1 to 12) to Occasion("روز جمهوری اسلامی ایران", "Islamic Republic Day", false),
        (1 to 13) to Occasion("روز طبیعت", "Nature Day", false),
        (3 to 14) to Occasion("رحلت امام خمینی (ره)", "Imam Khomeini Passing", false),
        (3 to 15) to Occasion("قیام ۱۵ خرداد", "15 Khordad Uprising", false),
        (6 to 1) to Occasion("روز پزشک", "Doctor's Day", false),
        (9 to 16) to Occasion("روز دانشجو", "Student Day", false),
        (9 to 19) to Occasion("روز حقوق بشر و کرامت انسانی", "Human Dignity Day", false),
        (9 to 20) to Occasion("روز پژوهش و فناوری", "Research & Tech Day", false),
        (9 to 30) to Occasion("شب یلدا", "Yalda Night", false),
        (11 to 22) to Occasion("پیروزی انقلاب اسلامی", "22 Bahman Anniversary", false),
        (12 to 29) to Occasion("روز ملی شدن صنعت نفت", "Oil Nationalization Day", false)
    )

    private val HIJRI_OCCASIONS: Map<Pair<Int, Int>, Occasion> = mapOf(
        (1 to 1) to Occasion("ماه محرم", "1st Muharram (Islamic New Year)", true),
        (1 to 9) to Occasion("تاسوعای حسینی", "Tasu'a", true),
        (1 to 10) to Occasion("عاشورای حسینی", "Ashura", true),
        (2 to 20) to Occasion("اربعین حسینی", "Arbaeen", true),
        (2 to 28) to Occasion("رحلت پیامبر اکرم (ص) و شهادت امام حسن (ع)", "Prophet Muhammad (PBUH) Passing", true),
        (3 to 17) to Occasion("ولادت پیامبر اکرم (ص) و امام صادق (ع)", "Mawlid al-Nabi", true),
        (6 to 3) to Occasion("شهادت حضرت فاطمه زهرا (س)", "Martyrdom of Fatimah (SA)", true),
        (6 to 20) to Occasion("ولادت حضرت فاطمه زهرا (س)", "Birth of Fatimah (SA)", true),
        (7 to 1) to Occasion("ولادت امام محمد باقر (ع)", "Birth of Imam Baqir (AS)", true),
        (7 to 3) to Occasion("شهادت امام علی النقی الهادی (ع)", "Martyrdom of Imam Hadi (AS)", true),
        (7 to 10) to Occasion("ولادت امام جواد (ع)", "Birth of Imam Jawad (AS)", true),
        (7 to 13) to Occasion("ولادت حضرت علی (ع)", "Birth of Imam Ali (AS)", true),
        (7 to 15) to Occasion("وفات حضرت زینب (س)", "Passing of Zaynab (SA)", true),
        (7 to 25) to Occasion("شهادت امام موسی کاظم (ع)", "Martyrdom of Imam Kadhim (AS)", true),
        (7 to 27) to Occasion("مبعث پیامبر اکرم (ص)", "Eid al-Mab'ath", true),
        (8 to 3) to Occasion("ولادت امام حسین (ع)", "Birth of Imam Husayn (AS)", true),
        (8 to 15) to Occasion("نیمه شعبان (ولادت حضرت مهدی عج)", "Mid-Sha'ban", true),
        (9 to 1) to Occasion("آغاز ماه مبارک رمضان", "1st Ramadan", true),
        (9 to 19) to Occasion("ضربت خوردن حضرت علی (ع)", "19th Ramadan", true),
        (9 to 21) to Occasion("شهادت حضرت علی (ع)", "Martyrdom of Imam Ali (AS)", true),
        (10 to 1) to Occasion("عید سعید فطر", "Eid al-Fitr", true),
        (12 to 10) to Occasion("عید سعید قربان", "Eid al-Adha", true),
        (12 to 18) to Occasion("عید سعید غدیر خم", "Eid al-Ghadir", true)
    )

    private val DAILY_ZIKRS_FA = listOf(
        "یا رَبَّ الْعالَمینَ",
        "یا ذَاالْجَلالِ وَ الْإِکْرامِ",
        "یا قاضِیَ الْحاجاتِ",
        "یا أَرْحَمَ الرّاحِمینَ",
        "یا حَیُّ یا قَیُّومُ",
        "لا إلهَ إلّا اللهُ المَلِکُ الحَقُّ المُبینُ",
        "اللّهُمَّ صَلِّ عَلی مُحَمَّدٍ وَ آلِ مُحَمَّدٍ"
    )

    private val DAILY_AYAHS_FA = listOf(
        "«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ» — رعد ۲۸",
        "«إِنَّ مَعَ الْعُسْرِ يُسْرًا» — شرح ۶",
        "«وَتَوَكَّلْ عَلَى اللَّهِ وَكَفَىٰ بِاللَّهِ وَكِيلًا» — احزاب ۳",
        "«فَاذْكُرُونِي أَذْكُرْكُمْ وَاشْكُرُوا لِي» — بقره ۱۵۲",
        "«رَبِّ زِدْنِي عِلْمًا» — طه ۱۱۴",
        "«وَأَحْسِنُوا إِنَّ اللَّهَ يُحِبُّ الْمُحْسِنِينَ» — بقره ۱۹۵",
        "«إِنَّ الصَّلَاةَ تَنْهَىٰ عَنِ الْفَحْشَاءِ وَالْمُنكَرِ» — عنکبوت ۴۵"
    )

    private val DAILY_AYAHS_EN = listOf(
        "“Verily, in the remembrance of Allah do hearts find rest.” (13:28)",
        "“Indeed, with hardship comes ease.” (94:6)",
        "“Put your trust in Allah; sufficient is Allah as Disposer.” (33:3)",
        "“Remember Me; I will remember you.” (2:152)",
        "“My Lord, increase me in knowledge.” (20:114)",
        "“Do good; indeed Allah loves the doers of good.” (2:195)",
        "“Indeed, prayer prohibits immorality and wrongdoing.” (29:45)"
    )

    private val TAQIBAT = mapOf(
        Prayer.FAJR to PrayerTaqib(
            prayer = Prayer.FAJR,
            arabic = "سُبْحَانَ اللّٰهِ الْعَظِيمِ وَبِحَمْدِهِ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللّٰهِ الْعَلِيِّ الْعَظِيمِ",
            translationFa = "پاک و منزه است خداوند بزرگ و ستایش از آنِ اوست، و هیچ نیرویی جز به یاری خدا نیست.",
            translationEn = "Glory be to Allah the Almighty and praise be to Him; there is no power except through Allah.",
            targetCount = 10
        ),
        Prayer.DHUHR to PrayerTaqib(
            prayer = Prayer.DHUHR,
            arabic = "اَللّٰهُمَّ مَا بِنَا مِنْ نِعْمَةٍ فَمِنْكَ، لَا إِلٰهَ إِلَّا أَنْتَ، أَسْتَغْفِرُكَ وَأَتُوبُ إِلَيْكَ",
            translationFa = "خدایا هر نعمتی داریم از توست، معبودی جز تو نیست، از تو آمرزش می‌خواهم.",
            translationEn = "O Allah, every blessing we have is from You; I seek Your forgiveness and repent to You.",
            targetCount = 3
        ),
        Prayer.ASR to PrayerTaqib(
            prayer = Prayer.ASR,
            arabic = "أَسْتَغْفِرُ اللّٰهَ رَبِّي وَأَتُوبُ إِلَيْهِ",
            translationFa = "از پروردگارم آمرزش می‌خواهم و به سوی او توبه می‌کنم.",
            translationEn = "I seek forgiveness from Allah, my Lord, and turn to Him in repentance.",
            targetCount = 70
        ),
        Prayer.MAGHRIB to PrayerTaqib(
            prayer = Prayer.MAGHRIB,
            arabic = "مَا شَاءَ اللّٰهُ كَانَ، لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللّٰهِ الْعَلِيِّ الْعَظِيمِ",
            translationFa = "آنچه خدا بخواهد همان می‌شود، هیچ توان و نیرویی جز از سوی خداوند نیست.",
            translationEn = "Whatever Allah wills comes to be; there is no power except through Allah the Most High.",
            targetCount = 3
        ),
        Prayer.ISHA to PrayerTaqib(
            prayer = Prayer.ISHA,
            arabic = "اَللّٰهُمَّ إِنَّهُ لَيْسَ لِي عِلْمٌ بِمَوْضِعِ رِزْقِي، وَإِنَّمَا أَطْلُبُهُ بِخَطَرَاتٍ تَخْطُرُ عَلَىٰ قَلْبِي",
            translationFa = "خدایا جای روزی خود را نمی‌دانم و تنها با آنچه به دلم می‌گذرد آن را می‌جویم.",
            translationEn = "O Allah, I know not where my sustenance lies, yet I seek it as my heart inspires.",
            targetCount = 3
        )
    )

    fun shamsiOccasion(jalali: JalaliDate): Occasion? =
        SHAMSI_OCCASIONS[jalali.month to jalali.day]

    fun hijriOccasion(hijri: HijriDate): Occasion? =
        HIJRI_OCCASIONS[hijri.month to hijri.day]

    fun shamsiWeek(today: LocalDate, hijriResolver: (LocalDate) -> HijriDate): List<WeekDaySlot> {
        val satOffset = PersianCalendarText.weekdayIndex(today.dayOfWeek)
        val weekStart = today.minusDays(satOffset.toLong())
        return (0..6).map { index ->
            val date = weekStart.plusDays(index.toLong())
            val jalali = JalaliDate.of(date)
            val hijri = hijriResolver(date)
            val hasEvent = shamsiOccasion(jalali) != null || hijriOccasion(hijri) != null
            WeekDaySlot(
                weekdayIndex = index,
                date = date,
                jalali = jalali,
                hijri = hijri,
                isToday = index == satOffset,
                hasOccasion = hasEvent
            )
        }
    }

    fun nearestReligiousOccasion(
        today: LocalDate,
        hijriResolver: (LocalDate) -> HijriDate
    ): NearestReligiousOccasion? {
        for (offset in 0..360) {
            val hijri = hijriResolver(today.plusDays(offset.toLong()))
            val occ = hijriOccasion(hijri) ?: continue
            return NearestReligiousOccasion(occ.titleFa, occ.titleEn, offset)
        }
        return null
    }

    fun dailyZikr(weekdayIndex: Int): String =
        DAILY_ZIKRS_FA[weekdayIndex.coerceIn(0, DAILY_ZIKRS_FA.lastIndex)]

    fun dailyAyah(weekdayIndex: Int, persian: Boolean): String {
        val idx = weekdayIndex.coerceIn(0, DAILY_AYAHS_FA.lastIndex)
        return if (persian) DAILY_AYAHS_FA[idx] else DAILY_AYAHS_EN[idx]
    }

    fun taqibForPrayer(prayer: Prayer): PrayerTaqib =
        TAQIBAT[prayer] ?: TAQIBAT.getValue(Prayer.FAJR)

    /**
     * Strips redundant parenthesized dates like "(۱۶ آذر)" while keeping honorifics like "(ره)" or "(ع)".
     */
    fun stripDateSuffix(title: String): String =
        title.replace(Regex("\\s*\\([0-9۰-۹][^)]*\\)\\s*$"), "").trim()

    fun moonBadge(hijri: HijriDate, weekdayIndex: Int, persian: Boolean): String {
        return when {
            hijri.day in 13..15 ->
                if (persian) "🌕 ایام بیض (روزه مستحبی)" else "🌕 White Days (Recommended Fast)"
            weekdayIndex == 2 || weekdayIndex == 5 ->
                if (persian) "🌙 روزه مستحبی دوشنبه/پنجشنبه" else "🌙 Recommended Mon/Thu Fast"
            hijri.day == 1 ->
                if (persian) "🌒 هلال اول ماه قمری" else "🌒 1st of Hijri Month"
            else ->
                if (persian) "🌙 روز عادی ماه قمری" else "🌙 Hijri Lunar Day"
        }
    }
}
