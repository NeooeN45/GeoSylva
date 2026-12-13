package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.CubageMeasure.*
import com.forestry.counter.domain.calculation.reception.BarkConvention
import com.forestry.counter.domain.calculation.reception.HarvestedWoodCalculator
import com.forestry.counter.domain.calculation.reception.LogMeasurement
import com.forestry.counter.domain.calculation.reception.RectangularStackMeasurement
import com.forestry.counter.domain.calculation.reception.RoundwoodVolumeMethod
import kotlin.math.PI
import com.forestry.counter.domain.calculation.ExtraMethod.*

internal sealed interface CubageCheckResult {
    data class Refusal(val reason: String) : CubageCheckResult
    data class Total(
        val method: ExtraMethod,
        val volume: Double,
        val details: List<String> = emptyList(),
        val breakdown: List<CubageSubtotal> = emptyList(),
    ) : CubageCheckResult
}

internal data class CubageSubtotal(
    val family: CubageFamily, val species: String, val count: Int, val volume: Double, val speciesCode: String,
)

/** Paramètres saisis en français. Aucune conversion d’une classe absente ou d’une hauteur inconnue. */
internal object AdditionalCubage {
    private val decimal = Regex("""[0-9]{1,12}([,.][0-9]{1,12})?""")
    internal fun parseNumber(input: String): Double? = input.trim().takeIf { decimal.matches(it) }
        ?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun refused(reason: String) = CubageCheckResult.Refusal(reason)

