package com.mi.oruviax.ui

// Each silhouette has a real contact edge at y = 24. The trim owns placement and spacing.
internal fun valentineProps(dark: Boolean): List<Ornament> = listOf(
    mini { // Single rose in a glass bud vase
        line("M12 18 Q11 12 12 8", 0xFF289361, 2)
        shape("M12 16 Q4 16 2 10 Q10 10 12 16 Z", 0xFF94DE6F, 0xFF1B995A)
        shape("M12 14 Q14 8 22 8 Q20 14 12 14 Z", 0xFFC6E95C, 0xFF329B54)
        shape("M5 4 Q9 0 12 2 Q17 0 19 4 Q19 11 12 12 Q5 10 5 4 Z", 0xFFFF8C94, 0xFFDD164B)
        shape("M5 4 Q12 4 15 11 Q6 13 5 4 Z", 0xFFFF6772, 0xFFB61242)
        line("M11 7 Q13 4 16 4", 0xFFFFDCC5, 1.6)
        shape("M9 15 H15 C15 18 20 20 16 24 H8 C4 20 9 18 9 15 Z",
            if (dark) 0xFFD5F6FF else 0xFFB7DBF2, 0xFF8078CD)
        box(8, 14, 8, 2.5, 1, 0xFFB7E7F8)
        oval(8, 19, 2.5, 3, 0xCCFFFFFF)
    },
    mini { // Chocolate-dipped strawberry
        shape("M2 11 Q2 5 12 5 Q22 5 22 11 C22 16 17 24 14 24 H10 C7 24 2 16 2 11 Z",
            0xFFFF775B, 0xFFDF184A)
        shape("M10 8 Q6 10 2 6 L9 5 L8 1 Q12 1 13 5 L20 2 L17 6 L22 8 Q16 10 13 8 L11 11 Z",
            0xFFBCDF58, 0xFF299853)
        oval(6, 11, 2, 2.5, 0xFFFFEBBC)
        oval(14, 10, 2, 2.5, 0xFFFFEBBC)
        shape("M3 15 C7 18 8 13 12 15 C16 18 17 14 21 14 Q18 22 14 24 H10 Q6 22 3 15 Z",
            if (dark) 0xFFD18558 else 0xFFAF6642, if (dark) 0xFF9E4C4E else 0xFF622339)
        line("M7 17 L10 21", 0xFFFFB282, 1.5)
    },
    mini { // Open velvet ring case
        box(2, 4, 20, 14, 4, 0xFFFB627D, 0xFF9E154D)
        box(4, 6, 16, 11, 3, if (dark) 0xFF852A57 else 0xFF681947)
        line("M7 16 C3 6 21 6 17 16", 0xFFFFD965, 2.4)
        shape("M6 5 L9 1 H15 L18 5 L12 11 Z", 0xFFACF4FF, 0xFF54A4EF)
        shape("M9 1 H15 L12 5 H6 Z M12 5 H16 L12 10 Z", 0xFFF7FFFF)
        box(1, 14, 22, 10, 2.5, 0xFFFF7493, 0xFFBE1A53)
        box(1, 14, 22, 3, 1.5, 0xFFFFB5B9)
        box(9, 15, 6, 4, 1, 0xFFFFE697, 0xFFED9B27)
    },
    mini { // Unwrapped chocolate
        box(4, 1, 16, 19, 2, if (dark) 0xFF8F4F39 else 0xFF632D2A)
        for (y in listOf(2, 8)) for (x in listOf(5, 12)) {
            box(x, y, 6, 5, 1, 0xFFD99562, 0xFF894332)
        }
        shape("M3 9 L8 13 L12 11 L17 14 L21 10 V22 H3 Z", 0xFFFFF0B0, 0xFFD69948)
        shape("M3 13 L9 16 L21 12 V23 Q21 24 20 24 H4 Q3 24 3 23 Z", 0xFFF96CA3, 0xFFBD1B5B)
        line("M5 17 L19 22", 0xFFFFC8CF, 2)
    },
    mini { // Perfume flacon with silk bow
        box(8, 1, 8, 5, 1.5, if (dark) 0xFFFFE18F else 0xFFFFCA56, 0xFFE59634)
        box(10, 5, 4, 6, 1, 0xFFC57432)
        box(3, 9, 18, 15, 4, 0xFFFFC4DA, 0xFFDB5692)
        box(5, 14, 14, 8, 2.5, 0xFFFF858E, 0xFFED426D)
        box(8, 14, 8, 6, 1, 0xFFFFF1DD)
        shape("M12 9 L4 5 Q2 10 5 13 L12 10 L19 13 Q22 10 20 5 Z", 0xFFDE4478, 0xFFA71A58)
        oval(10, 7, 4, 4, 0xFFFFDF93)
        line("M5 13 V18", 0xBFFFFFFF, 1.5)
    },
)

