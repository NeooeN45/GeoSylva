package com.forestry.counter.domain.usecase.ripisylve

import com.forestry.counter.domain.model.station.DiagnosticPhoto
import kotlinx.serialization.Serializable

/** Les chaînes conservent les zéros explicites, la virgule et les champs laissés en attente. */
@Serializable
data class RipisylveSurvey(
    @kotlinx.serialization.Required val schema: Int = 1,
    val lieu: String = "", val rive: String = "", val longueur: String = "",
    val couvert: String = "", val largeur: String = "",
    val herbe: String = "", val arbuste: String = "", val arbre: String = "",
    val ess: String = "", val tp: String = "", val p: String = "", val m: String = "", val g: String = "",
    val micro: String = "", val san: String = "", val inv: String = "", val inad: String = "", val stab: String = "",
    val note: String = "", val photos: List<DiagnosticPhoto> = emptyList()
) {
    val hasObservations: Boolean get() = copy(lieu = "", rive = "", longueur = "") != RipisylveSurvey()
    fun clear(section: Int): RipisylveSurvey = when (section) {
        0 -> copy(couvert = "", largeur = "")
        1 -> copy(herbe = "", arbuste = "", arbre = "")
        2 -> copy(ess = "", tp = "", p = "", m = "", g = "")
        3 -> copy(micro = "")
        4 -> copy(san = "", inv = "", inad = "", stab = "")
        5 -> copy(photos = emptyList(), note = "")
        6 -> copy(lieu = "", rive = if (hasObservations) rive else "", longueur = "")
        else -> this
    }

    /** Les incohérences d’interprétation empêchent le total, pas la conservation d’un brouillon. */
    fun error(section: Int? = null): String? = RipisylveSurveyEngine.inputError(this, section)
}

data class RipisylveEvaluation(
    val points: List<Int?>, val total: Int?, val issues: List<String>,
    val coverage: Double?, val classes: Int?, val layers: Int?, val stems: Int?,
    val siteReady: Boolean
) {
    val completed get() = points.count { it != null }
}

/**
 * Balligand et Havet, Forêt-entreprise 242 (2018), p. 49 à 53, tableau p. 53.
 * Lecture indicative, sans équivalence avec un diagnostic de terrain validé.
 * Les décotes suivent des intervalles croissants pour les inégalités imprimées ambiguës.
 * La continuité suit le tableau et non l’arrondi de la valeur affichée.
 */
object RipisylveSurveyEngine {
    private val format = Regex("""[0-9]{1,5}([.,][0-9]{1,3})?""")
    private val count = Regex("[0-9]{1,5}")
    private fun String.quantity() = trim().takeIf(count::matches)?.toInt()
    // Unités entières au millième pour éviter les erreurs binaires aux bornes.
    private fun String.units(max: Int = 100): Long? {
        val x = trim().replace(',', '.')
        if (!format.matches(x)) return null
        val result = x.substringBefore('.').toLong() * 1000L + x.substringAfter('.', "").padEnd(3, '0').toLong()
        return result.takeIf { it <= max * 1000L }
    }
    private fun String.lengthMm() = units(99999)
    private fun String.invalid(valid: Boolean) = isNotBlank() && !valid
    private val sides = setOf("gauche", "droite")
    private val widths = mapOf("rang" to 0, "moy" to 10, "large" to 20)
    fun inputError(s: RipisylveSurvey, section: Int? = null): String? = with(s) {
        fun inScope(n: Int) = section == null || section == n
        if (schema != 1) return "Version de fiche non prise en charge."
        val length = longueur.lengthMm()
        val cover = couvert.lengthMm()
        if (inScope(6)) {
            if (lieu.length > 80 || rive.invalid(rive in sides)) return "Vérifiez le repère et la rive."
            if (longueur.invalid(length != null && length > 0)) return "Indiquez une longueur strictement positive en mètres."
        }
        if (inScope(0)) {
            if (couvert.invalid(cover != null)) return "Indiquez une longueur positive ou nulle, au millimètre près."
            if (largeur.invalid(largeur in widths)) return "Vérifiez la classe de largeur."
        }
        if ((inScope(0) || inScope(6)) && cover != null && length != null && cover > length)
            return "Le linéaire couvert dépasse le tronçon de $longueur m."
        if ((inScope(1) && listOf(herbe, arbuste, arbre).any { it.invalid(it.units() != null) }) ||
            (inScope(4) && listOf(san, inv, stab).any { it.invalid(it.units() != null) }))
            return "Indiquez un pourcentage de 0 à 100, avec trois décimales au maximum."
        if ((inScope(2) && listOf(ess, tp, p, m, g).any { it.invalid(it.quantity() != null) }) ||
            (inScope(3) && micro.invalid(micro.quantity() != null)) ||
            (inScope(4) && inad.invalid(inad.quantity() != null)))
            return "Indiquez un nombre entier de 0 à 99 999."
        if (inScope(5) && (note.length > 4000 || photos.size > 12 ||
                photos.any { !it.uri.startsWith("content://") || it.legend.length > 240 } ||
                photos.map { it.uri }.distinct().size != photos.size)) return "Vérifiez les notes et les photos de cette fiche."
        null
    }

