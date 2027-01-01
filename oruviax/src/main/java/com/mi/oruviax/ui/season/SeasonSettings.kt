package com.mi.oruviax.ui.season

import java.time.LocalDate

internal enum class SeasonMode { Auto, AlwaysOn, AlwaysOff }
internal enum class SeasonDivision { Auto, North, South, SolarTerms, None }
internal enum class EffectAmount(val density: Float) { Light(.5f), Default(1f), Heavy(2f) }

/** A single card decoration and a single particle layer, each with its own independent override. */
internal data class EffectChoices<T : Enum<T>>(
    val pinned: T? = null,
    val disabled: Set<T> = emptySet(),
) {
    operator fun get(item: T) = when (item) {
        pinned -> SeasonMode.AlwaysOn
        in disabled -> SeasonMode.AlwaysOff
        else -> SeasonMode.Auto
    }

    fun choose(item: T, mode: SeasonMode): EffectChoices<T> {
        val next = if (mode == SeasonMode.AlwaysOn) item else pinned?.takeUnless { it == item }
        return EffectChoices(next, if (mode == SeasonMode.AlwaysOff) disabled + item else disabled - item)
    }

    fun resolve(automatic: T?): T? = pinned ?: automatic?.takeUnless { it in disabled }
}

internal data class SeasonCalendar(val today: LocalDate, val inferredDivision: SeasonDivision) {
    // Cache astronomical and lunar work for the day. Recomposition and animation never recalculate it.
    private val korean by lazy { Holiday.on(today, HolidayRegion.Korea) }
    private val chinese by lazy { Holiday.on(today, HolidayRegion.China) }
    private val solar by lazy { SeasonSchedule.on(today, SeasonDivision.SolarTerms) }
    private val north by lazy { SeasonSchedule.on(today, SeasonDivision.North) }
    private val south by lazy { SeasonSchedule.on(today, SeasonDivision.South) }

    fun holidays(region: HolidayRegion) = when (region) {
        HolidayRegion.Korea -> korean
        HolidayRegion.China -> chinese
    }

    fun schedule(division: SeasonDivision) = when (division) {
        SeasonDivision.North -> north
        SeasonDivision.South -> south
        SeasonDivision.SolarTerms -> solar
        SeasonDivision.None, SeasonDivision.Auto -> null
    }
}

internal data class SeasonEffects(
    val division: SeasonDivision,
    val schedule: SeasonSchedule?,
    val holiday: Holiday?,
    val activeSeason: SolarSeason?,
) {
    val snow get() = activeSeason == SolarSeason.Winter
}

internal data class SeasonSettings(
    val enabled: Boolean = true,
    val region: HolidayRegion = HolidayRegion.Korea,
    val holidays: EffectChoices<Holiday> = EffectChoices(),
    val division: SeasonDivision = SeasonDivision.Auto,
    val ambient: EffectChoices<SolarSeason> = EffectChoices(),
    val effectAmount: EffectAmount = EffectAmount.Default,
) {
    fun resolve(calendar: SeasonCalendar): SeasonEffects {
        val actual = if (division == SeasonDivision.Auto) calendar.inferredDivision else division
        val schedule = calendar.schedule(actual)
        return SeasonEffects(
            actual, schedule,
            // A day pinned for the other country waits until that country is chosen again.
            holiday = if (enabled) holidays.pinned?.takeIf { it in region.holidays }
                ?: calendar.holidays(region).firstOrNull { it !in holidays.disabled } else null,
            activeSeason = if (enabled) ambient.resolve(schedule?.current) else null,
        )
    }
}
