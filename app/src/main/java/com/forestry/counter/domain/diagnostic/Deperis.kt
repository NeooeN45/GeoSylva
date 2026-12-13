package com.forestry.counter.domain.diagnostic

import java.util.Locale
import kotlinx.serialization.Serializable

enum class DeperisCriterion { MR, MA }
enum class DeperisGrade { A, B, C, D, E, F, MORT }

data class DeperisSummary(val living: Int, val degraded: Int, val severelyDegraded: Int, val dead: Int) {
    val degradedPercent: Double? get() = if (living == 0) null else 100.0 * degraded / living
}

/**
 * DSF, fiches Chêne sessile et Pin maritime, p. 1, lignes MB et colonnes MR ou MA.
 * https://agriculture.gouv.fr/telecharger/126316 et https://agriculture.gouv.fr/telecharger/126330
 * La case 5/5 est distincte de F. Aucun pronostic ni diagnostic du peuplement entier.
 */
object Deperis {
    const val PROTOCOL = "DEPERIS_DSF_V1"
    private val grid = listOf("ABCDEF", "BBCDEF", "CCDDEF", "DDDEFF", "EEEFFF", "FFFFFM")

    fun grade(branches: Int?, loss: Int?): DeperisGrade? {
        if (branches == null || loss == null || branches !in 0..5 || loss !in 0..5) return null
        return DeperisGrade.entries.single { it.name.first() == grid[branches][loss] }
    }

    fun criterion(category: String?) = when (category?.trim()?.lowercase(Locale.ROOT)) {
        "feuillu", "feuillus" -> DeperisCriterion.MR
        "résineux", "conifère", "conifères" -> DeperisCriterion.MA
        else -> null
    }

    fun summary(grades: List<DeperisGrade>): DeperisSummary {
        val dead = grades.count { it == DeperisGrade.MORT }
        val severe = grades.count { it == DeperisGrade.E || it == DeperisGrade.F }
        return DeperisSummary(grades.size - dead, grades.count { it == DeperisGrade.D } + severe, severe, dead)
    }
}

/** En-tête immuable de l'observation. MB et MR/MA sont deux mesures atomiques séparées. */
@Serializable
data class DeperisTree(
    val visitId: String, val tag: String, val species: String, val grade: DeperisGrade,
    val trackId: String? = null, val previousId: String? = null,
    val photoId: String? = null, val photoHash: String? = null,
    val fixTime: Long? = null,
)

@Serializable
data class DeperisRecord(
    val tree: DeperisTree, val observedAt: Long, val criterion: DeperisCriterion,
    val branches: Int, val loss: Int, val observationId: String, val speciesCode: String,
    val position: CrownPosition? = null,
)

@Serializable
data class CrownPosition(val longitude: Double, val latitude: Double, val accuracyM: Double, val fixedAt: Long) {
    init {
        require(longitude in -180.0..180.0 && latitude in -90.0..90.0)
        require(accuracyM.isFinite() && accuracyM > 0 && fixedAt > 0)
    }

    fun wkt() = "POINT ($longitude $latitude)"
}

@Serializable
data class DeperisSeal(val visitId: String, val scope: String, val closedAt: Long, val hash: String)

/** Une réouverture contrôle le contenu exact des observations, y compris les notes et positions. */
fun deperisDigest(scope: String, rows: List<DeperisRecord>): String {
    val canonical = kotlinx.serialization.json.Json.encodeToString(
        kotlinx.serialization.builtins.ListSerializer(DeperisRecord.serializer()), rows.sortedBy { it.observationId })
    val input = "${Deperis.PROTOCOL}\n$scope\n$canonical"
    return java.security.MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }
}

/** Une suggestion modifiable, jamais une identification de l’arbre. */
fun nextTreeTag(last: String): String? {
    val suffix = last.takeLastWhile { it in '0'..'9' }
    val number = suffix.toLongOrNull() ?: return null
    if (number == Long.MAX_VALUE) return null
    return (last.dropLast(suffix.length) + (number + 1).toString().padStart(suffix.length, '0'))
        .takeIf { it.length <= 48 }
}
