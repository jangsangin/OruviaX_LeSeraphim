package com.mi.oruviax.ui

// Every prop rests on y = 24, like the sets in LunarFestivalProps.kt and GardenHolidayProps.kt.

private fun handFlag(dark: Boolean) = mini {
    line("M3 2 V22", if (dark) 0xFFE2E6EE else 0xFF8A94A8, 1.8)
    taegeukgi(4.2, 2.2, 19.2, dark)
    box(0, 21, 7, 3, 1, 0xFFC8884E, 0xFF875029)
}

private fun mugunghwa() = mini {
    line("M12 12 V22", 0xFF2C8E55, 2.4)
    shape("M12 22 Q2 22 1 15 Q10 14 12 22 Z M12 22 Q22 22 23 15 Q14 14 12 22 Z", 0xFF86CC62, 0xFF248A55)
    shape(petals(12.0, 10.0, 5, 10.0, 5.2), 0xFFFFC9DF, 0xFFEE7BAA)
    shape(petals(12.0, 10.0, 5, 5.6, 1.8), 0xFFC21E56)
    line("M12 10 L14.5 5.5", 0xFFFFE88E, 2)
    box(7, 21, 10, 3, 1.5, 0xFF7FB95A, 0xFF3F8344)
}

private fun buk(dark: Boolean) = mini { // Barrel drum
    shape("M3 8 Q0 15 3 22 H21 Q24 15 21 8 Z", 0xFFFF6A4F, 0xFFB9173A)
    oval(3, 4, 18, 8, 0xFFFFF6DC, 0xFFEFD3A0)
    line("M4 12 L8 20 L12 12 L16 20 L20 12", if (dark) 0xFFFFDB79 else 0xFFFFC94D, 1.5)
    box(3, 20, 18, 4, 1.5, 0xFF45A58E, 0xFF1D6C69)
    line("M15 7 L21 1", 0xFFB57642, 2)
    oval(13, 5.5, 4, 3.4, 0xFFE8554B)
}

private fun bronzeBell(dark: Boolean) = mini {
    line("M9 4 Q9 1 12 1 Q15 1 15 4", if (dark) 0xFFF0D48C else 0xFFA9782F, 2)
    shape("M5 21 Q4 4 12 4 Q20 4 19 21 Z", 0xFF8FC7AE, 0xFF35695F)
    line("M5.6 10 H18.4 M5 17.5 H19", 0xFFE8D08A, 1.3)
    oval(9.5, 11.5, 5, 5, 0xFFF1DC9A, 0xFFC28F39)
    box(3, 20, 18, 4, 1.5, 0xFF74AE98, 0xFF2B5952)
}

private fun steamedCup(glaze: Long, shade: Long, dark: Boolean) = mini {
    line("M9 8 C11 5 7 5 9 1 M15 8 C17 5 13 5 15 1", if (dark) 0xFFFFEBD1 else 0xFFB28A6B, 1.5)
    shape("M3 10 H21 Q21 22 15 23 H9 Q3 22 3 10 Z", glaze, shade)
    oval(3, 8, 18, 5, 0xFFF7F4E8)
    oval(5, 9, 14, 3, 0xFFB98139)
    box(7, 21, 10, 3, 1, glaze, shade)
}

