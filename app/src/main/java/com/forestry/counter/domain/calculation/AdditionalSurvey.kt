package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.calculation.CubageCheckResult.Refusal
import com.forestry.counter.domain.calculation.CubageMeasure.*
import com.forestry.counter.domain.calculation.ExtraMethod.*
import java.math.BigDecimal
import java.util.Collections

/** Projection en lecture seule du relevé contrôlé. Pas de GPS, de photo ni d'identité du technicien. */
internal data class CubageStem(
    val id: String, val family: CubageFamily, val species: String, val name: String,
    val diameter: Double, val height: Double?, val number: Int?,
)

internal class CubageSurvey(codeInsee: String?, observations: List<CubageStem>) {
    val stems: List<CubageStem> = Collections.unmodifiableList(observations.toList())
    private val commune = codeInsee?.trim().orEmpty()
    val families = stems.map { it.family }.distinct().sorted()
    val mixed get() = families.size > 1

    fun fields(method: ExtraMethod): List<CubageMeasure> = when (method) {
        ALGAN -> if (mixed) listOf(N_BROAD, N_CONIFER) else listOf(N)
        LOBSANN, REICHSHOFFEN, DOUGLAS_HT -> listOf(ZONE)
        DOUGLAS_HO -> listOf(ZONE, HO)
        else -> emptyList()
    }

    /** Le code INSEE ne suffit pas à prouver le rattachement à une forêt aménagée.
     * En son absence, seule une déclaration explicite du technicien permet cet essai. */
    fun limitation(method: ExtraMethod): String? = when {
        !method.onSurvey -> "La méthode exige des mesures complémentaires."
        stems.isEmpty() -> "Le relevé ne contient aucune tige."
        method == LOBSANN && commune.isNotEmpty() && commune != "67271" -> "La commune renseignée ne correspond pas à Lobsann."
        method == REICHSHOFFEN && commune.isNotEmpty() && commune != "67388" -> "La commune renseignée ne correspond pas à Reichshoffen."
        method == LOBSANN && CubageFamily.RESINEUX in families -> "Le n° 12 de Lobsann est réservé ici aux feuillus."
        method in setOf(DOUGLAS_HO, DOUGLAS_HT) && stems.any { it.species != "DOUGLAS_VERT" } ->
            "Le total exige un relevé composé uniquement de Douglas. Pour un Douglas isolé en mélange, utilisez le tarif par arbre en saisie manuelle."
        method in setOf(DOUGLAS_HO, DOUGLAS_HT) && stems.any { it.diameter !in 20.0..75.0 } ->
            "Une tige sort du domaine de 20 à 75 cm."
        method == DOUGLAS_HT && stems.any { it.height == null || it.height <= 1.3 || !SanityChecker.plausibleTreeHeight(it.height) } ->
            "Il manque une hauteur totale valide. Corrigez la tige dans le relevé."
        else -> null
    }

    /** Un essai local sans code communal reste possible, sa confirmation exige un rattachement vérifiable. */
    fun confirmationLimit(method: ExtraMethod): String? = when {
        method in setOf(LOBSANN, REICHSHOFFEN) && commune.isEmpty() ->
            "Renseignez le code INSEE de la parcelle pour confirmer cette table locale."
        else -> limitation(method)
    }

    fun calculate(method: ExtraMethod, values: Map<CubageMeasure, String>, checked: Set<String> = emptySet()): CubageCheckResult {
        limitation(method)?.let { return Refusal(it) }
        val fields = fields(method)
        val dominant = values[HO]?.let { AdditionalCubage.parseNumber(it) }
        if (method == DOUGLAS_HO &&
            (dominant == null || dominant <= 1.3 || !SanityChecker.plausibleTreeHeight(dominant))) {
            return Refusal("Vérifiez la hauteur dominante en mètres. GeoSylva attend plus de 1,30 m et au plus 65 m.")
        }
        if (values.keys != fields.toSet()) return Refusal("Renseignez uniquement les paramètres nécessaires au relevé.")
        for (field in fields) {
            if (field != HO && values[field] !in method.options(field).keys) return Refusal("Choix invalide · ${field.label}")
        }
        if (method == DOUGLAS_HT && checked != stems.map { it.id }.toSet()) {
            return Refusal("Vérifiez chaque hauteur totale dans la liste des tiges.")
        }
        if (method != DOUGLAS_HT && checked.isNotEmpty()) return Refusal("Confirmations étrangères à ce calcul.")
        fun number(family: CubageFamily): Int = when (method) {
            LOBSANN -> 12
            REICHSHOFFEN -> if (family == CubageFamily.FEUILLUS) 13 else 11
            else -> values.getValue(numberField(family)).toInt()
        }

        val totals = linkedMapOf<String, BigDecimal>()
        val counts = mutableMapOf<String, Int>()
        val species = mutableMapOf<String, CubageStem>()
        for (stem in stems) {
            val d = stem.diameter
            val v = when (method) {
                ALGAN -> AlganTable.COMMON.volumeM3(number(stem.family), d)
                LOBSANN -> AlganTable.LOBSANN.volumeM3(number(stem.family), d)
                REICHSHOFFEN -> AlganTable.REICHSHOFFEN.volumeM3(number(stem.family), d)
                DOUGLAS_HO -> DouglasTariff.REGULAR_STAND.volume7M3(stem.species, d, dominant, null)
                DOUGLAS_HT -> DouglasTariff.INDIVIDUAL.volume7M3(stem.species, d, null, stem.height)
                else -> null
            }
            if (v == null || v <= 0.0 || !v.isFinite()) {
                return Refusal("${stem.name} · Ø ${d.toString().removeSuffix(".0").replace('.', ',')} cm. Mesure hors domaine, classe absente ou contradictoire. Aucun total partiel.")
            }
            if (method.quantity == CubageQuantity.STEM7 &&
                SanityChecker.checkTreeVolume(stem.id, d, v).any { it.severity == SanitySeverity.ERROR }) {
                return Refusal("Vérifiez les unités du diamètre et de la hauteur. Aucun total partiel.")
            }
            totals[stem.species] = (totals[stem.species] ?: BigDecimal.ZERO).add(BigDecimal.valueOf(v))
            counts[stem.species] = counts.getOrDefault(stem.species, 0) + 1
            species[stem.species] = stem
        }
        val total = totals.values.fold(BigDecimal.ZERO, BigDecimal::add).toDouble()
        if (!total.isFinite() || total <= 0.0) return Refusal("Volume hors domaine.")
        val rows = totals.map { (code, sum) ->
            val stem = species.getValue(code)
            CubageSubtotal(stem.family, stem.name, counts.getValue(code), sum.toDouble(), code)
        }.sortedWith(compareBy({ it.family }, { it.species }, { it.speciesCode }))
        val labels = if (method in setOf(ALGAN, LOBSANN, REICHSHOFFEN)) families.map {
            val label = if (it == CubageFamily.FEUILLUS) "Feuillus" else "Résineux"
            "$label · Algan n° ${number(it)}"
        } else emptyList()
        return CubageCheckResult.Total(method, total, labels, rows)
    }
}
