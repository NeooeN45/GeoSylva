package com.forestry.counter.domain.usecase.station

import java.time.LocalDate
import java.util.Locale

internal typealias StationFields = Map<String, String>
internal data class StationAlert(val section: String, val titre: String, val detail: String)
internal fun StationFields.has(key: String) = !get(key).isNullOrBlank()
private val decimal = Regex("-?[0-9]+([.,][0-9]+)?")
internal fun StationFields.number(key: String) =
    get(key)?.takeIf { decimal.matches(it) }?.replace(',', '.')?.toDoubleOrNull()?.takeIf(Double::isFinite)
internal fun Double.stationText(digits: Int = 1) = String.format(Locale.FRANCE, "%." + digits + "f", this)

/** Les champs sans valeur restent absents. Aucune classification stationnelle sans clé territoriale. */
internal object StationRules {
    private val measures = mapOf(
        "site" to listOf("surface", "chemin", "lisiere"),
        "relief" to listOf("alt", "pente", "az", "distanceEau"),
        "sol" to listOf("fin", "fin2", "eg", "eg2", "ph", "zph", "zcal", "epoh"),
        "eau" to listOf("pox", "pg", "nappe"), "flore" to listOf("taux")
    )
    private val names = mapOf(
        "surface" to "Surface", "chemin" to "Chemin", "lisiere" to "Lisière", "alt" to "Altitude",
        "pente" to "Pente", "az" to "Azimut", "fin" to "Premier horizon", "fin2" to "Second horizon",
        "eg" to "Éléments grossiers 1", "eg2" to "Éléments grossiers 2", "ph" to "pH",
        "zph" to "Prélèvement du pH", "zcal" to "Test HCl", "epoh" to "Épaisseur OH",
        "pox" to "Taches rouille", "pg" to "Gley", "nappe" to "Eau libre", "taux" to "Recouvrement",
        "distanceEau" to "Distance au cours d’eau"
    )

    fun azimut(f: StationFields): Double? {
        val x = f.number("az") ?: return null
        return when (f["unite"]) {
            "gon" -> x.takeIf { it >= 0 && it < 400 }?.times(0.9)
            "°" -> x.takeIf { it >= 0 && it < 360 }
            else -> null
        }
    }

    /** Estimation continue sur 0–40 cm. Pas d'extrapolation si l'outil s'arrête en cours de profil. */
    fun grossiers40(f: StationFields): Double? {
        val z = f.number("fin")?.takeIf { it > 0 } ?: return null
        val z2 = f.number("fin2")
        if (f.has("fin2") && (z2 == null || z2 <= z)) return null
        val a = f.number("eg")?.takeIf { it in 0.0..100.0 } ?: return null
        if (z >= 40) return a
        if (z2 == null || z2 < 40) return null
        val b = f.number("eg2")?.takeIf { it in 0.0..100.0 } ?: return null
        return (a * z + b * (40 - z)) / 40
    }

    fun texture(f: StationFields): String? {
        if (f.number("eg") == 100.0 || f.number("fin") == 0.0) return null
        return when (listOf(f["grains"], f["doux"], f["colle"])) {
            listOf("Oui", "Non", "Non") -> "Sableuse"
            listOf("Non", "Oui", "Non") -> "Limoneuse"
            listOf("Non", "Non", "Oui") -> "Argileuse"
            else -> null
        }
    }

    fun aerated(f: StationFields) = f["aere"] == "Oui" && f["ol"] == "Oui"
    fun needsOh(f: StationFields) = aerated(f) && f["oh"] == "Présent" &&
        f["of"] in listOf("Continu", "Sporadique") && f["structure"] in listOf("Non grumeleux", "Absent")
    fun needsOl(f: StationFields) = aerated(f) && f["oh"] == "Absent" && f["of"] == "Absent"

    /** Clé des humus aérés, CNPF IFC, p. 29. Sur contact graduel, 10 mm appartient aux deux intervalles. */
    fun humus(f: StationFields): String? {
        if (!aerated(f)) return null
        if (needsOh(f)) {
            val mm = f.number("epoh")?.takeIf { it > 0 } ?: return null
            return when {
                f["transition"] == "Brutale" && mm >= 10 -> "Mor"
                f["transition"] != "Graduelle" || f["structure"] != "Non grumeleux" || mm == 10.0 -> null
                mm > 10 -> "Dysmoder"
                else -> "Eumoder"
            }
        }
        if (f["oh"] != "Absent") return null
        if (f["of"] == "Continu" && f["structure"] == "Non grumeleux") return "Hémimoder"
        if (f["structure"] != "Grumeleux") return null
        return when (f["of"]) {
            "Continu" -> "Dysmull"
            "Sporadique" -> "Oligomull"
            "Absent" -> mull(f)
            else -> null
        }
    }