internal fun arborProps(dark: Boolean): List<Ornament> = listOf(
    mini { // Enamel watering can
        line("M9 13 Q7 1 15 3 Q19 4 18 11 M18 10 C24 8 24 21 18 20", 0xFF3FA58B, 2.5)
        shape("M8 21 L1 10 L4 9 L11 15 Z", 0xFF8FE4CB, 0xFF218C83)
        shape("M0 9 L4 6 L6 10 L2 12 Z", if (dark) 0xFFF6EDBE else 0xFFEBC264, 0xFFDE8736)
        box(7, 9, 13, 15, 2, 0xFF8EEFD1, 0xFF10827C)
        box(6, 9, 15, 3, 1.5, 0xFF2C938D)
        line("M10 14 V20", 0xFFB6FFE2, 1.7)
    },
    mini { // Acorn
        line("M12 9 Q10 4 15 2", if (dark) 0xFFECAB5E else 0xFF955E32, 2.8)
        shape("M4 11 H20 Q20 21 14 24 H10 Q4 21 4 11 Z", 0xFFFFD669, 0xFFD7792D)
        shape("M2 12 Q2 5 12 5 Q22 5 22 12 Q12 15 2 12 Z", 0xFFC67D45, 0xFF783E2D)
        line("M7 9 L9 8 M14 8 L16 9", 0xFFFFC27E, 1.6)
        line("M7 15 Q7 18 10 20", 0xFFFFE3A6, 1.8)
    },
    mini { // Nest box
        shape("M4 10 L12 4 L20 10 V23 H4 Z", 0xFFFFE78B, 0xFFEF9E43)
        line("M2 11 L12 2 L22 11", if (dark) 0xFFFF8970 else 0xFFDC5344, 3.6)
        oval(8, 9, 8, 8, 0xFF623F3D, 0xFF9B5334)
        box(9, 18, 6, 2, 1, 0xFFFFF1B2)
        box(2, 21, 20, 3, 1, 0xFFC07845, 0xFF8E4831)
    },
    mini { // Cactus in terracotta
        line("M12 17 V5 M12 12 H7 Q4 12 4 9 V8 M12 14 H17 Q20 14 20 11 V6",
            if (dark) 0xFF6ECE6F else 0xFF42994F, 4.7)
        line("M12 14 V5", 0xFFAEED70, 1.6)
        oval(9, 1, 6, 4, 0xFFFF938F, 0xFFE9536A)
        shape("M4 16 H20 L18 23 Q18 24 17 24 H7 Q6 24 6 23 Z", 0xFFFFB36F, 0xFFDC6543)
        box(3, 15, 18, 3.5, 1.5, 0xFFFFD086, 0xFFED8949)
    },
    mini { // Wellington boot
        shape("M4 3 H15 V14 Q23 15 23 20 V22 H3 Z", 0xFFFFDA54, 0xFFED8B20)
        box(3, 2, 13, 4, 1.5, if (dark) 0xFF90E2D4 else 0xFF239B9A)
        line("M7 8 V15", 0xFFFFF1AE, 2)
        shape("M3 20 H23 Q23 24 20 24 H12 L10 22 V24 H3 Z", 0xFF418C89, 0xFF185B6A)
        oval(11, 9, 3, 3, 0xFFFF9756)
    },
)

