package com.mi.oruviax.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mi.oruviax.ui.season.Holiday

internal val HolidayMainWidth = 52.dp
internal val HolidayMainHeight = 33.8.dp
internal val HolidayTrimHeight = 20.dp

/** Both drawings inherit the hero's scale. Keep the two call sites inside the unclipped face. */
@Composable
internal fun BoxScope.HolidayDecoration(holiday: Holiday, dark: Boolean, inset: Dp) {
    val main = remember(holiday, dark) { holiday.mainArt(dark) }
    val trim = remember(holiday, dark) { holiday.trimArt(dark) }
    val tag = if (holiday == Holiday.Christmas) "homeChristmasHat" else "home${holiday.name}"
    Canvas(Modifier.align(AbsoluteAlignment.TopLeft)
        .absolutePadding(left = inset + 11.dp, right = inset + HolidayMainWidth + 6.dp)
        .fillMaxWidth().offset(y = -HolidayTrimHeight).height(HolidayTrimHeight)
        .testTag("homeHolidayTrim"), onDraw = trim)
    Canvas(Modifier.align(AbsoluteAlignment.TopRight).absolutePadding(right = inset)
        .offset(y = -HolidayMainHeight).size(HolidayMainWidth, HolidayMainHeight).testTag(tag)) {
        scale(size.width / 80f, size.height / 52f, pivot = Offset.Zero) { main() }
    }
}

internal fun Holiday.mainArt(dark: Boolean): Ornament = when (this) {
    Holiday.NewYear -> partyPopper(dark)
    Holiday.SpringFestival -> luckyPouch(dark)
    Holiday.LanternFestival -> fullMoonPine(dark)
    Holiday.Valentine -> loveEnvelope(dark)
    Holiday.IndependenceMovement, Holiday.Liberation -> nationalFlag(dark)
    Holiday.ArborDay -> treeSapling(dark)
    Holiday.LaborDay -> hardHat(dark)
    Holiday.ChildrensDay -> toyTrain(dark)
    Holiday.ParentsDay -> carnation(dark)
    Holiday.BuddhasBirthday -> lotusLantern(dark)
    Holiday.MemorialDay -> whiteChrysanthemum(dark)
    Holiday.DragonBoat -> danoFan(dark)
    Holiday.ConstitutionDay -> constitutionBook(dark)
    Holiday.Qixi -> magpiePair(dark)
    Holiday.MidAutumn -> moonRabbit(dark)
    Holiday.NationalFoundation -> skyAltar(dark)
    Holiday.HangulDay -> hangulBook(dark)
    Holiday.Halloween -> jackOLantern(dark)
    Holiday.WinterSolstice -> winterDumplings(dark)
    Holiday.Christmas -> christmasHat(dark)
}

internal typealias Ornament = DrawScope.() -> Unit

internal fun contour(data: String) = PathParser().parsePathString(data).toPath()

private fun partyPopper(dark: Boolean): Ornament {
    val cone = contour("M7 48 L24 16 L46 39 L12 52 H8 Q5 52 7 48 Z")
    val stripes = contour("M12 39 L15 33 Q18 43 26 46.6 L20 49 Q15 46 12 39 Z " +
        "M18 27 L21 21 Q27 35 39 41.6 L33 44 Q22 38 18 27 Z")
    val foil = Brush.linearGradient(listOf(Color(0xFFFF8885), Color(0xFFF83B5B), Color(0xFFBB1849)),
        Offset(16f, 31f), Offset(28f, 46f))
    val rim = contour("M23 16 C27 10 52 34 46 40 C40 45 18 21 23 16 Z")
    val streamer = contour("M37 28 Q48 8 58 14 C68 20 50 25 54 15 Q56 8 67 5")
    val ribbon = contour("M40 33 Q60 26 68 39 M31 22 Q33 11 27 5")
    val sparks = contour("M43 1 Q44 8 51 9 Q44 10 43 17 Q42 10 35 9 Q42 8 43 1 Z " +
        "M71 17 Q72 23 78 24 Q72 25 71 31 Q70 25 64 24 Q70 23 71 17 Z")
    val gold = if (dark) Color(0xFFFFD565) else Color(0xFFF5A01E)
    val curl = Stroke(3.4f, cap = StrokeCap.Round)
    return {
        drawPath(cone, foil)
        drawPath(stripes, Color(0xFFFFDE75))
        drawPath(rim, Color(0xFF8C2455))
        drawPath(rim, gold, style = Stroke(2.2f))
        drawPath(streamer, if (dark) Color(0xFF72DFFF) else Color(0xFF239CE8), style = curl)
        drawPath(ribbon, gold, style = curl)
        drawPath(sparks, Color(0xFFFF5B69))
        drawCircle(gold, 2.2f, Offset(55f, 42f))
        drawCircle(Color(0xFF9884FF), 2.4f, Offset(15f, 12f))
    }
}

