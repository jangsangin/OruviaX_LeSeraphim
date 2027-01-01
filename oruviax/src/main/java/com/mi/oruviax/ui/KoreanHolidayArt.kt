package com.mi.oruviax.ui

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Corner illustrations for the holidays kept in Korea, in the same 80 × 52 space as [partyPopper]
 * and the others. They rest on y = 52. The small props are in KoreanHolidayProps.kt.
 */

/** Petals around one centre as a single path. [wide] is a petal's half width. */
internal fun petals(x: Double, y: Double, count: Int, reach: Double, wide: Double, turn: Double = 0.0) =
    (0 until count).joinToString(" ") { i ->
        val angle = Math.toRadians(turn + 360.0 / count * i - 90)
        fun at(along: Double, across: Double) =
            "${x + along * cos(angle) - across * sin(angle)} ${y + along * sin(angle) + across * cos(angle)}"
        "M$x $y C${at(reach * .35, -wide)} ${at(reach, -wide * 1.35)} ${at(reach, 0.0)} " +
            "C${at(reach, wide * 1.35)} ${at(reach * .35, wide)} $x $y Z"
    }

/** Red above, blue below. The dividing line follows the flag's diagonal from the upper hoist corner. */
internal fun MiniDrawing.taegeuk(x: Double, y: Double, radius: Double) {
    val dx = radius * 3 / hypot(3.0, 2.0)
    val dy = radius * 2 / hypot(3.0, 2.0)
    oval(x - radius, y - radius, radius * 2, radius * 2, 0xFF0F64CD)
    shape("M${x - dx} ${y - dy} A$radius $radius 0 0 1 ${x + dx} ${y + dy} " +
        "A${radius / 2} ${radius / 2} 0 0 0 $x $y A${radius / 2} ${radius / 2} 0 0 1 ${x - dx} ${y - dy} Z",
        0xFFE8394A)
}

/** The flag in its legal proportions: 3 : 2, with the four trigrams on the diagonals. */
internal fun MiniDrawing.taegeukgi(left: Double, top: Double, width: Double, dark: Boolean) {
    val height = width * 2 / 3
    val x = left + width / 2
    val y = top + height / 2
    val radius = height / 4
    if (!dark) box(left - .6, top - .6, width + 1.2, height + 1.2, 1, 0xFFB9C3D6)
    box(left, top, width, height, .6, 0xFFFFFFFF, 0xFFEFF3FA)
    taegeuk(x, y, radius)
    // true is an unbroken bar. Each trigram reads the same from the inside and from the outside.
    val trigrams = listOf(
        Triple(-1, -1, listOf(true, true, true)), Triple(1, -1, listOf(false, true, false)),
        Triple(-1, 1, listOf(true, false, true)), Triple(1, 1, listOf(false, false, false)),
    )
    for ((sideX, sideY, bars) in trigrams) {
        val ux = sideX * 3 / hypot(3.0, 2.0)
        val uy = sideY * 2 / hypot(3.0, 2.0)
        bars.forEachIndexed { i, whole ->
            val middle = radius * (11.0 / 6 + (i - 1) / 4.0)
            fun bar(from: Double, to: Double) {
                fun at(along: Double, across: Double) = "${x + ux * along - uy * across} ${y + uy * along + ux * across}"
                val near = middle - radius / 12
                val far = middle + radius / 12
                shape("M${at(near, from)} L${at(far, from)} L${at(far, to)} L${at(near, to)} Z", 0xFF1B1D24)
            }
            if (whole) bar(-radius / 2, radius / 2) else {
                bar(-radius / 2, -radius / 24)
                bar(radius / 24, radius / 2)
            }
        }
    }
}

/** 삼일절, 광복절 */
internal fun nationalFlag(dark: Boolean) = mini {
    line("M12 6 V50", if (dark) 0xFFD9DEE8 else 0xFF8A94A8, 3)
    oval(8.5, 0, 7, 7, 0xFFFFE27A, 0xFFE2951F)
    taegeukgi(14.5, 5.0, 54.0, dark)
    box(3, 47, 18, 5, 2, 0xFFC8884E, 0xFF875029)
}

