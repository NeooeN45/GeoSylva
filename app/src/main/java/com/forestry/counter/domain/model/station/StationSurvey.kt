package com.forestry.counter.domain.model.station

import com.forestry.counter.domain.usecase.station.*
import kotlinx.serialization.Serializable

/** Instantané des estimations au point choisi. Les relevés du technicien restent dans leur propre fiche. */
@Serializable
data class StationPoint(
    val longitude: Double, val latitude: Double, val name: String,
    val pack: String? = null, val edition: String? = null, val checksum: String? = null,
    val altitude: Int? = null, val slope: Double? = null, val direction: Double? = null,
    val commune: String? = null, val insee: String? = null, val ser: String? = null,
    val cover: String? = null, val road: Double? = null, val roadType: String? = null,
    val sources: List<String> = emptyList(), val gpsAccuracy: Float? = null,
    val roadChecked: Boolean = false, val guideReview: Boolean = false
) {
    val key get() = "$longitude/$latitude"
}

@Serializable
data class StationPlant(
    val id: String, val name: String, val latin: String,
    val layer: String = "", val certainty: String = "À vérifier", val cover: String = ""
) {
    val confirmed get() = layer.isNotEmpty() && certainty == "Confirmée"
}

@Serializable
data class StationSurvey(
    @kotlinx.serialization.Required val schema: Int = 2,
    val fields: Map<String, String> = emptyMap(),
    val point: StationPoint? = null,
    val plants: List<StationPlant> = emptyList(),
    val photos: List<DiagnosticPhoto> = emptyList(),
    val notes: String = ""
) {
    val depth get() = fields["fin2"] ?: fields["fin"]
    private fun known(k: String) = fields.has(k) && fields[k] != "Indéterminée"
    val described get() = (fields.number("fin") ?: 0.0) > 0 && known("tex") && (!fields.has("fin2") || known("tex2"))
    val photoCount get() = photos.map { it.uri }.filter(String::isNotBlank).distinct().size
    val ready get() = described && photoCount >= 2 && error() == null
    val confirmed get() = plants.filter { it.confirmed }
    internal val alerts get() = StationRules.controles(fields,point?.road) + if (plants.size == confirmed.size) emptyList()
        else listOf(StationAlert("flore","Détermination à confirmer","Ces mentions restent à part du cortège confirmé."))

    fun error(section: String? = null): String? {
        if (section == null) return listOf("site","sol","eau","flore","relief").firstNotNullOfOrNull { error(it) }
        if (section != "flore") return StationRules.erreur(fields,section)
        val seen = mutableSetOf<Pair<String,String>>()
        for (plant in plants) {
            if (plant.layer.isBlank() || plant.certainty.isBlank()) return "Précise la strate et le niveau de détermination."
            if (!seen.add(plant.id to plant.layer)) return "Cette plante figure déjà dans cette strate."
            StationRules.erreur(mapOf("taux" to plant.cover),"flore")?.let { return it }
        }
        return null
    }
}
