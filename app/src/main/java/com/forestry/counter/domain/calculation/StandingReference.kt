package com.forestry.counter.domain.calculation

import kotlin.math.PI

/**
 * Algan par diamètre à 1,30 m. Les cases discordantes entre Massenet (tableau 2)
 * et Gaudin (Dendrométrie des peuplements, p. 14) sont indisponibles dans COMMON.
 * Les tables d'aménagement ONF exigent un choix explicite et conservent leurs propres bornes.
 */
internal enum class AlganTable(val reference: String) {
    COMMON("Algan · Massenet 2010 et Gaudin 1996 · valeurs concordantes"),
    LOBSANN("ONF · Lobsann · 2009–2028 · n° 12"),
    REICHSHOFFEN("ONF · Reichshoffen · 2006–2025 · n° 11 ou 13");

    fun volumeM3(number: Int, diameterCm: Double): Double? {
        if (number !in 1..20 || diameterCm !in 15.0..130.0 || diameterCm % 5.0 != 0.0) return null
        val index = (diameterCm.toInt() - 15) / 5
        return when (this) {
            COMMON -> commonTenths.getOrNull(index - 1)?.get(number - 1)?.takeIf { it > 0 }?.div(10.0)
            LOBSANN -> if (number == 12) lobsann12.getOrNull(index) else null
            REICHSHOFFEN -> when (number) {
                11 -> reichshoffen11.getOrNull(index)
                13 -> reichshoffen13.getOrNull(index)
                else -> null
            }
        }
    }

    private companion object {
        // Ligne par classe D20 à D100. Le zéro interne marque une divergence entre éditions.
        val commonTenths = arrayOf(
            intArrayOf(1, 1, 1, 0, 0, 0, 2, 2, 2, 2, 2, 0, 0, 0, 3, 3, 3, 3, 3, 4), // 20
            intArrayOf(2, 2, 2, 3, 3, 3, 4, 4, 4, 4, 4, 5, 5, 5, 6, 6, 6, 6, 6, 7), // 25
            intArrayOf(3, 4, 4, 5, 5, 5, 6, 6, 6, 7, 7, 8, 8, 8, 9, 9, 10, 10, 10, 11), // 30
            intArrayOf(5, 6, 6, 7, 7, 8, 0, 0, 9, 10, 10, 11, 12, 12, 13, 13, 14, 15, 15, 16), // 35
            intArrayOf(7, 8, 8, 9, 10, 11, 12, 12, 13, 14, 14, 15, 16, 17, 18, 18, 19, 20, 21, 22), // 40
            intArrayOf(9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28), // 45
            intArrayOf(12, 13, 14, 16, 17, 18, 19, 21, 22, 23, 25, 26, 27, 28, 30, 31, 32, 33, 35, 36), // 50
            intArrayOf(15, 16, 18, 20, 21, 23, 24, 26, 28, 29, 31, 33, 34, 36, 38, 39, 40, 42, 44, 45), // 55
            intArrayOf(18, 20, 22, 24, 26, 28, 30, 32, 34, 36, 38, 40, 42, 44, 46, 48, 50, 52, 54, 56), // 60
            intArrayOf(21, 24, 26, 29, 31, 34, 36, 38, 41, 43, 45, 48, 50, 53, 55, 58, 60, 62, 65, 67), // 65
            intArrayOf(25, 28, 31, 34, 37, 40, 42, 45, 48, 51, 53, 56, 59, 62, 65, 68, 71, 73, 76, 79), // 70
            intArrayOf(29, 32, 36, 39, 43, 46, 49, 52, 56, 59, 62, 65, 69, 72, 76, 79, 82, 85, 88, 92), // 75
            intArrayOf(33, 37, 41, 45, 49, 53, 56, 60, 64, 67, 71, 75, 79, 83, 87, 91, 94, 98, 101, 105), // 80
            intArrayOf(38, 42, 47, 51, 56, 60, 64, 0, 72, 76, 81, 85, 90, 94, 99, 103, 107, 111, 115, 0), // 85
            intArrayOf(43, 48, 53, 58, 63, 68, 72, 77, 81, 86, 91, 96, 101, 106, 111, 116, 121, 125, 130, 135), // 90
            intArrayOf(48, 54, 59, 65, 70, 76, 81, 86, 91, 97, 102, 108, 113, 119, 124, 130, 135, 140, 146, 151), // 95
            intArrayOf(54, 60, 66, 72, 78, 84, 90, 96, 102, 108, 114, 120, 126, 132, 138, 144, 150, 156, 162, 168), // 100
        )
        // Séries locales en m³, à partir de D15. Aucun prolongement avec une autre table.
        val lobsann12 = doubleArrayOf(
            0.125, 0.25, 0.5, 0.8, 1.1, 1.5, 2.0, 2.6, 3.3, 4.0, 4.8, 5.6,
            6.5, 7.5, 8.5, 9.6, 10.8, 12.0, 13.6, 15.0, 16.5, 18.1, 19.7, 21.4,
        )
        val reichshoffen11 = doubleArrayOf(
            0.1, 0.2, 0.4, 0.7, 1.0, 1.4, 1.9, 2.5, 3.1, 3.8, 4.5, 5.3,
            6.2, 7.1, 8.1, 9.1, 10.0, 11.0, 12.9, 14.3, 15.7, 17.2,
        )
        val reichshoffen13 = doubleArrayOf(
            0.13, 0.25, 0.5, 0.8, 1.2, 1.6, 2.1, 2.7, 3.4, 4.2, 5.0, 5.9,
            6.9, 7.9, 9.0, 10.0, 11.0, 13.0, 14.3, 15.8, 17.3, 19.0,
        )
    }
}