    fun evaluate(s: RipisylveSurvey): RipisylveEvaluation = with(s) {
        val length = longueur.lengthMm()?.takeIf { it > 0 }
        val cover = couvert.lengthMm()
        val site = length != null && rive in sides && lieu.isNotBlank()
        val linear = if (length != null && cover != null && cover <= length) cover * 100 else null
        val ratio = if (linear != null && length != null) linear.toDouble() / length else null
        val continuity = if (linear == null || length == null) null else when {
            linear <= 10 * length -> 0
            linear <= 25 * length -> 5
            linear <= 50 * length -> 10
            linear <= 75 * length -> 20
            else -> 30
        }
        val strata = listOf(herbe, arbuste, arbre).mapNotNull { it.units() }
        val layers = strata.takeIf { it.size == 3 }?.count { it >= 25000 }
        val species = ess.quantity()
        val byClass = listOf(tp, p, m, g).mapNotNull { it.quantity() }
        val stems = byClass.takeIf { it.size == 4 }?.sum()
        val classes = if (stems != null && stems > 0) byClass.count { 10 * it >= stems } else null
        fun surface(x: Long): Int = when {
            x <= 5000 -> 0
            x <= 25000 -> -10
            x < 50000 -> -15
            else -> -20
        }
        val points = listOf(
            continuity, widths[largeur],
            layers?.takeIf { it > 0 }?.let { 10 * (it - 1) },
            species?.let { when { it < 5 -> 0; it < 8 -> 5; else -> 10 } },
            classes?.let { when (it) { 4 -> 10; 2, 3 -> 5; else -> 0 } },
            micro.quantity()?.coerceAtMost(2)?.times(5),
            san.units()?.let(::surface),
            inv.units()?.let { if (it in 1L..5000L) -5 else surface(it) },
            inad.quantity()?.let { when (it) { 0 -> 0; in 1..3 -> -5; else -> -10 } },
            stab.units()?.let { when { it < 10000 -> 0; it <= 30000 -> -5; else -> -10 } }
        )
        val sum = points.filterNotNull().takeIf { it.size == 10 }?.sum()
        val issues = buildList {
            error()?.let { add(it) }
            if (!site) add("Précisez le tronçon, la rive et sa longueur.")
            else if (length != 50000L) add("Observation libre. Le total est réservé aux tronçons de 50 m.")
            if (layers == 0) add("Aucune strate à 25 %. Ce cas reste à qualifier.")
            if (stems == 0) add("Aucune tige. La répartition par diamètre est indéterminée.")
            val woody = (arbuste.units() ?: 0) > 0 || (arbre.units() ?: 0) > 0 || largeur in widths || (stems ?: 0) > 0
            if (species == 0 && (woody || (cover ?: 0) > 0 || (inad.quantity() ?: 0) > 0))
                add("Des ligneux sont présents mais aucune espèce n’est comptée.")
            if (species != null && stems != null && stems > 0 && species > stems)
                add("Plus d’espèces que de tiges. Vérifiez le périmètre du relevé.")
            if (cover == 0L && woody) add("Couvert nul et présence de ligneux. Vérifiez le linéaire et la largeur.")
            if (sum != null && sum < -20) add("Somme hors de la plage publiée. Vérification nécessaire.")
        }
        RipisylveEvaluation(points, sum?.takeIf { issues.isEmpty() }, issues, ratio, classes, layers, stems, site)
    }
}
