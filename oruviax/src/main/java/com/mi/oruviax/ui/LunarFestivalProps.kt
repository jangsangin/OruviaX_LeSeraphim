package com.mi.oruviax.ui

/** Each prop has its own contact edge at y = 24 in the shared 24 × 24 drawing space. */
internal fun springFestivalProps(dark: Boolean): List<Ornament> {
    val gold = if (dark) 0xFFFFDF76 else 0xFFFFB42A
    val ink = if (dark) 0xFF53243D else 0xFF461332
    return listOf(
        mini { // Red packet
            box(3, 1, 18, 23, 2.5, 0xFFFF574C, 0xFFC81636)
            shape("M3 5 Q12 16 21 5 V9 Q12 19 3 9 Z", 0xFFAE102C)
            line("M4 6 Q12 15 20 6", gold, 1.3)
            oval(8, 7, 8, 8, 0xFFFFF2A4, gold)
            box(10.5, 9.5, 3, 3, .4, 0xFFE76515)
            line("M8 20 H16", 0xFFFFA448, 1.5)
        },
        mini { // Gold sycee
            oval(0, 6, 24, 10, gold, 0xFFD76B0A)
            oval(5, 3, 14, 14, 0xFFFFF4A1, 0xFFF59A12)
            oval(8, 5, 5, 2.8, 0xFFFFFBD9)
            shape("M0 10 Q12 18 24 10 L20 21 Q19 24 16 24 H8 Q5 24 4 21 Z",
                0xFFFFDE4C, 0xFFF7840A)
            line("M3 12 Q12 17 21 12", 0xFFFFF6A4, 1.6)
            box(7, 21, 10, 1.5, .7, gold)
        },
        mini { // Lion dance head
            shape("M2 10 Q0 1 7 5 Q12 -4 17 5 Q24 1 22 10 L21 21 Q20 24 17 24 H7 Q4 24 3 21 Z",
                0xFFFF6E33, 0xFFD40F37)
            oval(9, 2, 6, 6, gold, 0xFFE98610)
            oval(0, 7, 11, 11, 0xFFFFF8CF)
            oval(13, 7, 11, 11, 0xFFFFF8CF)
            oval(3, 9, 7, 7, ink)
            oval(14, 9, 7, 7, ink)
            oval(5, 10, 2.6, 2.6, 0xFFFFFFFF)
            oval(16, 10, 2.6, 2.6, 0xFFFFFFFF)
            oval(9, 14, 6, 4, gold)
            line("M6 19 Q12 23 18 19", 0xFFFFECB8, 2.3)
        },
        mini { // Mandarin
            shape("M12 10 Q3 11 1 4 Q9 1 12 10 Z M12 9 Q13 1 22 1 Q21 9 12 9 Z",
                0xFF8BD740, 0xFF258C43)
            shape("M12 8 C23 4 26 21 16 24 H8 C-2 21 1 4 12 8 Z", gold, 0xFFF8690B)
            line("M6 15 Q6 12 9 12", 0xFFFFF1A3, 2.3)
            oval(10, 8, 4, 2, 0xFF46862F)
        },
        mini { // Twin firecrackers
            line("M8 8 Q7 1 12 1 M17 12 Q16 7 21 5", 0xFFAC6A37, 1.8)
            box(2, 5, 11, 19, 2, 0xFFFF4138, 0xFFAC1238)
            box(2, 7, 11, 3, .5, gold)
            box(2, 19, 11, 3, .5, gold)
            box(11, 10, 11, 14, 2, 0xFFFF7B42, 0xFFE52D28)
            box(11, 12, 11, 2, .5, gold)
            box(11, 20, 11, 2, .5, gold)
            line("M5 12 V16 M14 16 V18", 0xFFFFCAB0, 1.5)
        },
    )
}

