package com.mi.oruviax.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.mi.oruviax.ui.season.Holiday

internal fun Holiday.cardProps(dark: Boolean): List<Ornament> = when (this) {
    Holiday.NewYear -> newYearProps(dark)
    Holiday.SpringFestival -> seollalProps(dark)
    Holiday.LanternFestival -> daeboreumProps(dark)
    Holiday.Valentine -> valentineProps(dark)
    Holiday.IndependenceMovement -> samiljeolProps(dark)
    Holiday.ArborDay -> arborProps(dark)
    Holiday.LaborDay -> laborProps(dark)
    Holiday.ChildrensDay -> childrenProps(dark)
    Holiday.ParentsDay -> parentsProps(dark)
    Holiday.BuddhasBirthday -> buddhaProps(dark)
    Holiday.MemorialDay -> memorialProps(dark)
    Holiday.DragonBoat -> danoProps(dark)
    Holiday.ConstitutionDay -> constitutionProps(dark)
    Holiday.Qixi -> qixiProps(dark)
    Holiday.Liberation -> liberationProps(dark)
    Holiday.MidAutumn -> chuseokProps(dark)
    Holiday.NationalFoundation -> gaecheonProps(dark)
    Holiday.HangulDay -> hangulProps(dark)
    Holiday.Halloween -> halloweenProps(dark)
    Holiday.WinterSolstice -> solsticeProps(dark)
    Holiday.Christmas -> christmasProps(dark)
    Holiday.ChineseNewYear -> springFestivalProps(dark)
    Holiday.ChineseLantern -> lanternProps(dark)
    Holiday.ChineseArborDay -> arborProps(dark)
    Holiday.ChineseChildrensDay -> childrenProps(dark)
    Holiday.ChineseDragonBoat -> dragonBoatProps(dark)
    Holiday.ChineseMidAutumn -> midAutumnProps(dark)
    Holiday.DoubleNinth -> ninthProps(dark)
}

/**
 * X coordinates describe a 240 × 20 reference strip. Only the whitespace stretches on a
 * card swap. If the entire strip has to shrink, its lower edge stays fixed to the card.
 */
private class TrimRow(private val props: List<Ornament>) {
    private class Item(val left: Int, val side: Int, val rise: Int, val art: Ornament)
    private val items = mutableListOf<Item>()
    private var next = 0

    fun prop(left: Int, side: Int) {
        items += Item(left, side, 0, props[next++])
    }

    fun accent(left: Int, side: Int, rise: Int, art: Ornament) {
        items += Item(left, side, rise, art)
    }

    /** The shared arrangement: five props in uneven groups with two small accents between them. */
    fun evenly(first: Ornament, second: Ornament) {
        prop(1, 19)
        prop(22, 14)
        accent(60, 10, 7, first)
        prop(93, 18)
        prop(140, 16)
        accent(178, 10, 5, second)
        prop(208, 18)
    }

    fun drawing(): Ornament {
        check(next == props.size)
        val occupied = items.sumOf { it.side }
        val gaps = 240f - occupied
        return {
            if (size.minDimension > 0f) {
                val unit = minOf(size.height / 20f, size.width / (occupied + 32f))
                val gapUnit = (size.width - occupied * unit) / gaps
                var used = 0
                for (i in items.indices) {
                    val item = items[i]
                    val x = used * unit + (item.left - used) * gapUnit
                    val bottom = size.height - item.rise * unit
                    translate(x, bottom - item.side * unit) {
                        scale(item.side * unit / 24f, pivot = Offset.Zero) { item.art(this) }
                    }
                    used += item.side
                }
            }
        }
    }
}