internal fun childrenProps(dark: Boolean): List<Ornament> = listOf(
    mini { // Toy rocket standing on its fins
        shape("M8 11 Q1 13 1 22 V24 H5 L9 18 H15 L19 24 H23 V22 Q23 13 16 11 Z",
            0xFFFF886D, 0xFFE63649)
        shape("M8 21 Q3 10 12 1 Q21 10 16 21 Z", 0xFFF2F8FF,
            if (dark) 0xFF92E3FF else 0xFF5FBCF4)
        shape("M7.7 7 Q9 3 12 1 Q15 3 16.3 7 Z", 0xFFFF7757, 0xFFE73946)
        oval(8.5, 9, 7, 7, 0xFF4072E0, 0xFF2B47A2)
        oval(10, 10, 3, 3, 0xFF88EDFC)
        box(8, 20, 8, 4, 1, 0xFFFFD65E, 0xFFFF8E21)
    },
    mini { // Beach ball
        shape("M12 2 C25 2 27 20 15 24 H9 C-3 20 -1 2 12 2 Z", 0xFFFFEEAC, 0xFFFFB940)
        shape("M8 9 Q12 2 18 4 C13 1 4 2 1.7 9 Q4 8 8 9 Z M8 9 Q12 9 21 6 Q24 10 23 15 Q16 9 8 9 Z",
            if (dark) 0xFFFF8581 else 0xFFFF655D, 0xFFD73254)
        shape("M8 9 Q2 11 3 20 Q5 23 9 24 Q5 18 8 9 Z M8 9 Q16 15 15 24 Q20 22 22 18 Q20 13 8 9 Z",
            0xFF6FE4FE, 0xFF1876DB)
        oval(5, 6, 6, 5, 0xFFFFFFFF, 0xFFFFF1D3)
    },
    mini { // Teddy bear
        oval(2, 1, 7, 7, 0xFFEDAE6C, 0xFFB06335)
        oval(15, 1, 7, 7, 0xFFEDAE6C, 0xFFB06335)
        box(5, 11, 14, 13, 5, 0xFFFFCA76, 0xFFAD613A)
        oval(1, 12, 8, 8, 0xFFF5B965, 0xFFC9783C)
        oval(15, 12, 8, 8, 0xFFF5B965, 0xFFC9783C)
        box(1, 17, 9, 7, 3, 0xFFFFD596, 0xFFCE7F42)
        box(14, 17, 9, 7, 3, 0xFFFFD596, 0xFFCE7F42)
        oval(3, 2, 18, 14, 0xFFFFDA8D, 0xFFDE8A42)
        oval(7, 7, 2.5, 3, 0xFF693734)
        oval(14.5, 7, 2.5, 3, 0xFF693734)
        oval(8, 10, 8, 5, 0xFFFFF1D0)
        oval(10, 10, 4, 2.5, 0xFF623530)
        box(7, 15, 10, 3, 1.5, if (dark) 0xFFFF7971 else 0xFFEA3A50)
    },
    mini { // Stacking rings
        oval(8, 1, 8, 8, 0xFFFFAB5C, 0xFFE95244)
        box(6, 7, 12, 5, 2.5, 0xFFFFED68, 0xFFF5A222)
        box(4, 11, 16, 5.5, 2.5, 0xFFADF57C, 0xFF36AA75)
        box(2, 15.5, 20, 5.5, 2.5, 0xFF97EAFF, 0xFF3271E9)
        box(1, 20, 22, 4, 2, if (dark) 0xFFFFA3B7 else 0xFFFF7A90, 0xFFEC3963)
        oval(9.5, 2, 3, 2, 0xFFFFF9C8)
    },
    mini { // Rubber duck
        shape("M8 11 Q13 16 23 11 C23 18 22 23 16 24 H8 Q0 23 4 14 Z", 0xFFFFEF6C, 0xFFF19D15)
        oval(3, 2, 14, 14, if (dark) 0xFFFFF896 else 0xFFFFE167, 0xFFFFB52E)
        shape("M5 9 L0 10 Q0 14 7 13 Z", 0xFFFF8A4E, 0xFFDA413F)
        oval(6, 6, 3, 3.5, 0xFF513633)
        shape("M8 17 Q12 18 19 15 Q17 22 10 21 Q7 20 8 17 Z", 0xFFFFFA98, 0xFFFFBF23)
        line("M10 4 Q13 4 14 7", 0xFFFFF8C2, 1.6)
    },
)