/** 설날: a silk 복주머니 */
internal fun luckyPouch(dark: Boolean) = mini {
    val cord = if (dark) 0xFFFFDB79 else 0xFFE79A1B
    line("M38 16 Q18 2 13 15 Q11 24 18 29 M38 16 Q58 2 63 15 Q65 24 58 29", cord, 2.6)
    shape("M14 27 H22 L24 39 H12 Z M54 27 H62 L64 39 H52 Z", 0xFF4D8EE8, 0xFF2452B4)
    shape("M28 17 C6 24 4 52 20 52 H56 C72 52 70 24 48 17 Z", 0xFFFF7462, 0xFFC4163F)
    shape("M24 3 Q30 7 34 3 Q38 7 42 3 Q46 7 52 3 L48 17 H28 Z", 0xFFFF9A6E, 0xFFE0344A)
    box(25, 14, 26, 5, 2.5, 0xFFFFE795, 0xFFE99B22)
    shape(petals(38.0, 35.0, 5, 12.0, 5.0), 0xFFFFE9A6, 0xFFFFB73D)
    oval(34.5, 31.5, 7, 7, 0xFFF0553F)
    line("M15 34 Q16 28 21 25", 0xB3FFFFFF, 2.2)
}

/** 정월 대보름: the first full moon behind a pine */
internal fun fullMoonPine(dark: Boolean) = mini {
    oval(14, 0, 48, 48, if (dark) 0xFFFFF3B8 else 0xFFFFE48A, 0xFFFFB640)
    oval(25, 11, 9, 8, 0x55E39A35)
    oval(41, 8, 5, 5, 0x55E39A35)
    oval(36, 21, 11, 9, 0x44E39A35)
    line("M62 50 Q58 38 49 33 Q44 30 36 31 M55 38 Q62 32 66 24", 0xFF8C5236, 3.6)
    shape("M21 32 C17 25 27 20 32 24 C37 18 47 23 45 30 C43 35 24 37 21 32 Z", 0xFF55BE7B, 0xFF157553)
    shape("M52 24 C49 16 58 12 63 16 C69 11 79 17 76 24 C73 29 55 29 52 24 Z", 0xFF55BE7B, 0xFF157553)
    shape("M44 42 C42 37 48 34 52 37 C57 34 63 38 60 43 C57 46 46 46 44 42 Z", 0xFF3FA76B, 0xFF125F49)
    shape("M4 52 Q6 42 17 44 Q24 38 33 44 Q48 41 57 46 Q71 44 74 52 Z",
        if (dark) 0xFF7C93C9 else 0xFF5C74B0, 0xFF34487F)
}

/** 노동절 */
internal fun hardHat(dark: Boolean) = mini {
    box(3, 42, 70, 10, 5, 0xFFFFC93A, 0xFFE07C12)
    shape("M10 44 C8 20 20 7 38 7 C56 7 68 20 66 44 Z", 0xFFFFE666, 0xFFF59C1B)
    box(31, 2, 14, 42, 5, 0xFFFFF09A, 0xFFF9AE28)
    line("M22 16 Q17 26 17 40 M54 16 Q59 26 59 40", 0xFFDE8418, 2.4)
    line("M14 33 Q15 23 20 17", 0xB3FFFFFF, 2.6)
    box(8, 41, 60, 4, 2, if (dark) 0xFF58658A else 0xFF414C6E)
}