internal fun Holiday.trimArt(dark: Boolean): Ornament {
    val holiday = this
    val gold = if (dark) 0xFFFFD96A else 0xFFE89314
    val sky = if (dark) 0xFFABE2FF else 0xFF4999CF
    val rose = if (dark) 0xFFFF99AD else 0xFFF15777
    return TrimRow(cardProps(dark)).apply {
        when (holiday) {
            Holiday.NewYear -> {
                prop(1, 17)
                accent(32, 14, 4, mini {
                    line("M12 2 V6 M12 18 V22 M2 12 H6 M18 12 H22", gold, 3)
                    line("M4 4 L7 7 M17 7 L20 4 M4 20 L7 17 M17 17 L20 20", rose, 2.6)
                    oval(10, 10, 4, 4, sky)
                })
                prop(71, 14)
                prop(87, 20)
                accent(139, 11, 2, confetti(gold, sky, rose))
                prop(158, 15)
                prop(214, 17)
            }
            Holiday.SpringFestival, Holiday.ChineseNewYear -> {
                prop(3, 16)
                prop(21, 13)
                accent(61, 11, 7, mini {
                    oval(1, 14, 5, 5, gold)
                    shape("M9 11 Q7 3 11 2 L13 5 L15 2 Q22 5 12 13 Z M16 14 Q22 9 23 14 Q23 20 16 17 Z", rose)
                })
                prop(98, 20)
                accent(141, 15, 3, cloud(gold))
                prop(172, 14)
                prop(208, 17)
            }
            Holiday.LanternFestival, Holiday.ChineseLantern -> {
                prop(0, 19)
                accent(40, 9, 8, mini {
                    box(1, 8, 9, 14, 3, 0xFFFFAF42, 0xFFFF5652)
                    box(15, 1, 8, 10, 2, 0xFFFFDA6C, 0xFFFF8154)
                })
                prop(72, 16)
                prop(117, 18)
                prop(139, 15)
                accent(183, 11, 4, glimmer(gold))
                prop(214, 17)
            }
            Holiday.Valentine -> {
                prop(4, 18)
                prop(47, 13)
                accent(87, 9, 9, heart(rose))
                accent(97, 5, 5, heart(gold))
                prop(117, 20)
                prop(138, 15)
                prop(193, 17)
                accent(220, 8, 7, glimmer(rose))
            }
            Holiday.ArborDay, Holiday.ChineseArborDay -> {
                prop(0, 19)
                prop(22, 13)
                accent(61, 13, 6, mini {
                    shape("M11 14 C-4 14 0 0 5 3 Q11 5 11 14 M13 14 Q16 2 22 5 Q26 13 13 14", gold)
                    shape("M11 13 Q0 11 4 19 Q9 23 11 13 M13 13 Q23 11 20 18 Q15 23 13 13", 0xFFFF8640)
                    line("M12 10 V18", if (dark) 0xFFF7DDBA else 0xFF9F673E, 2.4)
                })
                prop(96, 20)
                prop(153, 15)
                accent(176, 9, 4, leaves())
                prop(209, 16)
            }
            Holiday.ChildrensDay, Holiday.ChineseChildrensDay -> {
                prop(2, 17)
                accent(44, 18, 2, mini {
                    shape("M1 12 L23 3 L16 21 L10 15 Z", sky)
                    shape("M10 15 L23 3 L8 14 V20 L12 16 Z", 0xFF4783E4)
                })
                prop(81, 13)
                prop(95, 20)
                accent(132, 10, 7, confetti(rose, gold, sky))
                prop(174, 16)
                prop(201, 15)
            }
            Holiday.DragonBoat -> {
                prop(1, 20)
                accent(26, 11, 5, leaves())
                prop(68, 14)
                prop(119, 16)
                prop(138, 15)
                accent(183, 11, 6, leaves())
                prop(217, 17)
            }
            Holiday.Qixi -> {
                prop(3, 17)
                prop(54, 14)
                accent(84, 10, 8, glimmer(gold))
                prop(112, 20)
                accent(137, 8, 9, heart(rose))
                prop(182, 16)
                prop(200, 15)
                accent(225, 7, 5, glimmer(sky))
            }
            Holiday.MidAutumn, Holiday.ChineseMidAutumn -> {
                prop(2, 16)
                prop(19, 18)
                accent(64, 14, 4, cloud(gold))
                prop(87, 14)
                prop(148, 15)
                accent(174, 10, 9, glimmer(gold))
                prop(210, 20)
            }
            Holiday.ChineseDragonBoat -> {
                prop(1, 20)
                accent(24, 18, 1, mini {
                    val blue = if (dark) 0xFF76D3DF else 0xFF2D9DAE
                    line("M2 14 Q7 10 12 14 T22 14 M6 20 H16", blue, 2.4)
                })
                prop(68, 14)
                prop(119, 16)
                prop(138, 15)
                accent(183, 11, 6, leaves())
                prop(217, 17)
            }
            Holiday.DoubleNinth -> {
                prop(0, 18)
                accent(25, 16, 4, mini {
                    val wing = if (dark) 0xFFBDDDF5 else 0xFF5F89A6
                    line("M2 7 Q6 6 9 11 Q12 6 16 6 M13 16 Q16 15 18 18 Q20 15 23 15", wing, 2.1)
                })
                prop(68, 15)
                prop(107, 20)
                accent(153, 10, 8, leaves(0xFFF59D39, 0xFFF47141))
                prop(189, 14)
                prop(206, 17)
            }
            Holiday.IndependenceMovement -> evenly(petal(rose), glimmer(sky))
            Holiday.LaborDay -> evenly(confetti(gold, sky, rose), glimmer(gold))
            Holiday.ParentsDay -> evenly(heart(rose), petal(rose))
            Holiday.BuddhasBirthday -> evenly(petal(rose), cloud(gold))
            Holiday.MemorialDay -> evenly(petal(if (dark) 0xFFDCE4F2 else 0xFF9DABC4), leaves())
            Holiday.ConstitutionDay -> evenly(glimmer(gold), petal(rose))
            Holiday.Liberation -> evenly(petal(rose), confetti(rose, sky, gold))
            Holiday.NationalFoundation -> evenly(cloud(sky), glimmer(gold))
            Holiday.HangulDay -> evenly(petal(sky), leaves(0xFFF59D39, 0xFFF47141))
            Holiday.Halloween -> {
                prop(4, 18)
                prop(24, 14)
                accent(63, 15, 5, mini {
                    shape("M0 7 Q6 5 9 10 V6 L12 9 L15 6 V10 Q18 5 24 7 Q20 10 23 15 Q17 13 17 19 " +
                        "Q14 17 12 21 Q10 17 7 19 Q7 13 1 15 Q4 10 0 7 Z", if (dark) 0xFFC99FFF else 0xFF61327E)
                    oval(10, 11, 4, 2, gold)
                })
                prop(86, 19)
                prop(144, 15)
                accent(182, 10, 7, mini {
                    shape("M17 2 C7 8 12 19 23 15 A11 11 0 1 1 17 2 Z", gold)
                })
                prop(206, 18)
            }
            Holiday.WinterSolstice -> {
                prop(1, 17)
                accent(46, 9, 8, crystal(sky))
                prop(81, 13)
                prop(95, 20)
                prop(151, 15)
                accent(176, 11, 5, mini {
                    oval(2, 14, 5, 5, sky)
                    oval(16, 3, 7, 7, sky)
                })
                prop(210, 18)
            }
            Holiday.Christmas -> {
                prop(1, 20)
                prop(21, 15)
                accent(55, 9, 6, crystal(sky))
                prop(93, 17)
                prop(134, 19)
                accent(161, 14, 2, mini {
                    oval(2, 2, 5, 5, sky)
                    oval(9, 15, 4, 4, sky)
                    oval(18, 8, 6, 6, if (dark) 0xFFE1EDFF else 0xFF96BDEA)
                })
                prop(193, 16)
                accent(222, 7, 8, glimmer(gold))
            }
        }
    }.drawing()
}