internal fun qixiProps(dark: Boolean): List<Ornament> = listOf(
    mini { // A crescent nested in cloud
        shape("M14 1 C0 2 1 20 13 21 Q22 21 23 11 C13 17 7 7 14 1 Z", 0xFFFFEA8B, 0xFFEB9843)
        shape("M4 24 C0 24 0 16 5 16 C7 10 14 11 15 17 C23 16 24 24 18 24 Z",
            if (dark) 0xFFF1F7FF else 0xFFC8D1FF, 0xFF9586DE)
        line("M6 19 Q8 19 9 17 Q10 15 12 17", 0xFFDFF6FF, 1.8)
    },
    mini { // Red thread and needle
        line("M7 22 L21 2", if (dark) 0xFFD9E6FF else 0xFF727BBA, 2.3)
        box(3, 7, 14, 16, 2, 0xFFFF8C93, 0xFFCB215C)
        line("M4 12 L16 9 M4 16 L16 13 M4 20 L16 17", 0xFFFFC2AD, 1.5)
        box(1, 5, 18, 4, 2, 0xFFFFDB8D, 0xFFE29145)
        box(1, 20, 18, 4, 2, 0xFFFFDB8D, 0xFFE29145)
        line("M16 14 Q23 15 22 23", 0xFFF45985, 1.8)
    },
    mini { // The bridge across the Milky Way
        line("M3 15 V8 M8 11 V5 M16 11 V5 M21 15 V8", 0xFFDB638D, 1.8)
        line("M2 10 Q12 1 22 10", if (dark) 0xFFFFADBB else 0xFFF06287, 2.4)
        shape("M1 24 V14 Q12 4 23 14 V24 H18 C18 12 6 12 6 24 Z", 0xFFC4BDFF, 0xFF7259B0)
        line("M1 14 Q12 4 23 14", 0xFFFFC267, 2)
        box(0, 21, 7, 3, 1, 0xFFAC8CEF)
        box(17, 21, 7, 3, 1, 0xFFAC8CEF)
    },
    mini { // Silk fan on a small lacquer stand
        shape("M0 10 Q12 -3 24 10 L12 22 Z", 0xFFFFB4CF, 0xFFB5429F)
        shape("M0 10 L5 6 L12 22 Z M9 4 Q12 3 15 4 L12 22 Z M19 6 L24 10 L12 22 Z",
            if (dark) 0xFFFFE1D0 else 0xFFFFD0B0, 0xFFF87388)
        line("M3 12 Q12 5 21 12", 0xFFFCEFCA, 1.7)
        box(5, 21, 14, 3, 1, 0xFFB56780, 0xFF824778)
        oval(10, 18, 4, 4, 0xFFFFE399)
    },
    mini { // Embroidered silk pouch
        line("M12 8 C3 9 4 0 8 2 Q11 3 12 8 Q13 3 16 2 C20 0 21 9 12 8", 0xFFFF8798, 2.4)
        shape("M8 8 H16 C20 10 24 21 17 24 H7 C0 21 4 10 8 8 Z",
            if (dark) 0xFFBCA4F9 else 0xFF9981ED, 0xFF6647B5)
        box(6, 7, 12, 3, 1.5, 0xFFFFE18C, 0xFFE99844)
        shape("M12 11 L14 15 L18 17 L14 19 L12 23 L10 19 L6 17 L10 15 Z", 0xFFFFE798)
        oval(10.5, 15.5, 3, 3, 0xFFDD5874)
    },
)

