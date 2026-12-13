package com.forestry.counter.domain.calculation

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Équations de contrôle par arbre sur pied. Aucun rattachement aux anciens identifiants de tarifs.
 * Les fonctions distinguent les compartiments et renvoient null en cas de donnée irrecevable.
 * Elles ne valident ni la représentativité stationnelle ni la qualité du relevé de terrain.
 */
internal object HeightVolumeEvidence {
    /**
     * Annexe 13 du 14 février 2025, tableau 27, p. 110-111 (EMERGE repris pour le Label bas-carbone).
     * Les deux familles et les lignes de genre sont des choix explicites, jamais des valeurs de repli.
     * L'effectif est celui de la publication, parfois un seul arbre. Ne pas additionner une famille
     * aux lignes de ses essences. Les bornes d'étalonnage individuelles ne figurent pas dans la table.
     */
    enum class EmergeRow(
        val sampleSize: Int,
        val a: Double,
        val b: Double,
        val c: Double,
        val constant: Double,
        // Lignes en italique du tableau 1 ONF, p. 28. Aucune substitution vers une famille.
        val insufficient: Boolean = false,
    ) {
        FEUILLUS(4783, 0.522, 0.661, -0.002, 0.496),
        ACER_CAMPESTRE(2, 0.534, 0.661, -0.002, 0.509, insufficient = true),
        ACER_PSEUDOPLATANUS(5, 0.502, 0.661, -0.002, 0.486, insufficient = true),
        BETULA_PENDULA(16, 0.493, 0.661, -0.002, 0.472),
        CARPINUS_BETULUS(79, 0.533, 0.661, -0.001, 0.503),
        FAGUS_SYLVATICA(2302, 0.542, 0.661, -0.002, 0.515),
        FRAXINUS_EXCELSIOR(161, 0.509, 0.661, -0.001, 0.497),
        PRUNUS_AVIUM(1, 0.521, 0.661, -0.002, 0.497, insufficient = true),
        QUERCUS_PALUSTRIS(27, 0.513, 0.661, -0.002, 0.479),
        QUERCUS_ROBUR_PETRAEA(2079, 0.561, 0.661, -0.002, 0.512),
        QUERCUS_RUBRA(111, 0.511, 0.661, -0.002, 0.477),
        RESINEUX(7433, 0.356, 1.756, 0.002, 0.496),
        ABIES_ALBA(1688, 0.398, 1.756, 0.002, 0.520),
        ABIES_NORDMANNIANA(47, 0.375, 1.756, 0.002, 0.533),
        ABIES_SP(35, 0.360, 1.756, 0.003, 0.529),
        CEDRUS_ATLANTICA_LIBANI(142, 0.340, 1.756, 0.002, 0.483),
        LARIX_DECIDUA(163, 0.377, 1.756, 0.001, 0.488),
        PICEA_ABIES(404, 0.303, 1.756, 0.004, 0.486),
        PICEA_SITCHENSIS(12, 0.351, 1.756, 0.002, 0.494, insufficient = true),
        PINUS_HALEPENSIS(134, 0.403, 1.756, 0.001, 0.522),
        PINUS_LARICIO(338, 0.306, 1.756, 0.003, 0.455),
        PINUS_MUGO(3, 0.432, 1.756, 0.001, 0.550, insufficient = true),
        PINUS_NIGRA(240, 0.305, 1.756, 0.003, 0.498),
        PINUS_NIGRA_SSP_PALLASIANA(7, 0.332, 1.756, 0.002, 0.468, insufficient = true),
        PINUS_PINASTER(1533, 0.396, 1.756, -0.002, 0.489),
        PINUS_SP(2, 0.332, 1.756, 0.002, 0.484, insufficient = true),
        PINUS_STROBUS(42, 0.356, 1.756, 0.001, 0.485),
        PINUS_SYLVESTRIS(1958, 0.372, 1.756, 0.001, 0.473),
        PINUS_UNCINATA(257, 0.443, 1.756, -0.001, 0.541),
        PSEUDOTSUGA_MENZIESII(428, 0.235, 1.756, 0.004, 0.447),
    }

