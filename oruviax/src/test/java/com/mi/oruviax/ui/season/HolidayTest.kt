package com.mi.oruviax.ui.season

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HolidayTest {
    private fun checkWindow(holiday: Holiday, start: String, last: String = start,
        region: HolidayRegion = HolidayRegion.Korea) {
        var date = LocalDate.parse(start)
        val end = LocalDate.parse(last)
        assertFalse("$holiday before $start", holiday in Holiday.on(date.minusDays(1), region))
        while (date <= end) {
            assertTrue("$holiday on $date", holiday in Holiday.on(date, region))
            date = date.plusDays(1)
        }
        assertFalse("$holiday after $last", holiday in Holiday.on(date, region))
    }

    private fun checkChina(holiday: Holiday, start: String, last: String = start) =
        checkWindow(holiday, start, last, HolidayRegion.China)

    @Test fun civilWindowsAreInclusiveAndCanCrossNewYear() {
        checkWindow(Holiday.NewYear, "2026-12-31", "2027-01-03")
        checkWindow(Holiday.Valentine, "2026-02-14")
        checkWindow(Holiday.IndependenceMovement, "2027-03-01")
        checkWindow(Holiday.ArborDay, "2027-04-05")
        checkWindow(Holiday.LaborDay, "2027-05-01")
        checkWindow(Holiday.ChildrensDay, "2027-05-05")
        checkWindow(Holiday.ParentsDay, "2027-05-08")
        checkWindow(Holiday.MemorialDay, "2027-06-06")
        checkWindow(Holiday.ConstitutionDay, "2027-07-17")
        checkWindow(Holiday.Liberation, "2027-08-15")
        checkWindow(Holiday.NationalFoundation, "2027-10-03")
        checkWindow(Holiday.HangulDay, "2027-10-09")
        checkWindow(Holiday.Halloween, "2026-10-28", "2026-11-01")
        checkWindow(Holiday.Christmas, "2026-12-24", "2026-12-26")
    }

    @Test fun winterSolsticeFollowsKoreanTime() {
        checkWindow(Holiday.WinterSolstice, "2023-12-22")
        checkWindow(Holiday.WinterSolstice, "2024-12-21")
        checkWindow(Holiday.WinterSolstice, "2025-12-22") // 00:03 in Seoul, still the 21st in Beijing.
        checkWindow(Holiday.WinterSolstice, "2026-12-22")
    }

    @Test fun lunarHolidaysFollowTheKoreanCalendar() {
        checkWindow(Holiday.SpringFestival, "2026-02-16", "2026-02-18")
        checkWindow(Holiday.SpringFestival, "2027-02-06", "2027-02-08") // A day after the Chinese one.
        checkWindow(Holiday.LanternFestival, "2026-03-03")
        checkWindow(Holiday.LanternFestival, "2027-02-21")
        checkWindow(Holiday.BuddhasBirthday, "2023-05-27")
        checkWindow(Holiday.BuddhasBirthday, "2027-05-13")
        checkWindow(Holiday.DragonBoat, "2009-05-28") // A leap fifth month follows and repeats nothing.
        checkWindow(Holiday.DragonBoat, "2027-06-09")
        checkWindow(Holiday.Qixi, "2027-08-08")
        checkWindow(Holiday.MidAutumn, "2026-09-24", "2026-09-26")
        checkWindow(Holiday.MidAutumn, "2027-09-14", "2027-09-16")
    }

    /** First days of lunar months 1, 4, 5, 7 and 8, from the KASI tables. */
    @Test fun monthStartsMatchThePublishedTables() {
        val published = """
            2020 01-25 04-23 06-21 08-19 09-17
            2021 02-12 05-12 06-10 08-08 09-07
            2022 02-01 05-01 05-30 07-29 08-27
            2023 01-22 05-20 06-18 08-16 09-15
            2024 02-10 05-08 06-06 08-04 09-03
            2025 01-29 04-28 05-27 08-23 09-22
            2026 02-17 05-17 06-15 08-13 09-11
            2027 02-07 05-06 06-05 08-02 09-01
            2028 01-27 04-25 05-24 08-20 09-19
            2029 02-13 05-13 06-12 08-10 09-08
            2030 02-03 05-02 06-01 07-30 08-29
            2031 01-23 05-21 06-20 08-18 09-17
            2032 02-11 05-09 06-08 08-06 09-05
            2033 01-31 04-29 05-28 07-26 08-25
            2034 02-19 05-18 06-16 08-14 09-13
            2035 02-08 05-08 06-06 08-04 09-02
            2036 01-28 04-26 05-26 08-22 09-20
            2037 02-15 05-15 06-14 08-11 09-10
            2038 02-04 05-04 06-03 08-01 08-30
            2039 01-24 04-23 05-23 08-20 09-18
            2040 02-12 05-11 06-10 08-08 09-07
            2041 02-01 04-30 05-30 07-28 08-27
            2042 01-22 05-19 06-18 08-16 09-14
            2043 02-10 05-09 06-07 08-05 09-03
            2044 01-30 04-28 05-27 07-25 09-21
            2045 02-17 05-17 06-15 08-13 09-11
            2046 02-06 05-06 06-05 08-02 09-01
            2047 01-26 04-25 05-25 08-21 09-20
            2048 02-14 05-13 06-11 08-10 09-08
            2049 02-02 05-02 05-31 07-30 08-28
            2050 01-23 05-21 06-19 08-17 09-16
        """.trimIndent().lines()
        assertEquals(31, published.size)
        for (row in published) {
            val cells = row.split(' ')
            val year = cells[0].toInt()
            listOf(1, 4, 5, 7, 8).forEachIndexed { i, month ->
                assertEquals("$year/$month", LocalDate.parse("$year-${cells[i + 1]}"), KoreanLunar.firstDay(year, month))
            }
        }
    }

    @Test fun overlappingHolidaysKeepAnOrderedFallbackForDisabledDecorations() {
        val overlaps = listOf(
            Triple("2025-05-05", Holiday.BuddhasBirthday, Holiday.ChildrensDay),
            Triple("2028-10-03", Holiday.MidAutumn, Holiday.NationalFoundation),
            Triple("2010-02-14", Holiday.SpringFestival, Holiday.Valentine),
        )
        for ((day, first, second) in overlaps) {
            val calendar = SeasonCalendar(LocalDate.parse(day), SeasonDivision.None)
            assertEquals(day, listOf(first, second), calendar.holidays(HolidayRegion.Korea))
            assertEquals(day, first, SeasonSettings().resolve(calendar).holiday)
            val fallback = EffectChoices<Holiday>().choose(first, SeasonMode.AlwaysOff)
            assertEquals(day, second, SeasonSettings(holidays = fallback).resolve(calendar).holiday)
            val neither = fallback.choose(second, SeasonMode.AlwaysOff)
            assertNull(day, SeasonSettings(holidays = neither).resolve(calendar).holiday)
        }
    }

    @Test fun pinnedDecorationOverridesTheCalendarUntilReleased() {
        val calendar = SeasonCalendar(LocalDate.of(2025, 5, 5), SeasonDivision.None)
        val pinned = EffectChoices<Holiday>()
            .choose(Holiday.BuddhasBirthday, SeasonMode.AlwaysOff)
            .choose(Holiday.Christmas, SeasonMode.AlwaysOn)
        val settings = SeasonSettings(holidays = pinned)
        assertEquals(Holiday.Christmas, settings.resolve(calendar).holiday)
        assertNull(settings.copy(enabled = false).resolve(calendar).holiday)
        val released = pinned.choose(Holiday.Christmas, SeasonMode.Auto)
        assertEquals(Holiday.ChildrensDay, settings.copy(holidays = released).resolve(calendar).holiday)
    }

    @Test fun chineseDaysFollowTheChineseCalendar() {
        checkChina(Holiday.NewYear, "2026-12-31", "2027-01-03")
        checkChina(Holiday.ChineseArborDay, "2026-03-12")
        checkChina(Holiday.ChineseChildrensDay, "2026-06-01")
        checkChina(Holiday.Halloween, "2026-10-28", "2026-11-01")
        checkChina(Holiday.Christmas, "2026-12-24", "2026-12-26")
        checkChina(Holiday.WinterSolstice, "2025-12-21") // Already the 22nd in Seoul.
        checkChina(Holiday.WinterSolstice, "2026-12-22")
        // The eve can be day 29 or 30, and the celebration lasts through the Lantern Festival.
        checkChina(Holiday.ChineseNewYear, "2024-02-09", "2024-02-24")
        checkChina(Holiday.ChineseNewYear, "2025-01-28", "2025-02-12")
        checkChina(Holiday.ChineseNewYear, "2027-02-05", "2027-02-20")
        checkChina(Holiday.ChineseLantern, "2026-03-03")
        checkChina(Holiday.ChineseDragonBoat, "2009-05-28")
        checkChina(Holiday.ChineseDragonBoat, "2026-06-19")
        checkChina(Holiday.Qixi, "2026-08-19")
        checkChina(Holiday.ChineseMidAutumn, "2026-09-23", "2026-09-27")
        checkChina(Holiday.DoubleNinth, "2025-10-29")
        assertTrue(Holiday.on(LocalDate.of(2009, 6, 27), HolidayRegion.China).isEmpty()) // Leap fifth month.
    }

    @Test fun everyDayOfACountryIsListedForIt() {
        for (region in HolidayRegion.entries) {
            var date = LocalDate.of(2026, 1, 1)
            val seen = mutableSetOf<Holiday>()
            while (date.year == 2026) {
                seen += Holiday.on(date, region)
                date = date.plusDays(1)
            }
            assertEquals("$region", region.holidays.toSet(), seen)
        }
        assertEquals(Holiday.entries.toSet(), HolidayRegion.entries.flatMap { it.holidays }.toSet())
    }

    @Test fun changingTheCountryKeepsEachCountrysChoices() {
        val calendar = SeasonCalendar(LocalDate.of(2026, 3, 3), SeasonDivision.None)
        val korea = SeasonSettings(holidays = EffectChoices(pinned = Holiday.Liberation,
            disabled = setOf(Holiday.ChineseLantern)))
        assertEquals(Holiday.Liberation, korea.resolve(calendar).holiday)
        val china = korea.copy(region = HolidayRegion.China)
        assertEquals(Holiday.ChineseNewYear, china.resolve(calendar).holiday)
        assertEquals(Holiday.Liberation, china.copy(region = HolidayRegion.Korea).resolve(calendar).holiday)
    }
}