internal fun seollalProps(dark: Boolean): List<Ornament> = listOf(
    mini { // 떡국
        line("M9 6 C11 4 7 3 9 1 M15 6 C17 4 13 3 15 1", if (dark) 0xFFFFEBD1 else 0xFFB28A6B, 1.4)
        shape("M0 11 H24 Q23 22 16 23 H8 Q1 22 0 11 Z", 0xFFFFFFFF, if (dark) 0xFFBBD2F2 else 0xFF8FB2E2)
        oval(0, 7.5, 24, 7, 0xFFEAF1FB, 0xFFC5D6EE)
        oval(2, 8.5, 20, 5, 0xFFF5D9A0)
        oval(4, 8.5, 6, 3.4, 0xFFFFFFFF)
        oval(9, 10, 6, 3.4, 0xFFFFFDF4)
        oval(14, 8.5, 6, 3.4, 0xFFFFFFFF)
        line("M10 9 L12 8.5 M17 11.5 L15.5 12.3", 0xFF3E8F4B, 1.3)
        line("M3 16 Q12 21 21 16", 0xFF4C7FC9, 1.3)
        box(7, 21, 10, 3, 1, 0xFFDDE8F7, 0xFF86A9DA)
    },
    mini { // 윷
        box(1, 8, 5, 16, 2.4, 0xFFFFE2A8, 0xFFC98544)
        box(7, 3, 5, 21, 2.4, 0xFFFFE2A8, 0xFFC98544)
        box(13, 6, 5, 18, 2.4, 0xFFD89A58, 0xFF8F5430)
        box(19, 10, 5, 14, 2.4, 0xFFFFE2A8, 0xFFC98544)
        line("M2.5 13 L4.5 15 M4.5 13 L2.5 15 M8.5 8 L10.5 10 M10.5 8 L8.5 10 M8.5 15 L10.5 17 M10.5 15 L8.5 17 " +
            "M20.5 15 L22.5 17 M22.5 15 L20.5 17", 0xFF74401F, 1)
    },
    mini { // 방패연
        line("M12 20 Q18 20 17 22", if (dark) 0xFFE2E6EE else 0xFF8A94A8, 1.3)
        box(3, 0, 18, 21, 1, if (dark) 0xFFFFFFFF else 0xFF9AA6BF)
        box(3.8, .8, 16.4, 19.4, .6, 0xFFFFFDF4)
        box(3.8, .8, 16.4, 5, .6, 0xFFF0474B)
        box(3.8, 15.2, 16.4, 5, .6, 0xFF2C6FD8)
        line("M4 1 L20 20 M20 1 L4 20", 0x88A9783F, .8)
        oval(8, 6.5, 8, 8, 0xFFFFC73A)
        oval(10, 8.5, 4, 4, 0xFFFFFDF4)
        box(7, 21.5, 10, 2.5, 1, 0xFFC8884E, 0xFF875029)
    },
    mini { // Mandarin
        shape("M12 10 Q3 11 1 4 Q9 1 12 10 Z M12 9 Q13 1 22 1 Q21 9 12 9 Z", 0xFF8BD740, 0xFF258C43)
        shape("M12 8 C23 4 26 21 16 24 H8 C-2 21 1 4 12 8 Z", if (dark) 0xFFFFDF76 else 0xFFFFB42A, 0xFFF8690B)
        line("M6 15 Q6 12 9 12", 0xFFFFF1A3, 2.3)
        oval(10, 8, 4, 2, 0xFF46862F)
    },
    mini { // New Year's money in a white envelope
        box(3, 3, 18, 21, 1.5, if (dark) 0xFFFFFFFF else 0xFFC3CCDD)
        box(4, 4, 16, 20, 1, 0xFFFFFDF6, 0xFFE8E4D6)
        shape("M4 4 H20 L12 12 Z", 0xFFF1ECDD, 0xFFD5CDB8)
        box(10, 9, 4, 15, .4, 0xFFF0524F, 0xFFC0213D)
        shape(petals(12.0, 15.0, 5, 5.0, 2.2), 0xFFFFD968, 0xFFF0982A)
        oval(10.7, 13.7, 2.6, 2.6, 0xFFE2453F)
    },
)