internal fun lanternProps(dark: Boolean): List<Ornament> {
    val warm = if (dark) 0xFFFFE080 else 0xFFEB8C16
    val jade = if (dark) 0xFF73DFCA else 0xFF188E83
    return listOf(
        mini { // Carp lantern on a brass foot
            box(10, 16, 3, 7, 1, warm)
            box(5, 21, 13, 3, 1, warm, 0xFFCC6025)
            shape("M17 11 Q22 11 24 5 Q24 11 22 13 Q24 15 24 20 Q21 16 17 15 Z",
                0xFFFF9F38, 0xFFEF3D26)
            shape("M6 8 Q10 0 16 3 L14 9 Z", warm)
            oval(0, 6, 19, 13, 0xFFFFB842, 0xFFEF3237)
            line("M9 8 Q13 13 9 17", 0xFFFFECA6, 1.8)
            oval(2, 9, 6, 6, 0xFFFFF4DB)
            oval(3, 10, 3.5, 3.5, 0xFF4A1936)
        },
        mini { // Candied hawthorn
            line("M11 22 L15 2", 0xFFC08041, 2)
            oval(9.5, 0, 10, 9, 0xFFFF6755, 0xFFCB1532)
            oval(7.5, 6.5, 10.5, 9.5, 0xFFFF6755, 0xFFCB1532)
            oval(5.5, 13, 11, 10, 0xFFFF6755, 0xFFCB1532)
            line("M12 3 L13 2 M10 10 L11 9 M8 17 L9 16", 0xFFFFF0C3, 2)
            box(4, 21, 14, 3, 1, warm, 0xFFC46D1B)
        },
        mini { // Hexagonal palace lamp
            box(10, 0, 4, 5, 2, warm)
            shape("M3 7 H21 L18 21 H6 Z", 0xFFFFDF77, 0xFFFF6C37)
            shape("M3 7 H8 L10 21 H6 Z M16 7 H21 L18 21 H14 Z", 0xFFD9264C)
            shape("M1 8 L7 3 H17 L23 8 V9 H1 Z", 0xFFFE6F64, 0xFFBA1441)
            shape("M12 10 L15 14 L12 18 L9 14 Z", 0xFFFFF4AC)
            box(4, 19, 16, 3, 1, 0xFFBC1C40)
            box(6, 21, 12, 3, 1, warm, 0xFFCD751C)
        },
        mini { // Folding fan
            shape("M0 12 C1 0 23 0 24 12 L12 23 Z", jade, 0xFF157886)
            shape("M1 13 Q12 3 23 13 L12 23 Z", 0xFFFFEFB9, warm)
            line("M5 8 L12 22 L19 8 M12 6 V21", 0xFFBC5D32, 1.4)
            line("M2 13 L12 22 L22 13", 0xFF92412D, 2.3)
            box(8, 20, 8, 4, 2, warm, 0xFFCD7427)
        },
        mini { // Lotus candle
            shape("M12 0 Q12 4 15 7 Q17 12 12 14 Q5 11 12 0 Z", warm, 0xFFFF781C)
            shape("M12 20 Q3 16 4 6 Q10 8 12 14 Q15 8 20 6 Q20 17 12 20 Z",
                0xFFFFB3D2, 0xFFE22367)
            shape("M0 12 Q8 12 12 20 Q16 12 24 12 Q23 21 12 22 Q1 21 0 12 Z",
                0xFFFF758A, 0xFFD00851)
            shape("M12 10 Q20 18 12 22 Q4 18 12 10 Z", 0xFFFFEADE, 0xFFFF7E87)
            box(3, 21, 18, 3, 1.5, jade, 0xFF157F77)
        },
    )
}

internal fun dragonBoatProps(dark: Boolean): List<Ornament> {
    val green = if (dark) 0xFF80D85D else 0xFF48B740
    val gold = if (dark) 0xFFFFDD6A else 0xFFF8A022
    val aqua = if (dark) 0xFF63DED0 else 0xFF138E9A
    return listOf(
        mini { // Dragon boat
            shape("M6 8 L4 2 L9 5 L13 1 L12 10 Z", gold)
            shape("M0 11 Q2 6 8 6 Q14 6 12 16 Q20 17 24 11 Q23 21 17 24 H9 Q5 21 7 13 L1 14 Z",
                green, 0xFF067968)
            oval(5, 7, 5.5, 5.5, 0xFFFFF4AC)
            oval(6, 8, 3, 3, 0xFF193B4A)
            line("M9 17 Q14 21 21 17", gold, 2)
            line("M2 15 Q5 16 6 14", 0xFFFF5C32, 1.8)
        },
        mini { // Crossed paddles in a rack
            line("M3 4 L19 22 M21 4 L5 22", 0xFFBD7031, 2.5)
            shape("M0 5 L5 1 L11 9 L7 13 Z", 0xFFFFBE54, 0xFFF35F23)
            shape("M24 5 L19 1 L13 9 L17 13 Z", aqua, 0xFF1675A2)
            line("M4 5 L7 9 M20 5 L17 9", 0xFFFFEDBF, 1.4)
            box(2, 20, 20, 4, 1.5, 0xFFD98F4D, 0xFF854221)
        },
        mini { // Race drum
            line("M3 3 L17 12 M21 3 L7 12", 0xFFBB743E, 2.2)
            oval(0, 0, 6, 6, gold, 0xFFE4622B)
            oval(18, 0, 6, 6, gold, 0xFFE4622B)
            box(2, 9, 20, 15, 4, 0xFFFF6447, 0xFFBA1430)
            oval(2, 6, 20, 7, gold, 0xFFD77620)
            oval(4, 6, 16, 5, 0xFFFFEDB8)
            line("M4 16 L8 20 L12 16 L16 20 L20 16", 0xFFFFCB62, 1.7)
        },
        mini { // Embroidered herb sachet
            line("M8 8 C1 1 11 0 12 6 C14 0 23 1 16 8", gold, 2)
            shape("M8 6 H16 C20 11 26 20 17 24 H7 C-2 20 4 11 8 6 Z", aqua, 0xFF10668F)
            box(6, 6, 12, 3, 1.5, 0xFFFF7855, 0xFFCC333B)
            shape("M12 11 L17 16 L12 21 L7 16 Z", 0xFFFFF2BF, gold)
            oval(10.5, 14.5, 3, 3, 0xFFFF7337)
        },
        mini { // Mugwort and sweet flag
            shape("M11 21 Q5 11 9 0 Q13 7 12 15 Q14 4 22 1 Q20 12 11 21 Z", green, 0xFF19873F)
            shape("M12 21 Q3 17 1 6 L6 10 L6 7 L11 14 L14 13 L14 16 L22 11 Q21 17 12 21 Z",
                0xFF6BCD92, 0xFF00814D)
            box(8, 17, 8, 7, 1, 0xFF98C954, 0xFF558E25)
            line("M7 17 L17 20 M7 20 L17 17", 0xFFFF643B, 2.3)
        },
    )
}

