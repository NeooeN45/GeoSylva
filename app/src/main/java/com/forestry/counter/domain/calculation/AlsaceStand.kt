package com.forestry.counter.domain.calculation

/**
 * CNPF Grand Est, Typologie des peuplements forestiers feuillus des collines alsaciennes, p. 47.
 * Deux estimateurs alternatifs de peuplement. Les entrées G sont en m²/ha, les résultats en m³/ha.
 * Usage limité au contexte de ce guide. Aucune conversion depuis un nombre de tiges ou un département.
 */
internal object AlsaceStand {
    // Multiplicateurs V/G en centièmes, par hauteur totale moyenne de 10 à 40 m.
    // Les cases extrapolées en italique sont neutralisées par 0. Les colonnes finales vides sont omises.
    enum class Species(private vararg val coefficients: Int) {
        AULNE(0, 723, 876, 0),
        BOULEAU(398, 601, 792, 910, 1249),
        CHARME(412, 553, 748, 899),
        CHATAIGNIER(396, 616, 903, 1104),
        CHENE_PEDONCULE(437, 764, 957, 1036, 1320),
        CHENE_SESSILE(421, 659, 956, 1135, 1301, 1236),
        ERABLE_CHAMPETRE(371, 637, 752, 0, 0),
        ERABLE_SYCOMORE_OU_PLANE(418, 614, 858, 973, 1165),
        FRENE(433, 546, 815, 918, 1161, 1432),
        HETRE(388, 643, 823, 1081, 1252, 1462, 1374),
        MERISIER(415, 681, 1064, 1071, 1402, 0),
        ROBINIER(486, 638, 876, 1097, 1220),
        TILLEUL(319, 447, 830, 0, 0, 0),
        TREMBLE(346, 656, 769, 951, 0, 0),
        DOUGLAS(568, 699, 929, 1199, 1315, 0, 1974),
        EPICEA(415, 804, 975, 1189, 1261, 0, 0),
        MELEZE(0, 734, 848, 1155, 0, 1435),
        PIN_SYLVESTRE(447, 701, 1001, 1171, 1252, 1323, 0),
        SAPIN(469, 744, 996, 1210, 1393, 0);

        fun volumePerHa(basalAreaM2Ha: Double, meanHeightM: Double): Double? {
            if (!basalAreaM2Ha.isFinite() || basalAreaM2Ha <= 0 ||
                meanHeightM !in 10.0..40.0 || meanHeightM % 5.0 != 0.0) return null
            val factor = coefficients.getOrNull((meanHeightM.toInt() - 10) / 5)?.takeIf { it > 0 } ?: return null
            return (basalAreaM2Ha * (factor / 100.0)).takeIf { it.isFinite() && it > 0 }
        }
    }

    enum class Series(val offset: Int) { RAPID(0), SLOW(4), ALGAN(8) }

    /** Classes compensées PB 20–25, BM 30–45, GB 50–65 et TGB ≥ 70 cm. Perches exclues. */
    data class BasalAreas(val small: Double, val medium: Double, val large: Double, val veryLarge: Double) {
        fun volumePerHa(series: Series, number: Int): Double? {
            if (number !in 1..20) return null
            val g = listOf(small, medium, large, veryLarge)
            if (g.any { !it.isFinite() || it < 0 }) return null
            val row = factors[number - 1]
            return g.indices.sumOf { g[it] * (row[series.offset + it] / 100.0) }
                .takeIf { it.isFinite() && it > 0 }
        }
    }

    // Numéros 1 à 20, quatre coefficients en centièmes par série.
    private val factors = arrayOf(
        intArrayOf(363, 538, 631, 656, 442, 538, 589, 589, 363, 538, 631, 656), // 1
        intArrayOf(363, 630, 758, 815, 624, 630, 631, 656, 363, 630, 673, 724), // 2
        intArrayOf(363, 630, 758, 815, 624, 670, 716, 724, 363, 630, 758, 815), // 3
        intArrayOf(465, 670, 800, 883, 624, 722, 758, 792, 544, 722, 842, 883), // 4
        intArrayOf(465, 762, 884, 951, 726, 814, 842, 860, 544, 762, 884, 973), // 5
        intArrayOf(544, 853, 968, 1041, 726, 853, 884, 928, 544, 853, 968, 1041), // 6
        intArrayOf(624, 853, 1010, 1109, 726, 945, 968, 996, 726, 945, 1010, 1109), // 7
        intArrayOf(624, 945, 1094, 1177, 885, 945, 1010, 1064, 726, 945, 1094, 1177), // 8
        intArrayOf(726, 985, 1136, 1245, 987, 1037, 1094, 1132, 726, 985, 1179, 1268), // 9
        intArrayOf(726, 1077, 1221, 1335, 987, 1077, 1136, 1177, 726, 1077, 1221, 1335), // 10
        intArrayOf(726, 1077, 1305, 1403, 987, 1168, 1221, 1245, 726, 1077, 1305, 1403), // 11
        intArrayOf(726, 1168, 1347, 1471, 1089, 1260, 1305, 1313, 907, 1168, 1389, 1471), // 12
        intArrayOf(828, 1208, 1431, 1539, 1089, 1260, 1347, 1381, 907, 1260, 1431, 1562), // 13
        intArrayOf(828, 1300, 1473, 1630, 1248, 1352, 1431, 1449, 907, 1300, 1515, 1630), // 14
        intArrayOf(907, 1300, 1557, 1698, 1248, 1392, 1473, 1517, 1089, 1392, 1589, 1720), // 15
        intArrayOf(987, 1392, 1642, 1766, 1350, 1484, 1557, 1584, 1089, 1392, 1642, 1788), // 16
        intArrayOf(987, 1432, 1684, 1833, 1350, 1536, 1599, 1652, 1089, 1484, 1684, 1856), // 17
        intArrayOf(1089, 1523, 1768, 1924, 1350, 1575, 1684, 1720, 1089, 1575, 1768, 1924), // 18
        intArrayOf(1089, 1575, 1810, 1992, 1350, 1667, 1726, 1788, 1089, 1615, 1852, 1992), // 19
        intArrayOf(1089, 1615, 1894, 2060, 1611, 1667, 1810, 1856, 1350, 1707, 1894, 2082), // 20
    )
}

/**
 * Seuls les douze couples imprimés dans Forêts privées de Bourgogne-Franche-Comté,
 * n° 10, février 2021 p. 6. Douglas sur écorce, diamètre fin bout 18 cm.
 * Ces témoins ne constituent pas le barème Chaudé complet.
 */
internal object Chaude16Example {
    private val heights = intArrayOf(13, 18, 20, 22, 24, 24, 26, 26, 28, 28, 30, 32)
    private val litres = intArrayOf(406, 702, 1096, 1418, 1760, 2353, 3080, 3551, 4061, 5353, 6227, 7144)

    fun douglas18M3(diameterCm: Double, cutHeightM: Double): Double? {
        if (diameterCm !in 25.0..80.0 || diameterCm % 5.0 != 0.0) return null
        val i = (diameterCm.toInt() - 25) / 5
        return if (cutHeightM == heights[i].toDouble()) litres[i] / 1000.0 else null
    }
}