    private fun mull(f: StationFields): String? {
        if (f["oln"] !in listOf("Continu", "Sporadique")) return null
        return when (f["olv"]) {
            "Épais et continu" -> "Oligomull"
            "Sporadique" -> "Mésomull"
            "Absent" -> when {
                f["oln"] == "Continu" && f["grumeaux"] == "Fins" -> "Mésomull"
                f["oln"] == "Sporadique" && f["grumeaux"] == "Nets et stables" -> "Eumull"
                else -> null
            }
            else -> null
        }
    }

    fun doute(f: StationFields): String? = when {
        f["aere"] == "Non" -> "Clé réservée aux humus aérés. Conserve les observations sans conclure avec cette clé."
        f["oh"] == "Présent" && f["of"] == "Absent" -> "Vérifie la succession des horizons. Un OH sans OF sort de cette clé."
        !needsOh(f) || f["transition"] != "Graduelle" -> null
        f["structure"] == "Absent" -> "Cette transition suppose un A de juxtaposition. Vérifie le contact."
        f.number("epoh") == 10.0 -> "À 10 mm, les deux plages se recouvrent dans le guide. Vérifie le contact et l’épaisseur à plusieurs endroits avant de trancher."
        else -> null
    }

    /** Origine des deux propositions stockée séparément des réponses manuelles. */
    fun change(f: StationFields, key: String, value: String, suggestion: Boolean = false): StationFields {
        val next = f.toMutableMap()
        if (value.isBlank()) next.remove(key) else next[key] = value
        if (key == "tex" || key == "forme") {
            if (suggestion) next["auto_$key"] = "1" else next.remove("auto_$key")
        }
        if (!needsOh(next)) next.keys.removeAll(setOf("transition", "epoh"))
        if (!needsOl(next)) next.keys.removeAll(setOf("oln", "olv"))
        if (next["olv"] != "Absent" || next["structure"] != "Grumeleux") next.remove("grumeaux")
        if (next["rouille"] != "Observé") next.remove("pox")
        if (next["gley"] != "Observé") next.remove("pg")
        if (next["hcl"] !in listOf("Positive", "Négative")) next.remove("zcal")
        for ((k, hint) in listOf("tex" to texture(next), "forme" to humus(next))) {
            if (next["auto_$k"] == "1" && next[k] != hint) next.keys.removeAll(setOf(k, "auto_$k"))
        }
        return next
    }

    fun erreur(f: StationFields, section: String): String? {
        for (k in measures[section].orEmpty()) {
            if (!f.has(k)) continue
            val x = f.number(k)
            if (x == null || (x < 0 && k != "alt")) return "${names[k]} à corriger."
            if (k in listOf("eg","eg2","taux") && x > 100) return "${names[k]} hors de la plage de 0 à 100 %."
            if (k in listOf("surface","epoh") && x <= 0) return "${names[k]} doit être strictement positive."
            if (k == "ph" && x > 14) return "Vérifie le pH, attendu entre 0 et 14."
        }
        when (section) {
            "site" -> if (f.has("date") && runCatching { LocalDate.parse(f["date"]) }.isFailure) return "Vérifie la date du relevé."
            "relief" -> {
                if (f.number("pente") == 0.0 && f.has("az")) return "Sur un point plat, retire l’azimut ou vérifie la pente."
                if (f.has("az") && azimut(f) == null) return "Précise l’unité et la visée, de 0 à moins de 360° ou 400 gon."
            }
            "sol" -> sol(f)?.let { return it }
        }
        if (section == "sol" || section == "eau") return depths(f)
        return null
    }