private fun leaves(a: Long = 0xFF8ACA50, b: Long = 0xFF36AF88) = mini {
    shape("M1 13 Q11 11 12 22 Q2 23 1 13 Z", a)
    shape("M11 10 Q12 1 23 2 Q21 12 11 10 Z", b)
}

private fun petal(color: Long) = mini {
    shape("M3 21 Q0 8 13 3 Q17 15 3 21 Z M14 22 Q13 14 22 12 Q24 20 14 22 Z", color)
}

private fun confetti(a: Long, b: Long, c: Long) = mini {
    line("M3 12 L6 8", a, 4)
    line("M16 4 L21 7", b, 4)
    line("M13 17 L15 22", c, 4)
}

private fun glimmer(color: Long) = mini {
    shape("M10 2 Q11 12 19 13 Q11 14 10 24 Q9 14 1 13 Q9 12 10 2 Z", color)
    oval(17, 1, 6, 6, color)
}

private fun heart(color: Long) = mini {
    shape("M12 22 C-8 9 3 -1 12 6 C21 -1 32 9 12 22 Z", color)
}

private fun crystal(color: Long) = mini {
    line("M12 2 V22 M3 7 L21 17 M3 17 L21 7", color, 2.8)
}

private fun cloud(color: Long) = mini {
    shape("M5 17 C0 17 0 10 6 10 C7 3 17 3 17 10 C24 8 26 17 19 17 Z", color)
}