    /**
     * Volume aérien total (m³), branches comprises. Équation 30, circonférence à 1,30 m sur
     * écorce saisie en cm, hauteur totale en m. Ne pas utiliser pour la découpe marchande ou IGN.
     * La robustesse est √C / H et non √(C / H). C est convertie en mètres avant le calcul.
     */
    fun emergeTotalM3(c130Cm: Double, totalHeightM: Double, row: EmergeRow?): Double? {
        if (row == null || row.insufficient) return null
        val cylinder = cylinderM3(c130Cm, totalHeightM) ?: return null
        val c = c130Cm / 100.0
        val form = row.a + row.b * sqrt(c) / totalHeightM + row.c * totalHeightM / c
        return correctedTotalM3(cylinder, form, totalHeightM)
    }

    /**
     * ONF, Rendez-vous techniques n°44 (2014), p. 28. Coefficient constant par ligne,
     * avec correction de hauteur. Les deux lignes de famille donnent la constante générale 0,496.
     */
    fun emergeOnfSimpleTotalM3(c130Cm: Double, totalHeightM: Double, row: EmergeRow?): Double? {
        if (row == null || row.insufficient) return null
        val cylinder = cylinderM3(c130Cm, totalHeightM) ?: return null
        return correctedTotalM3(cylinder, row.constant, totalHeightM)
    }

    private fun correctedTotalM3(cylinder: Double, form: Double, totalHeightM: Double): Double? {
        val correction = 1.0 - 1.3 / totalHeightM
        return (cylinder * form / (correction * correction)).takeIf { it.isPositiveFinite() }
    }

    /** Label bas-carbone 2025, équation 31 imprimée, sans correction de hauteur. */
    fun emergeLbcSimpleTotalM3(c130Cm: Double, totalHeightM: Double): Double? {
        val cylinder = cylinderM3(c130Cm, totalHeightM) ?: return null
        return (0.496 * cylinder).takeIf { it.isPositiveFinite() }
    }

    private fun cylinderM3(c130Cm: Double, totalHeightM: Double): Double? {
        if (!c130Cm.isPositiveFinite() || !totalHeightM.isFinite() || totalHeightM <= 1.3) return null
        val c = c130Cm / 100.0
        return (c * c * totalHeightM / (4.0 * PI)).takeIf { it.isPositiveFinite() }
    }

    /**
     * Bois d'œuvre sur pied (m³), f × g × H. Diamètre à 1,30 m (cm), hauteur de découpe (m).
     * Le facteur, fourni pour cette découpe et la même convention d'écorce, est ici réducteur
     * ou cylindrique. Aucun facteur n'est déduit de l'essence ou de la hauteur.
     */
    fun merchantableM3(dbhCm: Double, cutHeightM: Double, formFactor: Double?): Double? {
        if (formFactor == null || !formFactor.isPositiveFinite() || formFactor > 1.0) return null
        if (!dbhCm.isPositiveFinite() || !cutHeightM.isFinite() || cutHeightM <= 1.3) return null
        val radiusM = dbhCm / 200.0
        return (PI * radiusM * radiusM * cutHeightM * formFactor).takeIf { it.isPositiveFinite() }
    }

    /**
     * Schumacher-Hall en puissance directe, pour la tige entière sur écorce (souche à pointe).
     * Seuls les ajustements V en m³, D sur écorce en cm à 1,30 m, H totale en m et exposants
     * positifs conviennent. [scale] est multiplicatif, jamais l'ordonnée à l'origine logarithmique.
     * Les intervalles marginaux ne prouvent pas que chaque couple D/H a été observé.
     */
    data class SchumacherHallFit(
        val reference: String,
        val species: String,
        val territory: String,
        val dbhCm: ClosedFloatingPointRange<Double>,
        val totalHeightM: ClosedFloatingPointRange<Double>,
        val scale: Double,
        val diameterPower: Double,
        val heightPower: Double,
    ) {
        fun stemM3(species: String, territory: String, dbhCm: Double, totalHeightM: Double): Double? {
            if (reference.isBlank() || species.isBlank() || territory.isBlank()) return null
            if (species != this.species || territory != this.territory) return null
            if (!this.dbhCm.start.isPositiveFinite() || !this.dbhCm.endInclusive.isFinite()) return null
            if (this.totalHeightM.start <= 1.3 || !this.totalHeightM.endInclusive.isFinite()) return null
            if (dbhCm !in this.dbhCm || totalHeightM !in this.totalHeightM) return null
            if (!scale.isPositiveFinite() || !diameterPower.isPositiveFinite() || !heightPower.isPositiveFinite()) {
                return null
            }
            return (scale * dbhCm.pow(diameterPower) * totalHeightM.pow(heightPower))
                .takeIf { it.isPositiveFinite() }
        }
    }

    private fun Double.isPositiveFinite() = isFinite() && this > 0.0
}
