package com.forestry.counter.domain.usecase.station

import com.forestry.counter.domain.model.station.StationObservation
import com.forestry.counter.domain.model.station.StationSurvey

internal fun StationSurvey.limit(): String = if (point?.guideReview == true)
    "Parcelle hors des 99 périmètres vérifiés." else "Aucune clé locale qualifiée pour ce relevé."

/** Même lecture factuelle dans l'historique et à l'export, indépendante des calculs historiques. */
internal fun StationObservation.stationReport(): List<Pair<String,List<String>>> = buildList {
    if (surveyUnreadable) {
        add("Version non lisible" to listOf("Mets à jour GeoSylva pour relire cette fiche."))
        return@buildList
    }
    val s = survey
    if (s == null) {
        add("Ancien relevé · lecture seule" to listOfNotNull(
            observerName.takeIf(String::isNotEmpty),commune.takeIf(String::isNotEmpty),
            altitudeM?.let { "Altitude · $it m" }, pentePct?.let { "Pente · $it %" },
            "Exposition · ${exposition.labelFr}", "Position · ${positionTopo.labelFr}",
            profondeurSolCm?.let { "Profondeur · $it cm" },"Texture · ${texture.labelFr}",
            "Humus · ${humus.labelFr}", "Drainage · ${drainage.labelFr}", phEstime?.let { "pH · $it" },
            especesIndicatrices.joinToString(", ").takeIf(String::isNotBlank),notes.takeIf(String::isNotBlank)
        ))
        return@buildList
    }
    val f = s.fields
    fun section(label: String, vararg fields: Pair<String,String>) {
        val lines = fields.mapNotNull { (k,name) -> f[k]?.let { "$name · $it" + if (f["auto_$k"] == "1") " (piste retenue)" else "" } }
        if (lines.isNotEmpty()) add(label to lines)
    }
    add("Station non déterminée" to listOf(s.limit(),"Les gradients hydrique, trophique, lumineux et humique restent sans note."))
    s.point?.let { p ->
        add((if (p.pack != null) "Carte · estimations au point ${p.name}" else "Position GPS") to listOfNotNull(
            "WGS84 · latitude ${p.latitude.stationText(6)}° · longitude ${p.longitude.stationText(6)}°",
            p.gpsAccuracy?.let { "Précision annoncée ± ${it.toInt()} m" },
            p.commune?.let { "$it · ${p.insee.orEmpty()}" },p.ser,p.cover,
            p.altitude?.let { "Altitude EGM96 ≈ $it m" },p.slope?.let { "Pente ≈ ${it.stationText()} %" },
            p.direction?.let { "Descente ≈ ${it.stationText()}° par rapport au nord géographique" },
            p.road?.let { "Voie à ${it.stationText()} m · ${p.roadType.orEmpty()}" }
        ))
    }
    section("Zone de relevé","date" to "Date","surface" to "Surface (m²)","chemin" to "Chemin (m)",
        "lisiere" to "Lisière ou clairière (m)","homogene" to "Milieu homogène","perturbe" to "Ouverture récente")
    section("Relief · terrain","alt" to "Altitude (m)","pente" to "Pente (%)","az" to "Azimut magnétique",
        "unite" to "Unité de visée","topo" to "Position topographique")
    section("Profil depuis le sol minéral","outil" to "Sondage","arret" to "Motif d’arrêt",
        "fin" to "Horizon 1 jusqu’à (cm)","eg" to "Éléments > 2 mm (%)","tex" to "Texture 1",
        "fin2" to "Horizon 2 jusqu’à (cm)","eg2" to "Éléments > 2 mm (%)","tex2" to "Texture 2")
    StationRules.grossiers40(f)?.let {
        add("Éléments > 2 mm · 0–40 cm" to listOf("Moyenne pondérée par épaisseur ≈ ${it.stationText()} % du volume."))
    }
    section("Toucher · premier horizon","grains" to "Grains rugueux","doux" to "Toucher doux","colle" to "Pâte collante")
    section("Humus","aere" to "Humus aéré","ol" to "OL","of" to "OF","oh" to "OH","structure" to "Horizon A",
        "epoh" to "Épaisseur OH (mm)","transition" to "Transition","oln" to "OLn","olv" to "OLv",
        "grumeaux" to "Grumeaux","forme" to "Forme retenue")
    section("Analyses","ph" to "pH","protocole" to "Méthode","zph" to "Prélèvement (cm)",
        "hcl" to "Test HCl","zcal" to "Profondeur du test (cm)")
    section("Eau et drainage","rouille" to "Taches rouille","pox" to "Première apparition (cm)",
        "gley" to "Gley","pg" to "Première apparition (cm)","nappe" to "Eau libre (cm)","drainage" to "Drainage estimé")
    if (s.plants.isNotEmpty()) add("Flore par strate" to s.plants.map {
        listOf(it.name,it.latin,it.layer,it.certainty,it.cover.takeIf(String::isNotEmpty)?.plus(" %").orEmpty()).filter(String::isNotBlank).joinToString(" · ")
    })
    if (s.alerts.isNotEmpty()) add("À vérifier sur place" to s.alerts.map { "${it.titre} · ${it.detail}" })
    if (s.photos.isNotEmpty()) add("Photographies du dossier" to s.photos.mapIndexed { i,v -> "${i+1} · ${v.type}  ${v.legend}" })
    if (s.notes.isNotBlank()) add("Notes de terrain" to listOf(s.notes))
    s.point?.let { p ->
        if (p.pack != null) add("Provenance" to (listOfNotNull("Pack ${p.pack} · édition ${p.edition}",p.checksum?.let { "SHA-256 · $it" },
            if (p.guideReview) "Guides des stations forestières · Société Forestière · 22/09/2026 · Licence Ouverte 2.0" else null) + p.sources.distinct()))
    }
}
