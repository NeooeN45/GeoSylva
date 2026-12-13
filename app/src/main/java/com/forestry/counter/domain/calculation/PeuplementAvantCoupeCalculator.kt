package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.model.Tige
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Douglas en France, guide ONF des douglasaies françaises, pp. 145–151. Volume géométrique
 * à la découpe de 7 cm. Domaine local limité à D20–75 comme le tableau avant coupe.
 */
enum class DouglasTariff {
    REGULAR_STAND, INDIVIDUAL;

    fun volume7M3(essenceCode: String, diameterCm: Double, dominantHeightM: Double?, treeHeightM: Double?): Double? {
        if (essenceCode != "DOUGLAS_VERT" || diameterCm !in 20.0..75.0) return null
        val h = (when (this) {
            REGULAR_STAND -> dominantHeightM
            INDIVIDUAL -> treeHeightM
        }) ?: return null
        if (!h.isFinite() || h <= 1.3) return null
        val d = diameterCm / 100.0
        val volume = when (this) {
            REGULAR_STAND -> 0.279347 * d * d * h + 0.995149 * d * d - 0.00684
            INDIVIDUAL -> 0.24868 * d * d * h + 0.03179 * d * h - 0.02473
        }
        return volume.takeIf { it.isFinite() && it > 0.0 }
    }
}

/**
 * Les effectifs et surfaces terrières restent disponibles pour les mélanges. Seuls les Douglas
 * avec tarif explicite peuvent être cubés. Un volume inconnu reste nul au sens Kotlin (null).
 */
class PeuplementAvantCoupeCalculator {

    data class ClassRow(
        val diamClassCm: Int,
        val nByEssence: Map<String, Int>,
        val nTotal: Int,
        val nHa: Double,
        val pctNCategory: Double?,
        val gUnit: Double,
        val gParcelle: Double,
        val gHa: Double,
        val pctGCategory: Double?,
        val dmContribution: Double, // (D_m * N_classe) terme pour la moyenne pondérée globale
        val vPerTree: Double?,
        val vTotal: Double?,
        val vTrituPerTree: Double?,
        val vTrituClass: Double?,
        val vBoisOeuvreClass: Double?,
        val pctBoisNonTritu: Double?,
        val hMoyenne: Double
    )

    data class GlobalTotals(
        val nTotal: Int,
        val nHaTotal: Double,
        val gParcelleTotal: Double,
        val gHaTotal: Double,
        val dmGlobalM: Double,
        val surfaceTerriereMoyenne: Double,
        val sPct: Double,
        val vTotal: Double?,
        val vTritu: Double?,
        val vBoisOeuvre: Double?,
        val vTotalHa: Double?,
        val vTrituHa: Double?,
        val vBoisOeuvreHa: Double?,
        val pctBoisNonTrituGlobal: Double?,
        val pctEssenceByTiges: Map<String, Double>
    )

    data class ResultatPeuplementAvantCoupe(
        val classes: List<ClassRow>,
        val totals: GlobalTotals
    )