internal fun daeboreumProps(dark: Boolean): List<Ornament> = listOf(
    mini { // 청사초롱
        line("M12 0 V3", if (dark) 0xFFFFDB79 else 0xFFB67A32, 2)
        box(5, 2, 14, 2.5, 1, 0xFFFFD873, 0xFFDD8B25)
        box(4, 4, 16, 9, 1, 0xFFFF6A5E, 0xFFDB2947)
        box(4, 12, 16, 9, 1, 0xFF4BA3F2, 0xFF1D57B8)
        oval(8, 8, 8, 9, 0x99FFF2A8)
        line("M8 4 V21 M16 4 V21", 0x66FFFFFF, 1)
        box(5, 20.5, 14, 3.5, 1, 0xFFFFD873, 0xFFDD8B25)
    },
    mini { // Walnut
        oval(2, 4, 20, 20, 0xFFE3AC6B, 0xFF9A5A33)
        line("M12 4.6 V23", 0xFF7A4327, 2)
        line("M8 8 Q4 11 8 14 Q5 17 8 20 M16 8 Q20 11 16 14 Q19 17 16 20", if (dark) 0xFFFFD9A0 else 0xFF87502E, 1.5)
    },
    mini { // 오곡밥 in a brass bowl
        oval(3, 4, 18, 13, 0xFFC98A78, 0xFF7E4047)
        for ((x, y) in listOf(6 to 7, 11 to 5, 15 to 8, 9 to 9)) oval(x, y, 3, 2.4, 0xFFFFE9B0)
        for ((x, y) in listOf(13 to 10, 8 to 6, 17 to 10)) oval(x, y, 2.4, 2.4, 0xFF4A2734)
        shape("M1 11 H23 Q22 21 16 23 H8 Q2 21 1 11 Z", if (dark) 0xFFFFE696 else 0xFFFFD25E, 0xFFC47C20)
        line("M4 15 Q5 19 9 20", 0xFFFFF6CF, 1.6)
        box(7, 21, 10, 3, 1, 0xFFF2B641, 0xFFB46E1C)
    },
    mini { // Peanuts
        shape("M1 17 C0 11 6 9 9 12 C12 8 19 7 20 12 C21 17 14 19 11 17 C9 21 2 22 1 17 Z", 0xFFFFDB94, 0xFFC98544)
        shape("M8 20 C8 16 13 15 15 17 C18 14 24 15 24 19 C24 24 19 24 16 23 C13 25 8 24 8 20 Z", 0xFFF3C67B, 0xFFB57039)
        line("M4 15 L6 17 M14 11 L16 13 M11 19 L12 21 M19 18 L21 20", 0xFF9A5A33, 1.2)
    },
    mini { // Torch for 쥐불놀이
        shape("M12 0 Q20 7 18 12 Q16 17 12 17 Q8 17 6 12 Q6 8 9 7 Q12 5 12 0 Z", 0xFFFF9D3C, 0xFFEA3B30)
        shape("M12 6 Q16 11 14 14 Q12 16 10 14 Q8 11 12 6 Z", 0xFFFFF3A6)
        box(6, 14, 12, 8, 2, if (dark) 0xFFB9C3D6 else 0xFF7C879E, 0xFF414C66)
        oval(8, 16, 2, 2, 0xFFFFC94D)
        oval(13.5, 17, 2, 2, 0xFFFFC94D)
        box(4, 21, 16, 3, 1, 0xFF5C6780, 0xFF333D55)
    },
)

internal fun danoProps(dark: Boolean): List<Ornament> {
    val old = dragonBoatProps(dark)
    return listOf(
        buk(dark),
        old[3], // Embroidered herb sachet
        mini { // A swing between two posts
            line("M4 22 V2 M20 22 V2", 0xFFB5713F, 2.6)
            line("M2 3 H22", 0xFFD89256, 3)
            line("M9 4 L8 16 M15 4 L16 16", if (dark) 0xFFFFE3A6 else 0xFFCB8E3B, 1.3)
            box(6, 15, 12, 3, 1, 0xFFFF6A5E, 0xFFC7233F)
            box(1, 21, 22, 3, 1, 0xFF79BE62, 0xFF2F8150)
        },
        old[4], // Mugwort and sweet flag
        mini { // 수리취떡 stamped with a cartwheel
            oval(2, 12, 20, 11, 0xFF4E9A52, 0xFF1F5E3B)
            oval(2, 6, 20, 13, if (dark) 0xFFA4D884 else 0xFF7FBE62, 0xFF3E8B49)
            oval(6, 8.6, 12, 7.6, 0xFF2F7542)
            oval(7.3, 9.5, 9.4, 5.8, 0xFF8FCB70)
            line("M8 12.4 H16 M12 10 V15 M9.4 10.6 L14.6 14.2 M14.6 10.6 L9.4 14.2", 0xFF2F7542, .9)
            box(1, 21, 22, 3, 1.5, 0xFFD89A58, 0xFF8F5430)
        },
    )
}