/** 어버이날: a carnation with its ribbon */
internal fun carnation(dark: Boolean) = mini {
    line("M37 28 Q36 42 38 50", 0xFF2E9A58, 4)
    shape("M36 47 Q14 48 8 32 Q29 30 36 47 Z M39 46 Q46 30 68 31 Q61 48 39 46 Z", 0xFF8FD268, 0xFF218B56)
    shape("M28 22 H47 L42 34 H33 Z", 0xFF7CC766, 0xFF2D8F51)
    shape(petals(37.5, 19.0, 9, 19.0, 6.5), if (dark) 0xFFFF6B80 else 0xFFF4405E, 0xFFBE1540)
    shape(petals(37.5, 18.0, 8, 14.0, 5.0, 20.0), 0xFFFF8C98, 0xFFE42D50)
    shape(petals(37.5, 17.0, 6, 8.5, 3.6, 8.0), 0xFFFFBDBF, 0xFFF4506B)
    shape("M37 41 L23 36 V49 Z M39 41 L53 36 V49 Z", 0xFFFFDE7C, 0xFFEE9A2B)
    shape("M36 43 L28 52 H35 L38 45 L41 52 H48 L40 43 Z", 0xFFF7AE35, 0xFFD97B18)
    oval(33.5, 38, 9, 8, 0xFFFFEDAA, 0xFFF0A02D)
}

/** 부처님오신날: a paper lotus lantern */
internal fun lotusLantern(dark: Boolean) = mini {
    line("M38 2 V12", if (dark) 0xFFFFDB79 else 0xFFB67A32, 2.4)
    oval(34, 0, 8, 6, 0xFFFFE08A, 0xFFE19A2C)
    shape("M38 8 Q52 16 52 32 Q48 44 38 45 Q28 44 24 32 Q24 16 38 8 Z", 0xFFFFD4E3, 0xFFF0588F)
    shape("M26 14 Q36 24 35 45 Q16 42 15 28 Q17 18 26 14 Z M50 14 Q40 24 41 45 Q60 42 61 28 Q59 18 50 14 Z",
        0xFFFFB3CF, 0xFFE23A7B)
    shape("M8 22 Q27 26 36 46 Q11 48 8 22 Z M68 22 Q49 26 40 46 Q65 48 68 22 Z", 0xFFFF93B9, 0xFFCF246A)
    shape("M38 17 Q48 30 38 45 Q28 30 38 17 Z", 0xFFFFFBE2, 0xFFFFC65D)
    shape("M12 38 Q29 37 38 47 Q47 37 64 38 Q57 50 38 50 Q19 50 12 38 Z", 0xFF8EDB7C, 0xFF238B58)
    box(27, 47, 22, 5, 2, 0xFFFFD873, 0xFFDD8B25)
}

/** 현충일 */
internal fun whiteChrysanthemum(dark: Boolean) = mini {
    val edge = if (dark) 0xFFC6CFE0 else 0xFF94A0B8
    shape("M36 52 Q12 52 4 33 Q27 31 36 52 Z M38 52 Q46 31 72 32 Q63 52 38 52 Z", 0xFF62A266, 0xFF1F6B4B)
    line("M37 30 V50", 0xFF2A7A50, 4)
    shape(petals(37.0, 25.0, 14, 24.6, 4.4), edge)
    shape(petals(37.0, 25.0, 14, 23.4, 3.6), 0xFFFFFFFF, 0xFFDDE4F0)
    shape(petals(37.0, 25.0, 11, 16.5, 3.4, 12.0), 0xFFF3F6FC, 0xFFCDD7E8)
    shape(petals(37.0, 25.0, 9, 10.5, 2.8), 0xFFFFFFFF, 0xFFE9EDDA)
    oval(32.5, 20.5, 9, 9, 0xFFFFF2AE, 0xFFE4C14B)
}

/** 단오: a round fan carrying the three-coloured taegeuk */
internal fun danoFan(dark: Boolean) = mini {
    line("M38 40 V49", 0xFF9A5A33, 5)
    oval(13.5, 0, 49, 45, if (dark) 0xFFFFE0A0 else 0xFFD98E3A)
    oval(16, 2.5, 44, 40, 0xFFFFF8E2)
    shape("M38 22.5 A9 9 0 0 1 38 4.5 A18 18 0 0 1 53.6 31.5 A9 9 0 0 0 38 22.5 Z", 0xFFF0414A)
    shape("M38 22.5 A9 9 0 0 1 53.6 31.5 A18 18 0 0 1 22.4 31.5 A9 9 0 0 0 38 22.5 Z", 0xFF1E6FD6)
    shape("M38 22.5 A9 9 0 0 1 22.4 31.5 A18 18 0 0 1 38 4.5 A9 9 0 0 0 38 22.5 Z", 0xFFFFC22E)
    box(27, 47, 22, 5, 2, 0xFFC27A48, 0xFF824628)
    line("M44 44 Q52 45 51 51", 0xFFE5384D, 2.4)
}