    /**
     * Calcul principal.
     * @param tiges toutes les tiges de la placette (ou de la parcelle si pas de placette), déjà filtrées si besoin.
     * @param surfacePlacetteM2 surface en m². Si <= 0, le résultat sera tout à 0.
     * @param hoM hauteur dominante Ho (m).
     * @param hauteurMoyenneParClasse hauteurs descriptives en mètres. Jamais utilisées pour le cubage.
     * @param tariff choix explicite selon la structure et le type de hauteur disponible.
     * @param confirmedTotalHeightsM hauteurs totales individuelles confirmées, indexées par tige.
     * @param pctBoisNonTrituTable proportions en % renseignées par classe. Aucun défaut commercial.
     */
    fun compute(
        tiges: List<Tige>,
        surfacePlacetteM2: Double?,
        hoM: Double?,
        hauteurMoyenneParClasse: Map<Int, Double>,
        allowedClasses: List<Int> = listOf(20,25,30,35,40,45,50,55,60,65,70,75),
        pctBoisNonTrituTable: Map<Int, Double> = emptyMap(),
        tariff: DouglasTariff? = null,
        confirmedTotalHeightsM: Map<String, Double> = emptyMap(),
    ): ResultatPeuplementAvantCoupe {
        val surfM2 = surfacePlacetteM2 ?: 0.0
        require(allowedClasses.isNotEmpty() && allowedClasses.all { it > 0 } &&
            allowedClasses.distinct().size == allowedClasses.size) { "Classes invalides ou dupliquées." }
        if (!surfM2.isFinite() || surfM2 <= 0.0 || tiges.isEmpty()) {
            val emptyRows = allowedClasses.map { d ->
                ClassRow(
                    diamClassCm = d,
                    nByEssence = emptyMap(),
                    nTotal = 0,
                    nHa = 0.0,
                    pctNCategory = null,
                    gUnit = gUnitForD(d.toDouble()),
                    gParcelle = 0.0,
                    gHa = 0.0,
                    pctGCategory = null,
                    dmContribution = 0.0,
                    vPerTree = null,
                    vTotal = null,
                    vTrituPerTree = null,
                    vTrituClass = null,
                    vBoisOeuvreClass = null,
                    pctBoisNonTritu = null,
                    hMoyenne = hauteurMoyenneParClasse[d] ?: (hoM ?: 0.0)
                )
            }
            val totals = GlobalTotals(
                nTotal = 0,
                nHaTotal = 0.0,
                gParcelleTotal = 0.0,
                gHaTotal = 0.0,
                dmGlobalM = 0.0,
                surfaceTerriereMoyenne = 0.0,
                sPct = 0.0,
                vTotal = null,
                vTritu = null,
                vBoisOeuvre = null,
                vTotalHa = null,
                vTrituHa = null,
                vBoisOeuvreHa = null,
                pctBoisNonTrituGlobal = null,
                pctEssenceByTiges = emptyMap()
            )
            return ResultatPeuplementAvantCoupe(emptyRows, totals)
        }

        val surfaceHa = surfM2 / 10000.0
        val ho = hoM?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val volumes = tariff?.let { completeVolumes(it, tiges, hoM, surfaceHa, confirmedTotalHeightsM) }

        // Regrouper les tiges par classe de diamètre arrondie à la classe fixée.
        val byClassAndEssence: Map<Int, Map<String, List<Tige>>> = tiges.groupBy { diamToClassFixed(it.diamCm, allowedClasses) }
            .mapValues { (_, list) -> list.groupBy { it.essenceCode } }

        val nByClass: MutableMap<Int, Int> = mutableMapOf()
        val gParcelleByClass: MutableMap<Int, Double> = mutableMapOf()
        val split = volumes != null && byClassAndEssence.keys.all { d ->
            pctBoisNonTrituTable[d]?.let { it in 0.0..100.0 } == true
        }
        val classRows = mutableListOf<ClassRow>()

        // Pré-calcul pour catégories de grosseur
        fun isCat1(d: Int) = d == 20 || d == 25
        fun isCat2(d: Int) = d == 30 || d == 35 || d == 40 || d == 45
        fun isCat3(d: Int) = d == 50 || d == 55 || d == 60 || d == 65 || d == 70 || d == 75

        // Remplir les lignes par classe
        for (d in allowedClasses) {
            val essMap = byClassAndEssence[d] ?: emptyMap()
            val nByEss = essMap.mapValues { (_, list) -> list.size }
            val nTotalClass = nByEss.values.sum()
            val nHa = if (surfaceHa > 0.0) nTotalClass / surfaceHa else 0.0

            val gUnit = gUnitForD(d.toDouble())
            val gParcelle = gUnit * nTotalClass
            val gHa = if (surfaceHa > 0.0) gParcelle / surfaceHa else 0.0

            val hClasse = hauteurMoyenneParClasse[d] ?: ho

            val dM = d / 100.0
            val vTotalClasse = volumes?.let { perTree ->
                essMap.values.sumOf { group -> group.sumOf { perTree.getValue(it.id) } }
            }
            val vParTige = if (nTotalClass > 0) vTotalClasse?.div(nTotalClass) else null
            val pctNonTritu = if (split && nTotalClass > 0) pctBoisNonTrituTable[d] else null
            val vTrituClasse = if (vTotalClasse != null && pctNonTritu != null) {
                vTotalClasse * ((100.0 - pctNonTritu) / 100.0)
            } else null
            val vTrituPerTree = vTrituClasse?.div(nTotalClass)
            val vBoisOeuvreClasse = vTrituClasse?.let { requireNotNull(vTotalClasse) - it }

            nByClass[d] = nTotalClass
            gParcelleByClass[d] = gParcelle
            val dmContribution = dM * nTotalClass

            classRows += ClassRow(
                diamClassCm = d,
                nByEssence = nByEss,
                nTotal = nTotalClass,
                nHa = nHa,
                pctNCategory = null, // rempli après
                gUnit = gUnit,
                gParcelle = gParcelle,
                gHa = gHa,
                pctGCategory = null, // rempli après
                dmContribution = dmContribution,
                vPerTree = vParTige,
                vTotal = vTotalClasse,
                vTrituPerTree = vTrituPerTree,
                vTrituClass = vTrituClasse,
                vBoisOeuvreClass = vBoisOeuvreClasse,
                pctBoisNonTritu = pctNonTritu,
                hMoyenne = hClasse
            )
        }

        val nTotal = nByClass.values.sum()
        val nHaTotal = if (surfaceHa > 0.0) nTotal / surfaceHa else 0.0
        val gParcelleTotal = gParcelleByClass.values.sum()
        val gHaTotal = if (surfaceHa > 0.0) gParcelleTotal / surfaceHa else 0.0

        val sommeDxN = classRows.sumOf { it.dmContribution }
        val dmGlobalM = if (nTotal > 0) sommeDxN / nTotal else 0.0

        val surfaceTerriereMoyenne = if (nTotal > 0) gParcelleTotal / nTotal else 0.0

        val sPct = if (nHaTotal > 0.0 && ho > 0.0) {
            10746.0 / (ho * sqrt(nHaTotal))
        } else 0.0

        val vTotalGlobal = volumes?.values?.sum()
        val vTrituGlobal = if (split) classRows.mapNotNull { it.vTrituClass }.sum() else null
        val vBoisOeuvreGlobal = if (split) classRows.mapNotNull { it.vBoisOeuvreClass }.sum() else null
        val vTotalHa = vTotalGlobal?.div(surfaceHa)
        val vTrituHa = vTrituGlobal?.div(surfaceHa)
        val vBoisOeuvreHa = vBoisOeuvreGlobal?.div(surfaceHa)
        val pctBoisNonTrituGlobal = vBoisOeuvreGlobal?.let { it / requireNotNull(vTotalGlobal) * 100.0 }

        val nParEssenceTotal: Map<String, Int> = byClassAndEssence
            .flatMap { (_, emap) -> emap.mapValues { it.value.size }.entries }
            .groupBy({ it.key }, { it.value })
            .mapValues { (_, list) -> list.sum() }

        val pctEssenceByTiges = nParEssenceTotal.mapValues { (_, n) ->
            if (nTotal > 0) n.toDouble() / nTotal.toDouble() else 0.0
        }

        // Pourcentages par catégories (N et G), appliqués uniquement sur les lignes de début de catégorie.
        val nCat1 = allowedClasses.filter { isCat1(it) }.sumOf { nByClass[it] ?: 0 }
        val nCat2 = allowedClasses.filter { isCat2(it) }.sumOf { nByClass[it] ?: 0 }
        val nCat3 = allowedClasses.filter { isCat3(it) }.sumOf { nByClass[it] ?: 0 }

        val gCat1 = allowedClasses.filter { isCat1(it) }.sumOf { gParcelleByClass[it] ?: 0.0 }
        val gCat2 = allowedClasses.filter { isCat2(it) }.sumOf { gParcelleByClass[it] ?: 0.0 }
        val gCat3 = allowedClasses.filter { isCat3(it) }.sumOf { gParcelleByClass[it] ?: 0.0 }

        val classesWithPct = classRows.map { row ->
            val pctN = when {
                isCat1(row.diamClassCm) && row.diamClassCm == 20 -> if (nTotal > 0) nCat1.toDouble() / nTotal else 0.0
                isCat2(row.diamClassCm) && row.diamClassCm == 30 -> if (nTotal > 0) nCat2.toDouble() / nTotal else 0.0
                isCat3(row.diamClassCm) && row.diamClassCm == 50 -> if (nTotal > 0) nCat3.toDouble() / nTotal else 0.0
                else -> null
            }
            val pctG = when {
                isCat1(row.diamClassCm) && row.diamClassCm == 20 -> if (gParcelleTotal > 0.0) gCat1 / gParcelleTotal else 0.0
                isCat2(row.diamClassCm) && row.diamClassCm == 30 -> if (gParcelleTotal > 0.0) gCat2 / gParcelleTotal else 0.0
                isCat3(row.diamClassCm) && row.diamClassCm == 50 -> if (gParcelleTotal > 0.0) gCat3 / gParcelleTotal else 0.0
                else -> null
            }
            row.copy(pctNCategory = pctN, pctGCategory = pctG)
        }

        val totals = GlobalTotals(
            nTotal = nTotal,
            nHaTotal = nHaTotal,
            gParcelleTotal = gParcelleTotal,
            gHaTotal = gHaTotal,
            dmGlobalM = dmGlobalM,
            surfaceTerriereMoyenne = surfaceTerriereMoyenne,
            sPct = sPct,
            vTotal = vTotalGlobal,
            vTritu = vTrituGlobal,
            vBoisOeuvre = vBoisOeuvreGlobal,
            vTotalHa = vTotalHa,
            vTrituHa = vTrituHa,
            vBoisOeuvreHa = vBoisOeuvreHa,
            pctBoisNonTrituGlobal = pctBoisNonTrituGlobal,
            pctEssenceByTiges = pctEssenceByTiges
        )

        return ResultatPeuplementAvantCoupe(classesWithPct, totals)
    }