private fun moonRabbit(dark: Boolean): Ornament {
    val moon = Brush.radialGradient(listOf(Color(0xFFFFF8CC), Color(0xFFFFD969), Color(0xFFFDA43E)),
        Offset(21f, 17f), 30f)
    val rabbit = contour("M36 51 Q31 51 35 47 Q29 43 31 36 Q31 29 40 26 " +
        "C33 6 41 -3 48 24 C54 -7 68 -4 57 27 Q67 32 62 42 " +
        "C73 36 75 50 64 50 L58 51 Z")
    val fur = Brush.verticalGradient(listOf(Color.White, Color(0xFFF7F9FF), Color(0xFFCFD8FB)),
        startY = 18f, endY = 52f)
    val ears = contour("M40 12 Q43 12 45 24 Q41 24 40 12 Z M58 7 Q59 16 53 24 Q52 15 58 7 Z")
    val edge = if (dark) Color(0xFFB6C1EE) else Color(0xFF97A7CC)
    return {
        drawCircle(moon, 21f, Offset(26f, 28f))
        drawCircle(Color(0x55E99534), 4f, Offset(16f, 31f))
        drawCircle(Color(0x55E99534), 2f, Offset(22f, 38f))
        drawPath(rabbit, edge, style = Stroke(2f))
        drawPath(rabbit, fur)
        drawPath(ears, Color(0xFFFFB5C1))
        drawCircle(Color(0xFF4A3A57), 2f, Offset(39f, 36f))
        drawOval(Color(0xFFFFB5C1), Offset(41f, 39f), Size(6f, 3.5f))
    }
}

private fun jackOLantern(dark: Boolean): Ornament {
    val stem = contour("M33 16 Q33 2 47 1 L49 6 Q41 8 42 17 Z")
    val fruit = Brush.verticalGradient(listOf(Color(0xFFFFB934), Color(0xFFFF8121), Color(0xFFCE4D14)),
        startY = 11f, endY = 52f)
    val face = contour("M18 30 L24 20 L32 31 Z M42 31 L50 20 L56 30 Z " +
        "M18 35 L30 39 L31 42 L36 42 L36 39 Q46 39 56 35 Q49 47 40 47 " +
        "L40 44 L35 44 L35 47 Q24 46 18 35 Z")
    val glint = contour("M13 26 Q15 17 23 16 Q17 20 13 26 Z")
    return {
        drawPath(stem, if (dark) Color(0xFF9EC946) else Color(0xFF618E2F))
        drawOval(Color(0xFFE76818), Offset(5f, 13f), Size(64f, 37f))
        drawOval(fruit, Offset(10f, 11f), Size(36f, 40f))
        drawOval(fruit, Offset(28f, 11f), Size(36f, 40f))
        drawOval(fruit, Offset(22f, 10f), Size(30f, 42f))
        drawPath(glint, Color(0xA3FFFFFF))
        drawPath(face, Color(0xFF532238))
    }
}
