package com.mi.oruviax.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

/** Static illustrations, built once by the card decoration's draw cache. */
internal fun loveEnvelope(dark: Boolean): Ornament {
    val back = contour("M6 24 L32 8 Q37 5 42 8 L68 24 V48 H6 Z")
    val heart = contour("M37 38 C29 32 16 22 16 12 C16 1 30 -3 37 8 " +
        "C44 -3 58 1 58 12 C58 22 45 32 37 38 Z")
    val rose = Brush.verticalGradient(listOf(Color(0xFFFF7287), Color(0xFFF22B54), Color(0xFFCA1551)),
        startY = 2f, endY = 34f)
    val shine = contour("M21 14 Q21 5 30 6 Q24 8 21 14 Z")
    val pocket = contour("M6 23 L37 38 L68 23 V47 Q68 52 63 52 H11 Q6 52 6 47 Z")
    val flap = contour("M8 51 L33 35 Q37 32 41 35 L66 51 Q65 52 63 52 H11 Q9 52 8 51 Z")
    val paper = Brush.verticalGradient(listOf(Color(0xFFFFF8EF), Color(0xFFFFD9D1)), startY = 34f, endY = 52f)
    val glints = contour("M7 7 L9 12 L14 14 L9 16 L7 21 L5 16 L0 14 L5 12 Z " +
        "M68 2 L70 8 L76 10 L70 12 L68 18 L66 12 L60 10 L66 8 Z")
    return {
        drawPath(glints, if (dark) Color(0xFFFFD567) else Color(0xFFFF9C2F))
        drawPath(back, Color(0xFFCF586B))
        drawPath(heart, rose)
        drawPath(shine, Color(0xBFFFFFFF))
        drawPath(pocket, if (dark) Color(0xFFFFB6AE) else Color(0xFFF68D92))
        drawPath(flap, paper)
    }
}

internal fun treeSapling(dark: Boolean): Ornament {
    val handle = contour("M60 15 L63 6 L74 10 L71 19 Q61 24 60 15 Z")
    val grip = Stroke(4f, cap = StrokeCap.Round)
    val blade = contour("M50 29 L64 35 Q62 45 51 46 Q44 39 50 29 Z")
    val steel = Brush.horizontalGradient(listOf(Color(0xFF6591B5), Color(0xFFC0DEEF), Color(0xFF7291AA)),
        startX = 48f, endX = 62f)
    val stem = contour("M31 44 Q32 30 25 23 M30 31 Q32 20 39 14")
    val sprout = contour("M32 23 Q30 1 56 1 Q55 25 32 23 Z")
    val leaf = contour("M29 29 Q4 33 2 11 Q25 8 29 29 Z")
    val green = Brush.linearGradient(listOf(Color(0xFFB9EB56), Color(0xFF55BA35), Color(0xFF239D64)),
        Offset(40f, 0f), Offset(43f, 24f))
    val veins = contour("M13 18 Q25 22 29 29 Q24 20 13 18 Z M32 23 Q40 11 48 8 Q37 10 32 23 Z")
    val soil = contour("M8 52 Q8 44 16 44 Q23 35 35 38 Q41 35 49 42 Q60 41 62 52 Z")
    val earth = Brush.verticalGradient(listOf(Color(0xFFDF9658), Color(0xFF965337)), startY = 37f, endY = 52f)
    return {
        drawLine(Color(0xFFBD8047), Offset(65f, 19f), Offset(56f, 36f), 4.5f)
        drawPath(handle, if (dark) Color(0xFFFFCE50) else Color(0xFFE88822), style = grip)
        drawPath(blade, steel)
        drawPath(stem, Color(0xFF298952), style = grip)
        drawPath(sprout, green)
        drawPath(leaf, Color(0xFF42BA72))
        drawPath(veins, Color(0x99FFFFBD))
        drawPath(soil, earth)
        drawOval(Color(0xFFF5B878), Offset(19f, 45f), Size(7f, 4f))
        drawCircle(Color(0xFFF5B878), 1.8f, Offset(43f, 46f))
    }
}