internal fun ninthProps(dark: Boolean): List<Ornament> = listOf(
    mini { // A sunrise behind two mountain ridges
        oval(2, 4, 10, 10, 0xFFFFCF59, 0xFFF06938)
        shape("M3 24 L14 3 Q15 1 16 3 L24 24 Z", if (dark) 0xFF96E2CB else 0xFF56BBB8, 0xFF2E7D88)
        shape("M15 3 L15 20 L23 24 L16 3 Z", 0x88376785)
        shape("M10.5 9.5 L14 3 Q15 1 16 3 L19 10 L15 8 L14 10 L13 8 Z", 0xFFFFF2CE)
        shape("M0 24 L6 12 Q7 10 8 12 L18 24 Z", 0xFFC6DE6C, 0xFF599250)
        shape("M7 12 L8 21 L18 24 L8 12 Z", 0x88428761)
    },
    mini { // Chrysanthemum wine
        box(9, 3, 6, 8, 2, 0xFFDFA85F, 0xFFA1532F)
        shape("M8 8 H16 C16 12 24 13 19 24 H5 C0 13 8 12 8 8 Z",
            if (dark) 0xFFFFF4C9 else 0xFFFFDA96, 0xFFE99A43)
        box(7, 1, 10, 4, 1.5, 0xFFCE6640, 0xFF923C2B)
        line("M8 9 H16 L21 15", 0xFFDD4145, 2.4)
        shape("M12 12 L17 17 L12 22 L7 17 Z", 0xFFF8583B, 0xFFAF2030)
        oval(10.5, 15.5, 3, 3, 0xFFFFDF88)
        line("M6 15 Q5 17 6 20", 0xAAFFFFDD, 1.6)
    },
    mini { // Hilltop pavilion
        box(5, 10, 3, 13, 1, 0xFFED7440, 0xFFB33928)
        box(16, 10, 3, 13, 1, 0xFFED7440, 0xFFB33928)
        line("M12 2 V6", 0xFFFFB346, 2.5)
        shape("M0 9 Q6 10 12 3 Q18 10 24 9 L20 13 H4 Z", if (dark) 0xFF8DD8BD else 0xFF54B59B, 0xFF176975)
        shape("M12 4 L9 10 H15 Z", 0xFF98E3AF)
        box(3, 12, 18, 2.5, 1, 0xFFFFB73A)
        box(4, 18, 16, 3, 1, 0xFFE65732)
        box(2, 21, 20, 3, 1, if (dark) 0xFFE9C48A else 0xFFC1906A)
    },
    mini { // Layered Chongyang cake
        line("M9 2 V13", if (dark) 0xFFFFD170 else 0xFFD38831, 1.8)
        shape("M9 1 L20 4 L9 8 Z", 0xFFFF7144, 0xFFCB242D)
        box(2, 11, 20, 13, 2, 0xFFFFE9AB, 0xFFF1A64A)
        box(2, 15, 20, 2.5, 0.6, 0xFFC56241)
        box(2, 20, 20, 2, 0.6, 0xFFA84632)
        box(2, 10, 20, 4, 2, 0xFFFFF0BF, 0xFFFFD073)
        oval(13, 8, 5, 4, 0xFFFF7561, 0xFFCF302E)
    },
    mini { // Sprig of red dogwood berries
        shape("M11 16 Q0 16 0 6 Q10 5 11 16 Z", 0xFFB7D351, 0xFF4B9139)
        shape("M12 14 Q12 3 23 2 Q23 13 12 14 Z", 0xFF95D860, 0xFF2D8A52)
        line("M6 10 L14 19 M18 7 L9 19", 0xFF518742, 1.6)
        oval(4, 3, 7, 8, if (dark) 0xFFFF9564 else 0xFFFF7755, 0xFFC8342C)
        oval(2, 12, 9, 10, 0xFFFFB559, 0xFFE84731)
        oval(13, 11, 9, 11, 0xFFFF8640, 0xFFD4252C)
        box(7, 15, 10, 9, 4, 0xFFFF7D59, 0xFFBD1E2D)
        oval(5, 13, 3, 2, 0xFFFFF1CB)
        oval(9, 16, 3, 2, 0xFFFFE2B2)
    },
)