    private fun gUnitForD(diamCm: Double): Double {
        val dM = diamCm / 100.0
        return (PI / 4.0) * dM.pow(2.0)
    }

    // Aucun résultat partiel et aucun arrondi du diamètre pour entrer dans le domaine du tarif.
    private fun completeVolumes(
        tariff: DouglasTariff, trees: List<Tige>, dominantHeightM: Double?, surfaceHa: Double,
        confirmedTotalHeightsM: Map<String, Double>,
    ): Map<String, Double>? {
        val first = trees.first()
        if (first.parcelleId.isBlank() || trees.any {
                it.parcelleId != first.parcelleId || it.placetteId != first.placetteId ||
                    it.sessionId != first.sessionId
            }) return null
        if (tariff == DouglasTariff.INDIVIDUAL && (confirmedTotalHeightsM.size != trees.size ||
                trees.any { it.hauteurM == null || confirmedTotalHeightsM[it.id] != it.hauteurM }
            )) return null
        val volumes = mutableMapOf<String, Double>()
        for (tree in trees) {
            if (tree.deletedAt != null || tree.id.isBlank() || tree.id in volumes) return null
            volumes[tree.id] = tariff.volume7M3(tree.essenceCode, tree.diamCm, dominantHeightM, confirmedTotalHeightsM[tree.id])
                ?: return null
        }
        val perHa = volumes.values.sum() / surfaceHa
        return volumes.takeIf { perHa.isFinite() && perHa > 0 }
    }

    private fun diamToClassFixed(diamCm: Double, allowed: List<Int>): Int =
        requireNotNull(allowed.minWithOrNull(compareBy<Int> { kotlin.math.abs(it - diamCm) }.thenByDescending { it }))
}