internal fun chuseokProps(dark: Boolean): List<Ornament> {
    val old = midAutumnProps(dark)
    return listOf(
        mini { // 송편 on pine needles
            line("M1 21 L8 17 M5 23 L11 17 M23 21 L16 17 M19 23 L13 17", 0xFF2E8B57, 1.5)
            shape("M6 11 Q12 0 18 11 Q12 15 6 11 Z", 0xFFFFD0DC, 0xFFF08CA9)
            shape("M0 19 Q5 8 12 18 Q7 24 0 19 Z", 0xFFFFFFFF, if (dark) 0xFFD9DEE8 else 0xFFBBC5D6)
            shape("M12 18 Q19 8 24 19 Q17 24 12 18 Z", 0xFFB5DE8A, 0xFF5B9F4D)
            line("M8 10 Q12 7 16 10 M3 17.5 Q6 14 9 17 M15 17 Q18 14 21 17.5", 0x66704030, 1)
            box(2, 21, 20, 3, 1.5, 0xFFD89A58, 0xFF8F5430)
        },
        mini { // Persimmon
            shape("M12 7 C23 4 26 20 17 24 H7 C-2 20 1 4 12 7 Z", if (dark) 0xFFFFB85A else 0xFFFF9C38, 0xFFE4511C)
            shape("M12 9 L4 10 L7 6 L4 3 L10 4 L12 0 L14 4 L20 3 L17 6 L20 10 Z", 0xFF93C95A, 0xFF33803F)
            line("M5 15 Q5 12 7.5 11.5", 0xFFFFE9B0, 2)
        },
        mini { // Ripe rice, tied
            line("M12 21 Q11 10 4 5 M12 21 V4 M12 21 Q13 10 20 5", if (dark) 0xFFF6D77A else 0xFFC99022, 1.6)
            for ((x, y) in listOf(1 to 5, 3 to 2, 5 to 7, 9 to 2, 12 to 0, 12 to 5, 16 to 2, 19 to 3, 17 to 7, 20 to 7)) {
                oval(x, y, 3.2, 4.4, 0xFFFFE07A, 0xFFE49A22)
            }
            shape("M9 14 H15 L18 24 H6 Z", 0xFFE8C25A, 0xFFB07A25)
            box(8, 14, 8, 3, 1, 0xFFEF5148, 0xFFBE2139)
        },
        old[3], // Pomegranate
        mini { // Chestnut
            shape("M12 2 Q24 10 22 19 Q20 24 16 24 H8 Q4 24 2 19 Q0 10 12 2 Z", if (dark) 0xFFD28A57 else 0xFFB4683B, 0xFF6C3322)
            shape("M3 19 Q12 15 21 19 Q20 24 16 24 H8 Q4 24 3 19 Z", 0xFFF3CF9A, 0xFFCE9458)
            line("M7 13 Q8 9 11 7", 0xFFFFD0A0, 1.8)
        },
    )
}

internal fun samiljeolProps(dark: Boolean): List<Ornament> = listOf(
    handFlag(dark),
    mugunghwa(),
    mini { // 독립문
        box(1, 4, 22, 20, 1, if (dark) 0xFFF3EEDF else 0xFFD9D1BD, 0xFFA09580)
        box(0, 2, 24, 4, 1, 0xFFF8F4E8, 0xFFC4BAA3)
        shape("M7 24 V15 Q7 10 12 10 Q17 10 17 15 V24 Z", 0xFF5B6684, 0xFF35405C)
        box(8, 6.5, 8, 2.4, .5, 0xFF6F654F)
        line("M2 12 H5 M2 17 H5 M19 12 H22 M19 17 H22", 0xFF8D826C, 1)
    },
    buk(dark),
    mini { // Torch
        shape("M12 0 Q20 6 17 12 Q15 15 12 15 Q9 15 7 12 Q6 8 9 7 Q12 5 12 0 Z", 0xFFFFA63F, 0xFFE93A31)
        shape("M12 6 Q15 10 14 12 Q12 14 10 12 Q9 10 12 6 Z", 0xFFFFF3A6)
        shape("M6 13 H18 L15 17 H9 Z", 0xFFFFD873, 0xFFCE8125)
        shape("M9.5 16 H14.5 L13.5 24 H10.5 Z", 0xFFC07A48, 0xFF7E4428)
        box(7, 22, 10, 2, 1, 0xFF9A5A33)
    },
)

