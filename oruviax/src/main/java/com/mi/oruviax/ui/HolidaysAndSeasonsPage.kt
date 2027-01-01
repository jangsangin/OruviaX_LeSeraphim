package com.mi.oruviax.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mi.oruviax.R
import com.mi.oruviax.ui.season.Holiday
import com.mi.oruviax.ui.season.HolidayRegion
import com.mi.oruviax.ui.season.SeasonDivision
import com.mi.oruviax.ui.season.SeasonEffects
import com.mi.oruviax.ui.season.SeasonMode
import com.mi.oruviax.ui.season.SeasonSettings
import com.mi.oruviax.ui.season.EffectAmount
import com.mi.oruviax.ui.season.SolarSeason
import java.time.format.DateTimeFormatter

private val SolarSeason.label get() = when (this) {
    SolarSeason.Spring -> R.string.season_spring
    SolarSeason.Summer -> R.string.season_summer
    SolarSeason.Autumn -> R.string.season_autumn
    SolarSeason.Winter -> R.string.season_winter
}

internal val holidayLabels = mapOf(
    Holiday.NewYear to (R.string.season_new_year to R.string.season_new_year_dates),
    Holiday.SpringFestival to (R.string.season_spring_festival to R.string.season_spring_festival_dates),
    Holiday.LanternFestival to (R.string.season_lantern to R.string.season_lantern_dates),
    Holiday.Valentine to (R.string.season_valentine to R.string.season_valentine_dates),
    Holiday.IndependenceMovement to (R.string.season_samiljeol to R.string.season_samiljeol_dates),
    Holiday.ArborDay to (R.string.season_arbor to R.string.season_arbor_dates),
    Holiday.LaborDay to (R.string.season_labor to R.string.season_labor_dates),
    Holiday.ChildrensDay to (R.string.season_children to R.string.season_children_dates),
    Holiday.ParentsDay to (R.string.season_parents to R.string.season_parents_dates),
    Holiday.BuddhasBirthday to (R.string.season_buddha to R.string.season_buddha_dates),
    Holiday.MemorialDay to (R.string.season_memorial to R.string.season_memorial_dates),
    Holiday.DragonBoat to (R.string.season_dragon_boat to R.string.season_dragon_boat_dates),
    Holiday.ConstitutionDay to (R.string.season_constitution to R.string.season_constitution_dates),
    Holiday.Qixi to (R.string.season_qixi to R.string.season_qixi_dates),
    Holiday.Liberation to (R.string.season_liberation to R.string.season_liberation_dates),
    Holiday.MidAutumn to (R.string.season_mid_autumn to R.string.season_mid_autumn_dates),
    Holiday.NationalFoundation to (R.string.season_foundation to R.string.season_foundation_dates),
    Holiday.HangulDay to (R.string.season_hangul to R.string.season_hangul_dates),
    Holiday.Halloween to (R.string.season_halloween to R.string.season_halloween_dates),
    Holiday.WinterSolstice to (R.string.season_solstice to R.string.season_solstice_dates),
    Holiday.Christmas to (R.string.season_christmas to R.string.season_christmas_dates),
    Holiday.ChineseNewYear to (R.string.season_cn_spring_festival to R.string.season_cn_spring_festival_dates),
    Holiday.ChineseLantern to (R.string.season_cn_lantern to R.string.season_lantern_dates),
    Holiday.ChineseArborDay to (R.string.season_arbor to R.string.season_cn_arbor_dates),
    Holiday.ChineseChildrensDay to (R.string.season_cn_children to R.string.season_cn_children_dates),
    Holiday.ChineseDragonBoat to (R.string.season_cn_dragon_boat to R.string.season_dragon_boat_dates),
    Holiday.ChineseMidAutumn to (R.string.season_cn_mid_autumn to R.string.season_cn_mid_autumn_dates),
    Holiday.DoubleNinth to (R.string.season_double_ninth to R.string.season_double_ninth_dates),
)

@Composable
private fun SeasonEffects.dates(season: SolarSeason, format: DateTimeFormatter): String? {
    if (season == SolarSeason.Winter) when (division) {
        SeasonDivision.North -> return stringResource(R.string.season_north_dates)
        SeasonDivision.South -> return stringResource(R.string.season_south_dates)
        else -> Unit
    }
    val period = schedule?.periods?.getValue(season) ?: return null
    val label = if (period.start.year == period.endInclusive.year) R.string.season_dates else R.string.season_solar_dates
    return stringResource(label, period.start.format(format), period.endInclusive.format(format))
}