/**
 * Schaeffer en classes de circonférence (Massenet, tableaux 4 et 6).
 * C40 correspond à D < 15 cm, zone d'emploi déconseillée. Jamais de reclassement du diamètre.
 */
internal fun SchaefferSeries.volumeFromClassCircumferenceM3(number: Int, c130Cm: Double): Double? {
    if (number !in 1..20 || c130Cm !in 50.0..300.0 || c130Cm % 10.0 != 0.0) return null
    val d = c130Cm / PI
    val pivot = (8 + number) / 10.0
    return when (this) {
        SchaefferSeries.RAPID -> pivot * (d - 5) * (d - 10) / 1400.0
        SchaefferSeries.SLOW -> pivot * (d - 5) * d / 1800.0
    }
}

/**
 * Fiche 26 du CRPF Île-de-France et Centre. La cote 1,30 m se situe à un mètre
 * au-dessus de la section d'abattage dans cette convention. La longueur part de cette section.
 */
internal object CircumferenceTaper {
    data class Estimate(val midpointCm: Double, val volumeM3: Double)

    fun calibrateCmPerM(c130Cm: Double, midpointCm: Double, lengthM: Double): Double? {
        if (!c130Cm.isFinite() || !midpointCm.isFinite() || !lengthM.isFinite() ||
            lengthM <= 2 || midpointCm <= 0 || midpointCm > c130Cm) return null
        return ((c130Cm - midpointCm) / (lengthM / 2 - 1)).takeIf { it.isFinite() }
    }

    fun estimate(c130Cm: Double, lengthM: Double, decreaseCmPerM: Double): Estimate? {
        if (!c130Cm.isFinite() || !lengthM.isFinite() || !decreaseCmPerM.isFinite() ||
            c130Cm <= 0 || lengthM < 2 || decreaseCmPerM < 0) return null
        val midpoint = c130Cm - decreaseCmPerM * (lengthM / 2 - 1)
        if (midpoint <= 0) return null
        val metres = midpoint / 100
        val volume = metres * metres * lengthM / (4 * PI)
        return if (volume.isFinite() && volume > 0) Estimate(midpoint, volume) else null
    }
}