internal fun toyTrain(dark: Boolean): Ornament {
    val smoke = if (dark) Color(0xFFCADDEC) else Color(0xFF8CABC4)
    val red = Brush.verticalGradient(listOf(Color(0xFFFF7166), Color(0xFFE53240)), startY = 11f, endY = 37f)
    val boiler = Brush.verticalGradient(listOf(Color(0xFF82E7FF), Color(0xFF2C99F0), Color(0xFF1450BB)),
        startY = 19f, endY = 39f)
    val gold = Color(0xFFFFC535)
    val indigo = if (dark) Color(0xFF41538F) else Color(0xFF2B3868)
    val cowcatcher = contour("M59 34 H67 L75 45 H59 Z")
    return {
        drawCircle(smoke, 4.5f, Offset(43f, 5f))
        drawCircle(smoke, 2.8f, Offset(51f, 9f))
        drawRoundRect(indigo, Offset(51f, 14f), Size(10f, 12f), CornerRadius(2f))
        drawRoundRect(Color(0xFFFF6045), Offset(48f, 12f), Size(16f, 5f), CornerRadius(2f))
        drawRoundRect(boiler, Offset(29f, 19f), Size(38f, 20f), CornerRadius(7f))
        drawRect(gold, Offset(55f, 19f), Size(5f, 19f))
        drawCircle(Color(0xFFFFDB5B), 4.5f, Offset(67f, 28f))
        drawRoundRect(red, Offset(7f, 10f), Size(26f, 30f), CornerRadius(3f))
        drawRoundRect(indigo, Offset(3f, 6f), Size(34f, 7f), CornerRadius(3.5f))
        drawRoundRect(Color(0xFFB7F3FF), Offset(13f, 16f), Size(14f, 12f), CornerRadius(3f))
        drawPath(cowcatcher, Color(0xFFED4846))
        drawRoundRect(gold, Offset(4f, 34f), Size(62f, 6f), CornerRadius(3f))
        drawCircle(indigo, 10f, Offset(20f, 42f))
        drawCircle(indigo, 8f, Offset(52f, 44f))
        drawCircle(Color(0xFFFF6653), 6.4f, Offset(20f, 42f))
        drawCircle(Color(0xFFFF6653), 4.8f, Offset(52f, 44f))
        drawLine(Color(0xFFFFE7AF), Offset(20f, 42f), Offset(52f, 44f), 3.5f, cap = StrokeCap.Round)
    }
}

internal fun magpiePair(dark: Boolean): Ornament {
    val branch = contour("M6 45 Q38 54 70 45")
    val twig = Stroke(5f, cap = StrokeCap.Round)
    val navy = if (dark) Color(0xFF53638D) else Color(0xFF26375D)
    val heart = contour("M38 16 C30 10 27 6 30 3 Q34 -1 38 4 Q42 -1 46 3 C49 6 46 10 38 16 Z")
    val tail = contour("M17 32 L1 43 Q11 44 20 38 Z")
    val wing = contour("M26 29 Q18 25 12 39 Q23 42 26 29 Z")
    val feather = Brush.linearGradient(listOf(Color(0xFF7CCDF8), Color(0xFF2F63B0)),
        Offset(20f, 27f), Offset(22f, 39f))
    val beak = contour("M32 20 L38 23 L32 25 Z")
    val bird: Ornament = {
        drawPath(tail, navy)
        drawOval(navy, Offset(13f, 22f), Size(21f, 25f))
        drawOval(Color(0xFFF2F6FF), Offset(17f, 28f), Size(16f, 18f))
        drawPath(wing, feather)
        drawPath(beak, Color(0xFFFFAE33))
        drawCircle(navy, 9f, Offset(26f, 23f))
        drawCircle(Color.White, 1.8f, Offset(29f, 21f))
    }
    return {
        drawPath(branch, Color(0xFFAE795C), style = twig)
        drawPath(heart, Color(0xFFFF547D))
        bird()
        scale(-1f, 1f, pivot = Offset(38f, 0f)) { bird() }
    }
}

internal fun winterDumplings(dark: Boolean): Ornament {
    val dough = Brush.verticalGradient(listOf(Color.White, Color(0xFFFFECD1), Color(0xFFFFCE85)),
        startY = 5f, endY = 31f)
    val edge = if (dark) Color(0xFFDCA565) else Color(0xFFC5833A)
    val shell = contour("M1 21 Q4 17 7 12 Q8 5 14 7 Q17 0 23 4 Q29 -2 34 5 " +
        "Q41 3 43 11 Q48 11 49 17 Q56 22 52 26 Q48 31 38 31 H15 Q-1 30 1 21 Z")
    val folds = contour("M14 7 Q13 12 17 15 M23 4 Q21 8 24 12 M34 5 Q31 10 34 13 M43 11 Q39 14 42 18")
    val crimp = Stroke(2.3f, cap = StrokeCap.Round)
    val line = Stroke(2f)
    val steam = contour("M10 16 C15 11 7 9 13 5 M19 12 C24 7 16 6 21 2")
    val dumpling: Ornament = {
        drawPath(shell, edge, style = line)
        drawPath(shell, dough)
        drawPath(folds, Color(0xFFEDB670), style = crimp)
    }
    return {
        drawPath(steam, if (dark) Color(0xB3FFE9CC) else Color(0xA6A7846A), style = crimp)
        translate(24f, 1f) { dumpling() }
        translate(3f, 20f) { dumpling() }
    }
}