internal fun laborProps(dark: Boolean): List<Ornament> = listOf(
    mini { // Toolbox
        line("M8 9 V6 Q8 4 10 4 H14 Q16 4 16 6 V9", if (dark) 0xFFD3DBEA else 0xFF5C6780, 2.2)
        box(0, 9, 24, 15, 2, 0xFFFF6F5B, 0xFFC7233F)
        box(0, 13, 24, 3, .5, 0xFF9E1A34)
        box(4, 12, 4, 6, 1, 0xFFFFE08A, 0xFFE49A22)
        box(16, 12, 4, 6, 1, 0xFFFFE08A, 0xFFE49A22)
    },
    mini { // Cog
        shape(petals(12.0, 13.0, 8, 11.0, 3.4, 22.5), if (dark) 0xFFC3D2EA else 0xFF8FA4C7, 0xFF516794)
        oval(4, 5, 16, 16, 0xFFB3C4E0, 0xFF6178A6)
        oval(8.5, 9.5, 7, 7, 0xFF394A70)
        box(6, 21, 12, 3, 1, 0xFF6F86B4, 0xFF425684)
    },
    mini { // Traffic cone
        shape("M10 2 Q12 0 14 2 L20 22 H4 Z", 0xFFFF9A3E, 0xFFE9501F)
        shape("M8.2 8 H15.8 L17 12 H7 Z M6 15.5 H18 L19 19 H5 Z", 0xFFFFF7E6)
        box(1, 21, 22, 3, 1, 0xFFFF8433, 0xFFC93F1B)
    },
    steamedCup(0xFF72D2E8, 0xFF2A78BD, dark),
    mini { // Hammer on a block
        line("M12 5 V20", 0xFFC98544, 3)
        shape("M4 2 H17 Q21 2 22 7 H17 V9 H4 Z", if (dark) 0xFFDDE5F2 else 0xFFA3B1CA, 0xFF5C6B8C)
        box(3, 19, 18, 5, 1.5, 0xFFD89A58, 0xFF8F5430)
    },
)

internal fun parentsProps(dark: Boolean): List<Ornament> = listOf(
    mini { // Carnations in a pot
        line("M7 14 V9 M12 14 V6 M17 14 V9", 0xFF2E9A58, 1.8)
        for ((x, y) in listOf(6.5 to 8.0, 17.5 to 8.0, 12.0 to 5.5)) {
            shape(petals(x, y, 8, 5.4, 2.2), 0xFFFF7C8C, 0xFFD32349)
            shape(petals(x, y, 6, 3.0, 1.3, 15.0), 0xFFFFC2C6)
        }
        shape("M4 14 H20 L18 24 H6 Z", if (dark) 0xFFFFF7E6 else 0xFFFFE3B8, 0xFFDDA267)
        box(3, 13, 18, 3, 1, 0xFFFFF3D9, 0xFFEBBE85)
    },
    mini { // Gift
        box(2, 10, 20, 14, 1.5, 0xFFFFD36B, 0xFFEE9A2B)
        box(1, 8, 22, 5, 1.5, 0xFFFFE79D, 0xFFF4AE3E)
        box(10, 8, 4, 16, .4, 0xFFF0506A, 0xFFC21E4B)
        shape("M12 8 Q3 9 4 3 Q9 1 12 8 Z M12 8 Q21 9 20 3 Q15 1 12 8 Z", 0xFFFF7C8C, 0xFFCE2350)
    },
    mini { // Thank-you card
        box(3, 2, 18, 22, 1.5, if (dark) 0xFFFFFFFF else 0xFFD8A7AF)
        box(4, 3, 16, 21, 1, 0xFFFFFAF0, 0xFFFFE4DE)
        shape("M12 15 C2 8 7 3 12 7 C17 3 22 8 12 15 Z", 0xFFFF7088, 0xFFDA2750)
        line("M7 18 H17 M9 21 H15", 0xFFD59AA0, 1.3)
    },
    steamedCup(0xFFA8DCCB, 0xFF3E8F86, dark),
    mini { // Cake
        line("M12 2 V8", 0xFF5CA8EE, 2)
        oval(10.5, 0, 3, 3.5, if (dark) 0xFFFFE27A else 0xFFFFAF2E)
        box(2, 9, 20, 13, 2.5, 0xFFFFFDF4, 0xFFFFD6CB)
        shape("M2 11 Q2 8 5 8 H19 Q22 8 22 11 V14 Q19 17 17 14 Q14.5 17 12 14 Q9.5 17 7 14 Q5 17 2 14 Z",
            0xFFFF9BAB, 0xFFF0577A)
        box(0, 21, 24, 3, 1.5, 0xFFBBD2F2, 0xFF6C93CE)
    },
)

