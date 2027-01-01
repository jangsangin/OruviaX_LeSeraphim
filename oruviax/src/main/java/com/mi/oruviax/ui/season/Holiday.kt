package com.mi.oruviax.ui.season

import com.tyme.jd.JulianDay
import com.tyme.lunar.LunarDay
import com.tyme.solar.SolarDay
import com.tyme.solar.SolarTerm
import java.time.LocalDate

/**
 * Saved choices are stored under these names, so the Korean days that replaced upstream's keep them:
 * SpringFestival is 설날, LanternFestival 정월 대보름, DragonBoat 단오, Qixi 칠석 and MidAutumn 추석.
 * A Chinese day with other dates or drawings has its own entry, and its own saved choice.
 */
internal enum class Holiday {
    NewYear, SpringFestival, LanternFestival, Valentine, IndependenceMovement, ArborDay, LaborDay,
    ChildrensDay, ParentsDay, BuddhasBirthday, MemorialDay, DragonBoat, ConstitutionDay, Qixi,
    Liberation, MidAutumn, NationalFoundation, HangulDay, Halloween, WinterSolstice, Christmas,
    ChineseNewYear, ChineseLantern, ChineseArborDay, ChineseChildrensDay, ChineseDragonBoat,
    ChineseMidAutumn, DoubleNinth;

    companion object {
        fun on(date: LocalDate, region: HolidayRegion): List<Holiday> = when (region) {
            HolidayRegion.Korea -> inKorea(date)
            HolidayRegion.China -> inChina(date)
        }

        /** Two days can coincide. The lunar one comes first and the other stays as a fallback. */
        private fun inKorea(date: LocalDate): List<Holiday> = buildList {
            val year = date.year
            fun lunar(month: Int, day: Long) = KoreanLunar.firstDay(year, month).plusDays(day - 1)
            fun around(day: LocalDate) = date in day.minusDays(1)..day.plusDays(1)
            if (around(lunar(1, 1))) add(SpringFestival)
            if (date == lunar(1, 15)) add(LanternFestival)
            if (date == lunar(4, 8)) add(BuddhasBirthday)
            if (date == lunar(5, 5)) add(DragonBoat)
            if (date == lunar(7, 7)) add(Qixi)
            if (around(lunar(8, 15))) add(MidAutumn)
            when (date.monthValue * 100 + date.dayOfMonth) {
                1231, in 101..103 -> add(NewYear)
                214 -> add(Valentine)
                301 -> add(IndependenceMovement)
                405 -> add(ArborDay)
                501 -> add(LaborDay)
                505 -> add(ChildrensDay)
                508 -> add(ParentsDay)
                606 -> add(MemorialDay)
                717 -> add(ConstitutionDay)
                815 -> add(Liberation)
                1003 -> add(NationalFoundation)
                1009 -> add(HangulDay)
                in 1028..1101 -> add(Halloween)
                in 1224..1226 -> add(Christmas)
            }
            if (date.monthValue == 12 && date == KoreanLunar.winterSolstice(year)) add(WinterSolstice)
        }

        /** A special day can fall inside the long New Year celebration, which stays as a fallback. */
        private fun inChina(date: LocalDate): List<Holiday> = buildList {
            // Negative lunar month numbers stand for leap months, which do not repeat festivals.
            val lunar = SolarDay.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunarDay
            val eve = lunar.month == 12 && lunar.day == lunar.lunarMonth.dayCount
            when {
                eve || (lunar.month == 1 && lunar.day == 1) -> add(ChineseNewYear)
                lunar.month == 1 && lunar.day == 15 -> add(ChineseLantern)
                lunar.month == 5 && lunar.day == 5 -> add(ChineseDragonBoat)
                lunar.month == 7 && lunar.day == 7 -> add(Qixi)
                lunar.month == 8 && lunar.day in 13..17 -> add(ChineseMidAutumn)
                lunar.month == 9 && lunar.day == 9 -> add(DoubleNinth)
            }
            when (date.monthValue * 100 + date.dayOfMonth) {
                1231, in 101..103 -> add(NewYear)
                214 -> add(Valentine)
                312 -> add(ChineseArborDay)
                601 -> add(ChineseChildrensDay)
                in 1028..1101 -> add(Halloween)
                in 1224..1226 -> add(Christmas)
            }
            if (date.monthValue == 12) {
                // Tyme's term 0 is the solstice preceding the requested calendar year.
                val solstice = SolarTerm.fromIndex(date.year + 1, 0).julianDay.solarDay
                if (date.dayOfMonth == solstice.day) add(WinterSolstice)
            }
            if (lunar.month == 1 && lunar.day in 2..15) add(ChineseNewYear)
        }
    }
}

/** The country whose days are listed and followed, each in calendar order. */
internal enum class HolidayRegion {
    Korea, China;

    val holidays: List<Holiday> by lazy {
        when (this) {
            Korea -> Holiday.entries.filter { it < Holiday.ChineseNewYear }
            China -> listOf(
                Holiday.NewYear, Holiday.ChineseNewYear, Holiday.ChineseLantern, Holiday.Valentine,
                Holiday.ChineseArborDay, Holiday.ChineseChildrensDay, Holiday.ChineseDragonBoat, Holiday.Qixi,
                Holiday.ChineseMidAutumn, Holiday.DoubleNinth, Holiday.Halloween, Holiday.WinterSolstice,
                Holiday.Christmas,
            )
        }
    }
}

/**
 * Tyme reckons in UTC+8. Korea is an hour ahead, so a new moon or a solar term in the last hour of
 * the Chinese day already belongs to the next day here.
 */
internal object KoreanLunar {
    /**
     * Chinese first days whose Korean month starts a day later, for the festival months of 2020–2050.
     * Checked against the Korea Astronomy and Space Science Institute tables and ICU's Dangi calendar.
     */
    private val dayLater = setOf(
        LocalDate.of(2023, 5, 19), // 부처님오신날 May 27
        LocalDate.of(2027, 2, 6), // 설날 February 7
        LocalDate.of(2028, 1, 26), // 설날 January 27
        LocalDate.of(2040, 9, 6), // 추석 September 21
        LocalDate.of(2046, 6, 4), // 단오 June 9
    )

    /** The first day of a regular lunar month. Months 1 to 8 always begin in the same solar year. */
    fun firstDay(year: Int, month: Int): LocalDate {
        val day = LunarDay.fromYmd(year, month, 1).solarDay
        val date = LocalDate.of(day.year, day.month, day.day)
        return if (date in dayLater) date.plusDays(1) else date
    }

    fun winterSolstice(year: Int): LocalDate {
        // Tyme's term 0 is the solstice preceding the requested calendar year.
        val moment = SolarTerm.fromIndex(year + 1, 0).julianDay.day
        val day = JulianDay.fromJulianDay(moment + 1 / 24.0).solarDay
        return LocalDate.of(day.year, day.month, day.day)
    }
}
