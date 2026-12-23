package com.forestry.counter.data.local.entity

import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import com.forestry.counter.domain.model.station.StationSurvey
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.forestry.counter.domain.model.station.Drainage
import com.forestry.counter.domain.model.station.Exposition
import com.forestry.counter.domain.model.station.Pierrosite
import com.forestry.counter.domain.model.station.PositionTopo
import com.forestry.counter.domain.model.station.StationObservation
import com.forestry.counter.domain.model.station.TestHCl
import com.forestry.counter.domain.model.station.TextureSol
import com.forestry.counter.domain.model.station.TypeHumus
import com.forestry.counter.domain.model.station.DiagnosticPhoto

@Entity(
    tableName = "station_diagnostics",
    foreignKeys = [
        ForeignKey(
            entity = ParcelleEntity::class,
            parentColumns = ["parcelleId"],
            childColumns = ["parcelleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(name = "index_station_diagnostics_parcelleId", value = ["parcelleId"])]
)
data class StationEntity(
    @PrimaryKey val id: String,
    val parcelleId: String,
    val observerName: String,
    val observationDate: Long,
    
    val isDraft: Boolean = true,
    val photosJson: String = "",

    val latitude: Double?,
    val longitude: Double?,
    val altitudeM: Double?,
    val commune: String,
    
    val pentePct: Double?,
    val exposition: String,
    val positionTopo: String,
    val distanceCourseauM: Double?,
    
    val profondeurSolCm: Int?,
    val texture: String,
    val pierrosite: String,
    val hydromorphieProfondeurCm: Int?,
    val humus: String,
    val phEstime: Double?,
    val testHcl: String,
    val drainage: String,
    val rocheMere: String,
    
    val gradientHydrique: Int,
    val gradientTrophique: Int,
    val gradientLumineux: Int,
    val gradientHumique: Int,
    
    val especesIndicatricesJson: String,
    val especesXerophiles: Boolean,
    val especesMesophiles: Boolean,
    val especesHygrophiles: Boolean,
    
    val notes: String,

    // Metadata spec GeoSylva 3.0 (GEOSYLVA-003 §3.1)
    val deletedAt: Long? = null,
    val auteur: String? = null,
    val source: String? = null,
    @ColumnInfo(name = "version", defaultValue = "1")
    val version: Int = 1,
    val surveyJson: String? = null
) {
    fun toDomain(): StationObservation {
        val survey = surveyJson?.let { raw ->
            runCatching { codec.decodeFromString(StationSurvey.serializer(),raw) }
                .getOrNull()?.takeIf { it.schema == 2 && it.error() == null }
        }
        return StationObservation(
            survey = survey,
            surveyUnreadable = surveyJson != null && survey == null,
            id = id,
            parcelleId = parcelleId,
            observerName = observerName,
            observationDate = observationDate,
            isDraft = isDraft,
            photos = survey?.photos ?: parsePhotos(photosJson),
            latitude = latitude,
            longitude = longitude,
            altitudeM = altitudeM,
            commune = commune,
            pentePct = pentePct,
            exposition = Exposition.entries.find { it.name == exposition } ?: Exposition.INCONNUE,
            positionTopo = PositionTopo.entries.find { it.name == positionTopo } ?: PositionTopo.INCONNUE,
            distanceCourseauM = distanceCourseauM,
            profondeurSolCm = profondeurSolCm,
            texture = TextureSol.entries.find { it.name == texture } ?: TextureSol.INCONNUE,
            pierrosite = Pierrosite.entries.find { it.name == pierrosite } ?: Pierrosite.FAIBLE,
            hydromorphieProfondeurCm = hydromorphieProfondeurCm,
            humus = TypeHumus.entries.find { it.name == humus } ?: TypeHumus.INCONNU,
            phEstime = phEstime,
            testHcl = TestHCl.entries.find { it.name == testHcl } ?: TestHCl.NEGATIF,
            drainage = Drainage.entries.find { it.name == drainage } ?: Drainage.NORMAL,
            rocheMere = rocheMere,
            gradientHydrique = gradientHydrique,
            gradientTrophique = gradientTrophique,
            gradientLumineux = gradientLumineux,
            gradientHumique = gradientHumique,
            especesIndicatrices = survey?.confirmed?.map { it.name } ?: parseEspeces(especesIndicatricesJson),
            especesXerophiles = especesXerophiles,
            especesMesophiles = especesMesophiles,
            especesHygrophiles = especesHygrophiles,
            notes = notes,
            deletedAt = deletedAt,
            auteur = auteur,
            source = source,
            version = version
        )
    }

    companion object {
        private val codec = Json { encodeDefaults = true }

        fun fromDomain(obs: StationObservation): StationEntity {
            require(!obs.surveyUnreadable)
            return StationEntity(
                surveyJson = obs.survey?.let { codec.encodeToString(it) },
                id = obs.id,
                parcelleId = obs.parcelleId,
                observerName = obs.observerName,
                observationDate = obs.observationDate,
                isDraft = obs.isDraft,
                photosJson = serializePhotos(obs.photos),
                latitude = obs.latitude,
                longitude = obs.longitude,
                altitudeM = obs.altitudeM,
                commune = obs.commune,
                pentePct = obs.pentePct,
                exposition = obs.exposition.name,
                positionTopo = obs.positionTopo.name,
                distanceCourseauM = obs.distanceCourseauM,
                profondeurSolCm = obs.profondeurSolCm,
                texture = obs.texture.name,
                pierrosite = obs.pierrosite.name,
                hydromorphieProfondeurCm = obs.hydromorphieProfondeurCm,
                humus = obs.humus.name,
                phEstime = obs.phEstime,
                testHcl = obs.testHcl.name,
                drainage = obs.drainage.name,
                rocheMere = obs.rocheMere,
                gradientHydrique = obs.gradientHydrique,
                gradientTrophique = obs.gradientTrophique,
                gradientLumineux = obs.gradientLumineux,
                gradientHumique = obs.gradientHumique,
                especesIndicatricesJson = serializeEspeces(obs.especesIndicatrices),
                especesXerophiles = obs.especesXerophiles,
                especesMesophiles = obs.especesMesophiles,
                especesHygrophiles = obs.especesHygrophiles,
                notes = obs.notes,
                deletedAt = obs.deletedAt,
                auteur = obs.auteur,
                source = obs.source,
                version = obs.version
            )
        }

        private fun parseEspeces(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return try {
                val list = mutableListOf<String>()
                val cleaned = json.removeSurrounding("[", "]")
                if (cleaned.isNotBlank()) {
                    cleaned.split(",").forEach {
                        list.add(it.trim().removeSurrounding("\""))
                    }
                }
                list
            } catch (e: Exception) {
                emptyList()
            }
        }

        private fun serializeEspeces(list: List<String>): String {
            if (list.isEmpty()) return "[]"
            return list.joinToString(",", prefix = "[", postfix = "]") { "\"$it\"" }
        }

        private fun parsePhotos(json: String): List<DiagnosticPhoto> {
            if (json.isBlank() || json == "[]") return emptyList()
            return try {
                val list = mutableListOf<DiagnosticPhoto>()
                val cleaned = json.removeSurrounding("[", "]")
                if (cleaned.isNotBlank()) {
                    // Very basic manual parsing. Assuming no | inside uri/legend/type
                    cleaned.split(";;").forEach { item ->
                        val parts = item.split("|")
                        if (parts.size >= 3) {
                            list.add(DiagnosticPhoto(uri = parts[0], legend = parts[1], type = parts[2]))
                        }
                    }
                }
                list
            } catch (e: Exception) {
                emptyList()
            }
        }

        private fun serializePhotos(photos: List<DiagnosticPhoto>): String {
            if (photos.isEmpty()) return "[]"
            return photos.joinToString(";;", prefix = "[", postfix = "]") { 
                "${it.uri}|${it.legend}|${it.type}"
            }
        }
    }
}