@Composable
internal fun HolidaysAndSeasonsPage(
    kit: UiKit, effects: SeasonEffects, change: (Appearance) -> Unit, back: () -> Unit,
) {
    val appearance = LocalAppearance.current
    val settings = appearance.seasons
    fun update(value: SeasonSettings) = change(appearance.copy(seasons = value))
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    }
    val modes = listOf(stringResource(R.string.season_auto),
        stringResource(R.string.season_always_on), stringResource(R.string.season_always_off))
    val regions = listOf(stringResource(R.string.season_region_korea), stringResource(R.string.season_region_china))
    val divisions = SeasonDivision.entries.map {
        stringResource(when (it) {
            SeasonDivision.Auto -> R.string.season_auto
            SeasonDivision.North -> R.string.season_north
            SeasonDivision.South -> R.string.season_south
            SeasonDivision.SolarTerms -> R.string.season_solar_terms
            SeasonDivision.None -> R.string.season_none
        })
    }
    val calendar = divisions[effects.division.ordinal]
    val now = effects.schedule?.current?.let { stringResource(it.label) }
    val current = when {
        settings.division == SeasonDivision.Auto && now != null ->
            stringResource(R.string.season_auto_current, calendar, now)
        settings.division == SeasonDivision.Auto -> stringResource(R.string.season_current, calendar)
        now != null -> stringResource(R.string.season_now, now)
        else -> stringResource(R.string.season_no_seasons)
    }
    kit.Frame(stringResource(R.string.holidays_and_seasons), back, action = {}, bottom = {}) { padding ->
        kit.PageColumn(padding) {
            kit.Group(null, listOf<Slot>({
                kit.SwitchItem(stringResource(R.string.season_effects_enabled), settings.enabled) {
                    update(settings.copy(enabled = it))
                }
            }))
            kit.Group(stringResource(R.string.season_holidays), buildList<Slot> {
                add {
                    kit.Dropdown(stringResource(R.string.season_region), regions, settings.region.ordinal,
                        enabled = settings.enabled, summary = stringResource(R.string.season_region_summary)) {
                        update(settings.copy(region = HolidayRegion.entries[it]))
                    }
                }
                for (holiday in settings.region.holidays) add {
                    val (title, description) = holidayLabels.getValue(holiday)
                    kit.Dropdown(stringResource(title), modes, settings.holidays[holiday].ordinal,
                        enabled = settings.enabled, summary = stringResource(description)) {
                        update(settings.copy(holidays = settings.holidays.choose(holiday, SeasonMode.entries[it])))
                    }
                }
            })
            kit.Group(stringResource(R.string.season_seasons), buildList<Slot> {
                add {
                    kit.Dropdown(stringResource(R.string.season_division), divisions, settings.division.ordinal,
                        enabled = settings.enabled, summary = current) {
                        update(settings.copy(division = SeasonDivision.entries[it]))
                    }
                }
                for (season in SolarSeason.entries) add {
                    kit.Dropdown(stringResource(season.label), modes, settings.ambient[season].ordinal,
                        enabled = settings.enabled, summary = effects.dates(season, format)) {
                        update(settings.copy(ambient = settings.ambient.choose(season, SeasonMode.entries[it])))
                    }
                }
                add {
                    val amounts = listOf(stringResource(R.string.season_effect_light),
                        stringResource(R.string.season_effect_default), stringResource(R.string.season_effect_heavy))
                    kit.Dropdown(stringResource(R.string.season_effect_amount), amounts, settings.effectAmount.ordinal,
                        enabled = settings.enabled && SolarSeason.entries.any { it !in settings.ambient.disabled }) {
                        update(settings.copy(effectAmount = EffectAmount.entries[it]))
                    }
                }
            }, bottomPadding = 8.dp)
            val hint = if (effects.division == SeasonDivision.SolarTerms)
                R.string.season_solar_hint else R.string.season_automatic_hint
            BasicText(stringResource(hint) + "\n" + stringResource(R.string.season_manual_hint),
                Modifier.padding(horizontal = 32.dp).padding(bottom = 20.dp),
                style = TextStyle(kit.palette.secondary, 13.sp, lineHeight = 18.sp))
            kit.Button(stringResource(R.string.season_restore), primary = false,
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                update(SeasonSettings())
            }
        }
    }
}