internal fun buddhaProps(dark: Boolean): List<Ornament> = listOf(
    lanternProps(dark)[4], // Lotus candle
    mini { // 목탁
        line("M15 14 L23 6", 0xFF9A5A33, 2.6)
        oval(1, 7, 18, 16, if (dark) 0xFFE9A968 else 0xFFC98049, 0xFF7E4428)
        line("M3 17 Q9 20 16 17", 0xFF4A2418, 2)
        oval(5, 11, 3, 3, 0xFF4A2418)
        line("M5 10 Q8 8 11 9", 0xFFFFD9A8, 1.5)
        box(3, 21, 14, 3, 1, 0xFFE8554B, 0xFFAF2139)
    },
    mini { // Three-storey stone pagoda
        line("M12 0 V4", if (dark) 0xFFF3EEDF else 0xFF8D826C, 1.8)
        box(9, 4, 6, 3, .4, 0xFFE4DCCB, 0xFFB3A791)
        box(8, 9, 8, 3.5, .4, 0xFFE4DCCB, 0xFFB3A791)
        box(7, 14, 10, 4.5, .4, 0xFFE4DCCB, 0xFFB3A791)
        shape("M6 7 L9 3 H15 L18 7 Z M5 12 L8 7.6 H16 L19 12 Z M3 17 L7 12.6 H17 L21 17 Z",
            if (dark) 0xFFF3EEDF else 0xFFCFC5AF, 0xFF948873)
        box(4, 18, 16, 3.5, .5, 0xFFD5CCB8, 0xFFA0947E)
        box(1, 21, 22, 3, 1, 0xFFBDB29B, 0xFF847863)
    },
    mini { // A round paper lantern in the temple colours
        line("M12 0 V4", if (dark) 0xFFFFDB79 else 0xFFB67A32, 1.6)
        oval(1, 3, 22, 19, 0xFFFFE47A, 0xFFF0982A)
        shape("M9 3.5 C1 8 1 17 9 21.6 C5 17 5 8 9 3.5 Z M15 3.5 C23 8 23 17 15 21.6 C19 17 19 8 15 3.5 Z", 0xFF3C9DE0)
        shape("M10.5 3 C7 9 7 16 10.5 22 H13.5 C17 16 17 9 13.5 3 Z", 0xFFF2575A)
        box(6, 3, 12, 2.6, 1, 0xFF2F9B62)
        box(6, 20.5, 12, 3.5, 1, 0xFF2F9B62, 0xFF1A6A48)
    },
    bronzeBell(dark),
)