    private fun sol(f: StationFields): String? {
        val z = f.number("fin")
        val z2 = f.number("fin2")
        if (z2 != null && (z == null || z2 <= z)) return "Le second horizon doit se terminer sous le premier."
        if (z2 == null && (f.has("tex2") || f.has("eg2"))) return "Indique le fond du second horizon."
        if ((z == null || z == 0.0) && (f.has("tex") || f.has("eg") || z2 != null)) return "Vérifie l’épaisseur du premier horizon minéral."
        if (listOf("", "2").any { f.number("eg$it") == 100.0 && f.has("tex$it") })
            return "À 100 % d’éléments grossiers, vérifie la proportion ou retire la texture de la terre fine."
        if (f.has("ph") && (!f.has("zph") || !f.has("protocole"))) return "Associe au pH la profondeur et la méthode."
        if (!f.has("ph") && f.has("zph")) return "Prélèvement sans pH."
        if ((f["hcl"] in listOf("Positive","Négative")) != f.has("zcal")) return "Précise le résultat et la profondeur du test HCl."
        return null
    }

    private fun depths(f: StationFields): String? {
        val end = f.number("fin2") ?: f.number("fin")
        for ((state,k) in listOf("rouille" to "pox","gley" to "pg")) {
            if (f[state] == "Observé" && !f.has(k)) return "${names[k]} à préciser en cm, ou choisis « Incertain »."
            if (f[state] != "Observé" && f.has(k)) return "Vérifie la présence de ${names[k]}."
        }
        if (end != null) for (k in listOf("pox","pg","nappe","zph","zcal")) {
            if ((f.number(k) ?: continue) > end)
                return "${names[k]} à ${f[k]} cm, au-delà des ${f["fin2"] ?: f["fin"]} cm sondés. Vérifie les deux profondeurs du même profil."
        }
        return null
    }

    fun controles(f: StationFields, voie: Double? = null): List<StationAlert> = buildList {
        fun signal(k: String, t: String, d: String) { add(StationAlert(k, t, d)) }
        val chemin = f.number("chemin") ?: voie
        if (chemin != null && chemin < 20) {
            val terrain = f.has("chemin")
            signal("site", (if (terrain) "Chemin" else "Voie") + " à ${chemin.stationText()} m",
                if (terrain) "Distance de terrain. Contrôle l’effet de bord." else "Repère cartographique. Vérifie la distance sur place.")
        }
        if ((f.number("lisiere") ?: 20.0) < 20) signal("site","Lisière à proximité","Vérifie que la zone est représentative.")
        if (f["homogene"] == "Non") signal("site","Milieux différents","Décris chaque zone homogène séparément.")
        else if (f["homogene"] != "Oui") signal("site","Zone à vérifier","Confirme l’homogénéité du milieu.")
        if (f["perturbe"] == "Oui") signal("site","Ouverture récente","Interprète la flore et l’humus avec prudence.")
        f["date"]?.let { runCatching { LocalDate.parse(it).monthValue }.getOrNull() }?.let {
            if (it !in 4..9) signal("flore","Flore hors saison favorable","Une espèce non visible peut être présente.")
        }
        val slope = f.number("pente")
        if (slope != null && slope >= 5 && !f.has("az")) signal("relief","Exposition à relever","Vise le bas selon la plus grande pente.")
        if (slope == null && f.has("az")) signal("relief","Pente à mesurer","Distingue pente de carte et visée de terrain.")
        if (slope == 0.0 && f["topo"] == "Mi-versant") signal("relief","Replat sur versant possible","Vérifie l’échelle de l’observation.")
        if (!f.has("fin")) signal("sol","Sondage à décrire","Indique la profondeur atteinte et le motif d’arrêt.")
        else if (!f.has("arret")) signal("sol","Arrêt à préciser","Le fond du sondage ne fixe pas la limite racinaire.")
        val wet = f["rouille"] == "Observé" || f["gley"] == "Observé" || f.has("nappe")
        if (wet && f["drainage"] in listOf("Bon","Rapide")) signal("eau","Drainage à recouper","Vérifie les profondeurs, la saison et les traces anciennes.")
        if (wet && !f.has("fin")) signal("sol","Sondage non coté","Vérifie les profondeurs observées sur ce profil.")
        val issue = doute(f)
        if (issue != null) signal("humus","Humus à vérifier",issue)
        else if (humus(f) != null && f.has("forme") && f["forme"] !in listOf("Indéterminée",humus(f)))
            signal("humus","Forme d’humus à recouper","La clé suggère ${humus(f)}. Ta saisie est conservée.")
        if (texture(f) != null && f.has("tex") && f["tex"] !in listOf("Indéterminée",texture(f)))
            signal("toucher","Texture à recouper","Compare la dominante au toucher à ta saisie du premier horizon.")
    }
}