/** 제헌절: the constitution */
internal fun constitutionBook(dark: Boolean) = mini {
    shape("M12 9 Q12 3 18 3 H60 Q64 3 64 7 V46 H12 Z", 0xFF5B7FE0, 0xFF223A93)
    shape("M12 45 Q12 39 18 39 H64 V52 H18 Q12 52 12 46 Z", if (dark) 0xFF7F9CF0 else 0xFF1C2F7C)
    box(16, 41.5, 48, 7.5, 2, 0xFFFFFCEC, 0xFFE6DCC0)
    line("M20 45.2 H62", 0xFFC9BE9F, 1.2)
    line("M18 6 V37", 0xFF93AEFA, 2)
    oval(28, 9, 24, 24, 0xFFFFE698, 0xFFE2A02D)
    oval(30, 11, 20, 20, 0xFFFFFFFF)
    taegeuk(40.0, 21.0, 8.0)
    shape("M52 39 H59 V51 L55.5 47.5 L52 51 Z", 0xFFFF6A62, 0xFFCC2342)
}

/** 개천절: the sun over the stone altar on 마니산 */
internal fun skyAltar(dark: Boolean) = mini {
    oval(25, 0, 26, 26, 0xFFFFE27A, 0xFFFF7E45)
    shape("M2 52 L19 25 Q22 21 25 25 L34 37 H42 L52 21 Q55 17 58 21 L75 52 Z",
        if (dark) 0xFF8AD0C2 else 0xFF4FA99E, 0xFF256B75)
    shape("M1 31 C1 27 6 26 8 28 C10 23 18 24 18 29 C22 29 22 34 18 34 H5 C2 34 1 33 1 31 Z",
        if (dark) 0xFFF3F7FF else 0xFFC6D4EE)
    shape("M28 24 H48 L51 52 H25 Z", 0xFFE4DCCB, 0xFF9C907F)
    shape("M21 42 H55 L58 52 H18 Z", 0xFFD2C8B5, 0xFF877B6C)
    box(26, 21, 24, 5, 1.5, 0xFFF6F0E2, 0xFFBEB3A0)
    line("M28 31 H48 M27 36.5 H49 M34 26 V31 M42 26 V31 M38 31 V36 M32 37 V42 M44 37 V42 " +
        "M22 47 H54 M30 42.5 V47 M46 42.5 V47 M38 47 V51", 0xFF7D7263, 1.1)
}

/** 한글날: 가 and 나 in a printed book */
internal fun hangulBook(dark: Boolean) = mini {
    shape("M2 12 Q22 4 38 12 Q54 4 74 12 V50 Q54 44 38 52 Q22 44 2 50 Z",
        if (dark) 0xFF5E83D8 else 0xFF2F55AB, 0xFF1F3B83)
    shape("M6 9 Q24 2 38 10 V47 Q24 40 6 46 Z", 0xFFFFFDF1, 0xFFF1E4C4)
    shape("M70 9 Q52 2 38 10 V47 Q52 40 70 46 Z", 0xFFFFFAE6, 0xFFEAD9B2)
    line("M38 11 V46", 0xFFCDB98D, 1.4)
    line("M13 15 H24 Q24 27 13 34 M30 12 V37 M30 23 H34", 0xFF27304F, 3.4)
    line("M46 14 V31 Q52 32 56 29 M62 12 V34 M62 22 H66", 0xFF27304F, 3.4)
    box(45, 36, 6, 6, 1, 0xFFE8474B, 0xFFBE2136)
}