internal fun memorialProps(dark: Boolean): List<Ornament> = listOf(
    mini { // White chrysanthemums
        line("M8 12 L11 21 M16 12 L13 21 M12 9 V21", 0xFF3C8459, 1.8)
        for ((x, y) in listOf(6.5 to 9.0, 17.5 to 9.0, 12.0 to 6.5)) {
            shape(petals(x, y, 10, 6.2, 2.0), if (dark) 0xFFC6CFE0 else 0xFF94A0B8)
            shape(petals(x, y, 10, 5.5, 1.5), 0xFFFFFFFF, 0xFFE0E6F0)
            oval(x - 1.6, y - 1.6, 3.2, 3.2, 0xFFEBCB5C)
        }
        shape("M7 17 H17 L14 24 H10 Z", 0xFF6C7C9C, 0xFF3D4A68)
    },
    mini { // Candle
        shape("M12 0 Q16 5 14 8 Q12 10 10 8 Q8 5 12 0 Z", 0xFFFFE48A, 0xFFF29A35)
        line("M12 8 V11", 0xFF5D5A66, 1.2)
        box(8, 10, 8, 12, 1.5, if (dark) 0xFFFFFFFF else 0xFFE5E9F2, 0xFFB9C3D6)
        box(4, 21, 16, 3, 1.5, 0xFF8793AD, 0xFF4B5876)
    },
    mini { // Memorial tower
        shape("M11 0 H13 L15 20 H9 Z", if (dark) 0xFFE6EBF5 else 0xFFB4BFD3, 0xFF75829F)
        shape("M12 0 H13 L15 20 H12 Z", 0x55495675)
        box(5, 18, 14, 4, .6, 0xFFC4CDDD, 0xFF8390AC)
        box(1, 21, 22, 3, 1, 0xFF9AA6BF, 0xFF5F6C8A)
    },
    mugunghwa(),
    mini { // Incense
        line("M9 14 V6 M12 14 V4 M15 14 V6", 0xFFA6613A, 1.2)
        line("M12 3 Q9 2 12 0 M15 5 Q18 3 16 1", if (dark) 0xB3E6EBF5 else 0x998793AD, 1.1)
        shape("M3 13 H21 Q21 21 16 22 H8 Q3 21 3 13 Z", 0xFF9DB0A7, 0xFF486259)
        box(1, 12, 22, 3, 1.2, 0xFFB4C5BC, 0xFF6E877D)
        box(6, 21, 3, 3, 1, 0xFF486259)
        box(15, 21, 3, 3, 1, 0xFF486259)
    },
)

internal fun constitutionProps(dark: Boolean): List<Ornament> = listOf(
    handFlag(dark),
    mini { // Scales
        line("M12 3 V21 M3 6 H21", if (dark) 0xFFFFE08A else 0xFFD08E24, 2)
        line("M5 6 L2 14 M5 6 L8 14 M19 6 L16 14 M19 6 L22 14", 0xFFB67A32, 1)
        shape("M0 14 H10 Q9 18 5 18 Q1 18 0 14 Z M14 14 H24 Q23 18 19 18 Q15 18 14 14 Z", 0xFFFFE08A, 0xFFDD9330)
        oval(10, 0, 4, 4, 0xFFFFE08A, 0xFFDD9330)
        box(5, 21, 14, 3, 1.2, 0xFFE9AE45, 0xFFA96B20)
    },
    mini { // National Assembly dome
        shape("M5 11 Q5 2 12 2 Q19 2 19 11 Z", if (dark) 0xFF9ED8C6 else 0xFF6DB5A4, 0xFF34796F)
        box(1, 10, 22, 3, .8, 0xFFF3EEDF, 0xFFC6BCA6)
        for (x in listOf(2, 6, 10.5, 15, 19)) box(x, 12, 3, 9, .4, 0xFFE9E3D3, 0xFFB0A58F)
        box(0, 21, 24, 3, .8, 0xFFD5CCB8, 0xFF9B8F79)
    },
    mugunghwa(),
    mini { // Gavel
        line("M11 11 L22 18", 0xFFB5713F, 2.8)
        shape("M3 9 L10 1 L16 7 L9 15 Z", 0xFFD98F54, 0xFF7E4428)
        line("M5 7 L12 13 M8 3.6 L15 9.6", if (dark) 0xFFFFE08A else 0xFFF2B641, 1.6)
        box(1, 20, 16, 4, 1.5, 0xFFC27A48, 0xFF74402A)
    },
)