internal fun midAutumnProps(dark: Boolean): List<Ornament> {
    val honey = if (dark) 0xFFFFDF71 else 0xFFFFAC2D
    val teal = if (dark) 0xFF65CFCE else 0xFF289897
    val green = if (dark) 0xFF9DCC4C else 0xFF559933
    return listOf(
        mini { // Fluted mooncake
            box(1, 9, 22, 15, 5, 0xFFE58D2C, 0xFFA44918)
            line("M5 11 V21 M10 11 V22 M15 11 V22 M20 11 V20", 0xFFFFB841, 2)
            shape("M1 8 Q0 5 5 5 Q6 2 10 3 Q13 1 16 4 Q20 3 21 6 Q25 7 22 11 " +
                "Q21 15 17 14 Q12 17 8 15 Q3 16 3 13 Q0 13 1 8 Z", honey, 0xFFED821C)
            oval(5, 5, 14, 8, 0xFFB85B11)
            shape("M12 6 L14 8 L18 9 L14 10 L12 12 L10 10 L6 9 L10 8 Z", 0xFFFFDA74)
        },
        mini { // Celadon teapot
            line("M17 10 C25 6 23 18 18 18", teal, 2.6)
            shape("M7 18 Q3 18 0 8 L4 9 Q6 13 10 12 Z", teal, 0xFF097B84)
            oval(5, 7, 15, 16, 0xFF9DE8D5, 0xFF13878C)
            box(8, 21, 9, 3, 1, 0xFF187469)
            oval(10, 1, 5, 5, honey, 0xFFDA862C)
            box(6, 5, 13, 4, 2, teal, 0xFF118683)
            line("M9 13 Q9 11 11 11", 0xFFEEFFF1, 1.7)
        },
        mini { // Osmanthus sprig
            shape("M3 24 Q0 19 0 13 Q9 13 12 22 Q14 13 24 12 Q23 20 18 24 Z",
                green, 0xFF297D47)
            line("M9 21 Q16 16 16 6 M13 16 L6 10", 0xFF8B5626, 2)
            oval(11, 1, 6, 6, honey)
            oval(16, 3, 6, 6, honey)
            oval(12, 6, 6, 6, honey)
            oval(14.5, 4.5, 4, 4, 0xFFF1751C)
            oval(1, 5, 8, 8, honey, 0xFFFF8A08)
            oval(3, 6, 3, 3, 0xFFFFF3A4)
        },
        mini { // Pomegranate
            shape("M9 8 L6 2 L10 4 L12 0 L14 4 L18 2 L15 8 Z", 0xFFFF8049, 0xFFB62028)
            shape("M8 6 C-1 8 0 21 8 24 H16 C24 21 25 8 16 6 Z", 0xFFFF9066, 0xFFCD113B)
            oval(8, 8, 13, 14, 0xFFFFE7B9)
            oval(10, 11, 4, 4, 0xFFE91F50)
            oval(15, 10, 4, 4, 0xFFB82549)
            oval(13, 16, 5, 4, 0xFFE43243)
            line("M5 14 L6 11", 0xFFFFD5A4, 1.6)
        },
        mini { // Moon-viewing pavilion
            box(4, 10, 3, 12, .8, 0xFFFF6247, 0xFFA83627)
            box(17, 10, 3, 12, .8, 0xFFFF6247, 0xFFA83627)
            box(3, 18, 18, 3, 1, honey, 0xFFBF621B)
            oval(10, 0, 4, 5, honey)
            shape("M0 7 Q6 9 12 2 Q18 9 24 7 L21 12 H3 Z", teal, 0xFF195586)
            box(3, 11, 18, 2, 1, honey)
            box(1, 21, 22, 3, 1, teal, 0xFF265870)
        },
    )
}