    fun calculate(method: ExtraMethod, values: Map<CubageMeasure, String>): CubageCheckResult {
        val fields = method.fields.toList()
        if (values.keys.any { it !in fields }) return refused("Paramètre étranger à la méthode.")
        val numbers = mutableMapOf<CubageMeasure, Double>()
        for (field in fields) {
            val raw = values[field]?.trim().orEmpty()
            if (raw.isEmpty()) return refused("À renseigner · ${field.label}")
            val options = method.options(field)
            when {
                options.isNotEmpty() -> if (values[field] !in options.keys) return refused("Choix invalide · ${field.label}")
                field.text -> if (raw.length > 150 || raw.any(Char::isISOControl)) return refused("Référence invalide · ${field.label}")
                else -> {
                    val value = parseNumber(raw)
                        ?: return refused("Nombre attendu · ${field.label}")
                    numbers[field] = value
                }
            }
        }
        fun x(field: CubageMeasure) = numbers.getValue(field)
        fun option(field: CubageMeasure) = values.getValue(field)
        fun number() = option(N).toInt()
        val details = mutableListOf<String>()
        // Ces limites opérationnelles restent distinctes des bornes d'un ajustement local documenté.
        val height = when (method) {
            DOUGLAS_HO -> x(HO)
            DOUGLAS_HT, EMERGE, EMERGE_ONF, EMERGE_31 -> x(H)
            FORM -> x(CUT)
            TAPER, CALIBRATION -> x(LENGTH)
            else -> null
        }
        val diameter = when (method) {
            DOUGLAS_HO, DOUGLAS_HT, FORM -> x(D)
            EMERGE, EMERGE_ONF, EMERGE_31, TAPER, CALIBRATION -> x(C) / PI
            else -> null
        }
        if (height != null && (height <= 1.3 || !SanityChecker.plausibleTreeHeight(height))) {
            return refused("Vérifiez la hauteur ou la longueur en mètres. GeoSylva attend plus de 1,30 m et au plus 65 m.")
        }
        if (diameter != null && !SanityChecker.plausibleTreeDiameter(diameter)) {
            return refused("Vérifiez la section en centimètres. GeoSylva attend un diamètre de 0,5 à 300 cm.")
        }
        val volume = when (method) {
            ALGAN -> AlganTable.COMMON.volumeM3(number(), x(D))
                ?: return refused("Classe absente ou contradictoire pour ce numéro. Vérifiez le diamètre et la table.")
            LOBSANN -> AlganTable.LOBSANN.volumeM3(12, x(D))
            REICHSHOFFEN -> AlganTable.REICHSHOFFEN.volumeM3(if (option(FAMILY) == "FEUILLUS") 13 else 11, x(D))
            C_RAPID -> SchaefferSeries.RAPID.volumeFromClassCircumferenceM3(number(), x(C))
            C_SLOW -> SchaefferSeries.SLOW.volumeFromClassCircumferenceM3(number(), x(C))
            DOUGLAS_HO -> DouglasTariff.REGULAR_STAND.volume7M3("DOUGLAS_VERT", x(D), x(HO), null)
            DOUGLAS_HT -> DouglasTariff.INDIVIDUAL.volume7M3("DOUGLAS_VERT", x(D), null, x(H))
            FORM -> HeightVolumeEvidence.merchantableM3(x(D), x(CUT), x(F))
            CALIBRATION -> CircumferenceTaper.calibrateCmPerM(x(C), x(C_MID), x(LENGTH))
            TAPER -> CircumferenceTaper.estimate(x(C), x(LENGTH), x(LOSS))?.let {
                details += "Tour à mi-longueur · " + String.format(java.util.Locale.FRANCE, "%.2f cm", it.midpointCm)
                it.volumeM3
            }
            EMERGE, EMERGE_ONF -> {
                val row = HeightVolumeEvidence.EmergeRow.valueOf(option(ROW))
                details += "Échantillon publié · ${row.sampleSize} arbres"
                if (method == EMERGE) HeightVolumeEvidence.emergeTotalM3(x(C), x(H), row)
                else HeightVolumeEvidence.emergeOnfSimpleTotalM3(x(C), x(H), row)
            }
            EMERGE_31 -> HeightVolumeEvidence.emergeLbcSimpleTotalM3(x(C), x(H))
            SCHUMACHER -> {
                val fit = HeightVolumeEvidence.SchumacherHallFit(
                    option(REF).trim(), option(SPECIES).trim(), option(REGION).trim(),
                    x(D_MIN)..x(D_MAX), x(H_MIN)..x(H_MAX), x(A), x(B), x(E)
                )
                fit.stemM3(option(TREE_SPECIES).trim(), option(AREA).trim(), x(D), x(H))
                    ?: return refused("Essence, territoire, paramètres ou bornes incompatibles avec cet ajustement.")
            }
            ALSACE_HEIGHT -> AlsaceStand.Species.valueOf(option(ROW)).volumePerHa(x(G), x(HM))
            ALSACE_GROUP -> AlsaceStand.BasalAreas(x(PB), x(BM), x(GB), x(TGB))
                .volumePerHa(AlsaceStand.Series.valueOf(option(SERIES)), number())
            HUBER, SMALIAN, NEWTON, STACK -> try {
                val input = if (method == STACK) {
                    RectangularStackMeasurement(x(LENGTH), x(WIDTH), x(MEAN), option(PROTOCOL))
                } else {
                    val divisor = if (option(SECTION) == "TOUR") PI else 1.0
                    fun diameter(field: CubageMeasure) = numbers[field]?.div(divisor)
                    LogMeasurement(RoundwoodVolumeMethod.valueOf(method.name), x(LENGTH),
                        BarkConvention.valueOf(option(BARK)), diameter(START), diameter(MID), diameter(END))
                }
                HarvestedWoodCalculator.calculate(input).volumeM3
            } catch (_: IllegalArgumentException) {
                return refused("Contrôlez les dimensions et les sections mesurées.")
            }
            CHAUDE_16 -> Chaude16Example.douglas18M3(x(D), x(CUT))
        }
        if (volume == null || !volume.isFinite() || volume < 0 || (volume == 0.0 && method != CALIBRATION)) {
            return refused("Mesures hors domaine. ${method.guide}")
        }
        // La correction EMERGE diverge au voisinage de 1,30 m. Appliquer le contrôle de
        // cohérence de GeoSylva, sans le faire passer pour le domaine de calibration publié.
        if (diameter != null && method != CALIBRATION) {
            val alerts = SanityChecker.checkTreeVolume("controle", diameter, volume)
            if (alerts.any { it.severity == SanitySeverity.ERROR }) {
                return refused("Volume incohérent pour cet arbre. Vérifiez la section en cm et la hauteur en m.")
            }
        }
        if (method.quantity == CubageQuantity.STAND) {
            val basalArea = if (method == ALSACE_HEIGHT) x(G) else x(PB) + x(BM) + x(GB) + x(TGB)
            if (!SanityChecker.plausibleStand(basalArea, volume)) {
                return refused("Vérifiez les surfaces terrières en m² par hectare. Valeurs hors des limites de GeoSylva.")
            }
        }
        if (method.quantity == CubageQuantity.AERIAL) {
            details += "Bornes individuelles d’étalonnage non vérifiées."
        }
        return CubageCheckResult.Total(method, volume, details)
    }
}