internal fun liberationProps(dark: Boolean): List<Ornament> = listOf(
    handFlag(dark),
    bronzeBell(dark),
    mini { // Dove on an olive branch
        line("M1 21 Q12 24 23 20", 0xFF7B9A48, 2)
        shape("M3 23 Q3 17 8 17 Q8 22 3 23 Z M16 22 Q17 17 23 17 Q22 22 16 22 Z", 0xFF9BCB62, 0xFF3F8A4B)
        shape("M2 8 L7 7 Q8 3 12 4 Q15 5 14 9 L23 11 Q19 19 11 20 Q5 19 6 11 Z",
            0xFFFFFFFF, if (dark) 0xFFC9D6EE else 0xFF9DB2D8)
        shape("M12 10 Q19 2 23 2 Q23 11 15 16 Q12 15 12 10 Z", 0xFFF4F8FF, if (dark) 0xFFB4C6E6 else 0xFF8AA3CE)
        shape("M7 7 L2 8 L6.6 9.6 Z", 0xFFFFAE33)
        oval(8.6, 6, 1.7, 1.7, 0xFF2A3350)
        box(4, 22, 16, 2, 1, 0xFF7B9A48)
    },
    mugunghwa(),
    buk(dark),
)

internal fun gaecheonProps(dark: Boolean): List<Ornament> = listOf(
    childrenProps(dark)[2], // The bear of the founding legend
    mini { // Garlic
        shape("M11 0 Q13 0 13 2 Q13 7 18 9 Q24 13 21 20 Q19 24 12 24 Q5 24 3 20 Q0 13 6 9 Q11 7 11 2 Z",
            0xFFFFFFFF, if (dark) 0xFFE3CFE6 else 0xFFC8A9CF)
        line("M12 8 V22 M10 9 Q4 14 7 21 M14 9 Q20 14 17 21", 0xFFB487BD, 1.2)
    },
    handFlag(dark),
    dragonBoatProps(dark)[4], // Mugwort
    buk(dark),
)

internal fun hangulProps(dark: Boolean): List<Ornament> = listOf(
    mini { // ㄱ type block
        box(1, 3, 22, 21, 3, 0xFFFF8A72, 0xFFD5304A)
        box(3.5, 5.5, 17, 16, 2, 0xFFFFFDF4, 0xFFFFEBCB)
        line("M8 10 H16 V18", 0xFF27304F, 2.8)
    },
    mini { // Brushes in a jar
        line("M8 14 L5 4 M12 14 V3 M16 14 L19 5", 0xFFD89A58, 2)
        shape("M3.4 6 L3 0 L7 5 Z M10.4 4 L12 -0.5 L13.6 4 Z M17.4 6 L20.6 1 L20.4 7 Z", if (dark) 0xFF9AA6C8 else 0xFF27304F)
        shape("M5 11 H19 L18 24 H6 Z", 0xFFF7FBFF, 0xFF9CBBE6)
        line("M6 15 Q12 19 18 15 M6.5 20 H17.5", 0xFF3C6FC4, 1.3)
    },
    mini { // King Sejong's rain gauge, 측우기
        box(6, 1, 12, 16, 1, if (dark) 0xFFB9C9E3 else 0xFF8296BA, 0xFF465A84)
        oval(6, 0, 12, 4, 0xFF2F3E61)
        line("M7 8 H17 M7 13 H17", 0xFFD5E0F2, 1.1)
        box(1, 16, 22, 8, 1, 0xFFE4DCCB, 0xFF9C907F)
        line("M6 20 H18", 0xFF7D7263, 1.2)
    },
    mini { // ㅎ type block
        box(1, 3, 22, 21, 3, 0xFF74C4F6, 0xFF2464C6)
        box(3.5, 5.5, 17, 16, 2, 0xFFFFFDF4, 0xFFE6F0FF)
        line("M10 8 H14 M7 11 H17", 0xFF27304F, 1.9)
        oval(8, 12.6, 8, 7.4, 0xFF27304F)
        oval(10, 14.6, 4, 3.4, 0xFFF1F6FF)
    },
    mini { // Scroll
        box(4, 3, 16, 18, .6, 0xFFFFFAE6, 0xFFEAD9B2)
        line("M9 7 V11 M9 14 V17 M15 7 V9 M15 12 V17", 0xFF27304F, 1.7)
        line("M12 7 V17", 0xFF8D826C, .8)
        box(1, 1, 22, 4, 2, 0xFFC27A48, 0xFF7E4428)
        box(1, 20, 22, 4, 2, 0xFFC27A48, 0xFF7E4428)
    },
)
