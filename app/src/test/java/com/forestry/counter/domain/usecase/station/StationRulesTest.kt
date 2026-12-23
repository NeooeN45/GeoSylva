package com.forestry.counter.domain.usecase.station

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private typealias ReleveTemoin = Map<String, String>

/**
 * Cas indépendants du formulaire stationnel V2.
 * Humus aérés, clé CNPF IFC d'après Jabiol et coll., p. 28-29.
 * IGN IMOT 2024, PENT2, EXPO, CAI40, PCALC, POX et PGLEY.
 * CNPF, Forêt-entreprise 228, mai 2016, p. 28.
 *
 * Les rappels et calculs continus sont des adaptations du formulaire.
 * Ils ne valident ni une unité de station ni un export au format IFN.
 */
class StationRulesTest {
    private val regles = StationRules
    private val lit = mapOf(
        "aere" to "Oui", "ol" to "Oui", "of" to "Absent",
        "oh" to "Absent", "structure" to "Grumeleux", "oln" to "Continu"
    )
    private val continu = lit - "oln" + ("of" to "Continu")
    private val moder = continu + mapOf(
        "oh" to "Présent", "structure" to "Non grumeleux", "transition" to "Graduelle"
    )
    private val limon = mapOf("grains" to "Non", "doux" to "Oui", "colle" to "Non")
    private val profil = mapOf("fin" to "18", "fin2" to "45", "eg" to "10", "eg2" to "30")
    private val site = mapOf("homogene" to "Oui")

    private fun valide(section: String, champs: ReleveTemoin) {
        assertNull("$section $champs", regles.erreur(champs, section))
    }

    private fun invalide(section: String, champs: ReleveTemoin) {
        assertFalse("$section $champs", regles.erreur(champs, section).isNullOrBlank())
    }

    private fun alerte(section: String, champs: ReleveTemoin, voie: Double? = null) =
        regles.controles(champs, voie).any { it.section == section }

    private fun mesure(attendue: Double, resultat: Double?) {
        assertEquals(attendue, requireNotNull(resultat), 1e-8)
    }

    @Test
    fun `une fiche vide ne fournit aucune mesure ou détermination`() {
        val vide = emptyMap<String, String>()
        assertNull(regles.humus(vide))
        assertNull(regles.texture(vide))
        assertNull(regles.grossiers40(vide))
        assertNull(regles.azimut(vide))
        for (section in listOf("site", "relief", "sol", "eau", "flore")) valide(section, vide)
    }

    @Test
    fun `les huit formes ont chacune un cas de référence sur humus aéré`() {
        val cas = mapOf(
            "Dysmull" to continu,
            "Hémimoder" to continu + ("structure" to "Non grumeleux"),
            "Oligomull" to continu + ("of" to "Sporadique"),
            "Mésomull" to lit + ("olv" to "Sporadique"),
            "Eumull" to lit + mapOf("olv" to "Absent", "oln" to "Sporadique", "grumeaux" to "Nets et stables"),
            "Eumoder" to moder + ("epoh" to "7"),
            "Dysmoder" to moder + ("epoh" to "14"),
            "Mor" to moder + mapOf("transition" to "Brutale", "structure" to "Absent", "epoh" to "12")
        )
        for ((forme, f) in cas) {
            assertEquals(forme, forme, regles.humus(f))
            for (cle in listOf("aere", "ol", "oh", "of", "structure")) {
                assertNull("$forme sans $cle", regles.humus(f - cle))
                assertNull("$forme avec doute sur $cle", regles.humus(f + (cle to "Doute")))
            }
            assertNull(forme, regles.humus(f + ("aere" to "Non")))
            assertNull(forme, regles.humus(f + ("ol" to "Non")))
        }
    }

    @Test
    fun `la transition graduelle laisse la borne commune de dix millimètres ouverte`() {
        assertEquals("Eumoder", regles.humus(moder + ("epoh" to "9,9")))
        assertEquals("Dysmoder", regles.humus(moder + ("epoh" to "10.1")))
        for (valeur in listOf("10", "10.0", "10,00")) {
            val f = moder + ("epoh" to valeur)
            valide("sol", f)
            assertNull(valeur, regles.humus(f))
            assertTrue(valeur, alerte("humus", f))
        }
    }

    @Test
    fun `le contact brutal admet dix millimètres pour le mor`() {
        for (structure in listOf("Non grumeleux", "Absent")) {
            val f = moder + mapOf("structure" to structure, "transition" to "Brutale")
            assertNull(regles.humus(f + ("epoh" to "9,9")))
            assertEquals("Mor", regles.humus(f + ("epoh" to "10")))
        }
    }

    @Test
    fun `aucun moder sans contact et horizons cohérents`() {
        val fiche = moder + ("epoh" to "14")
        for ((cle, valeur) in listOf(
            "of" to "Absent", "structure" to "Grumeleux", "structure" to "Absent",
            "structure" to "Incertain", "transition" to "Doute", "transition" to ""
        )) assertNull("$cle $valeur", regles.humus(fiche + (cle to valeur)))
        assertTrue(alerte("humus", fiche + ("of" to "Absent")))
        assertTrue(alerte("humus", fiche + ("structure" to "Absent")))
        assertTrue(alerte("humus", fiche + ("aere" to "Non")))
    }

    @Test
    fun `épaisseur manquante ou erronée ne produit pas de piste`() {
        assertNull(regles.humus(moder))
        for (x in listOf("0", "-2", "1e2", "NaN", "Infinity", "1,5.0")) {
            val f = moder + ("epoh" to x)
            assertNull(x, regles.humus(f))
            invalide("sol", f)
        }
    }

    @Test
    fun `les litières anciennes et les agrégats distinguent les mulls sans OF`() {
        assertEquals("Oligomull", regles.humus(lit + ("olv" to "Épais et continu")))
        val recente = lit + ("olv" to "Absent")
        val fins = recente + ("grumeaux" to "Fins")
        assertEquals("Mésomull", regles.humus(fins))
        assertNull(regles.humus(fins + ("oln" to "Sporadique")))
        assertNull(regles.humus(fins + ("oln" to "Doute")))
        assertNull(regles.humus(recente + ("grumeaux" to "Nets et stables")))
        assertNull(regles.humus(continu + mapOf("of" to "Sporadique", "structure" to "Non grumeleux")))
    }

    @Test
    fun `une détermination manuelle divergente appelle une vérification`() {
        val f = (continu + limon + mapOf("fin" to "20", "forme" to "Mor", "tex" to "Sableuse")).toMutableMap()
        val original = f.toMap()
        valide("sol", f)
        assertTrue(alerte("humus", f))
        assertTrue(alerte("toucher", f))
        assertEquals(original, f)
        val concordant = f + mapOf("forme" to "Dysmull", "tex" to "Limoneuse")
        assertFalse(alerte("humus", concordant))
        assertFalse(alerte("toucher", concordant))
    }

    @Test
    fun `le toucher exige une seule signature positive et deux négatives`() {
        val reponses = listOf("Oui", "Non", "Doute", "")
        val reference = mapOf("Oui/Non/Non" to "Sableuse", "Non/Oui/Non" to "Limoneuse", "Non/Non/Oui" to "Argileuse")
        for (g in reponses) for (d in reponses) for (c in reponses) {
            val f = mapOf("grains" to g, "doux" to d, "colle" to c)
            assertEquals(f.toString(), reference["$g/$d/$c"], regles.texture(f))
        }
    }

    @Test
    fun `une texture exige de la terre fine et un horizon décrit`() {
        for (condition in listOf(mapOf("fin" to "0"), mapOf("fin" to "12", "eg" to "100"))) {
            assertNull(regles.texture(limon + condition))
            invalide("sol", condition + ("tex" to "Limoneuse"))
        }
        invalide("sol", mapOf("tex" to "Limoneuse"))
        invalide("sol", profil + mapOf("eg2" to "100", "tex2" to "Argileuse"))
    }

    @Test
    fun `les deux horizons sont pondérés sur leurs seuls centimètres utiles`() {
        // 1,8 cm équivalents entre 0 et 18, puis 6,6 cm équivalents entre 18 et 40.
        mesure(21.0, regles.grossiers40(profil))
        mesure(21.0, regles.grossiers40(profil + ("fin2" to "40")))
        mesure(20.0, regles.grossiers40(profil + ("fin" to "20")))
        mesure(20.75, regles.grossiers40(profil + ("fin" to "18,5")))
        mesure(10.0, regles.grossiers40(profil + ("fin" to "40")))
        mesure(17.5, regles.grossiers40(mapOf("fin" to "80", "eg" to "17,5")))
    }

    @Test
    fun `une teneur homogène ne dépend pas de la position de la césure`() {
        for (z in 1..39) for (taux in listOf("0", "2.5", "50", "100")) {
            val f = profil + mapOf("fin" to z.toString(), "eg" to taux, "eg2" to taux)
            mesure(taux.toDouble(), regles.grossiers40(f))
        }
    }

    @Test
    fun `aucune extrapolation sous la profondeur sondée ou en l'absence de teneur`() {
        for (f in listOf(
            profil - "eg", profil - "eg2", profil - "fin", profil + ("fin2" to "39,99"),
            profil + ("fin2" to "18"), profil + ("fin" to "0"), profil + ("eg" to "101"),
            profil + ("eg2" to "-1"), profil + ("eg" to "NaN"), profil + ("eg2" to "1e1"),
            mapOf("fin" to "39,9", "eg" to "90"), mapOf("fin" to "40", "eg" to "")
        )) assertNull(f.toString(), regles.grossiers40(f))
    }

    @Test
    fun `les bornes des horizons sont cumulées et strictement ordonnées`() {
        valide("sol", profil)
        valide("sol", profil + ("fin2" to "18,1"))
        for (z in listOf("17", "18", "18,0", "0", "-2")) invalide("sol", profil + ("fin2" to z))
        invalide("sol", profil - "fin")
        invalide("sol", profil - "fin2")
        invalide("sol", mapOf("fin" to "15", "tex2" to "Sableuse"))
    }

    @Test
    fun `chaque proportion s'écrit de zéro à cent inclus`() {
        for (cle in listOf("eg", "eg2", "taux")) {
            val section = if (cle == "taux") "flore" else "sol"
            for (p in listOf("0", "0,1", "98.7", "100")) valide(section, profil + (cle to p))
            for (p in listOf("-0,1", "100.01", "99 %", "NaN", "1e1")) invalide(section, profil + (cle to p))
        }
    }

    @Test
    fun `une pente nulle se distingue d'un azimut nul et d'une pente inconnue`() {
        val nord = mapOf("az" to "0", "unite" to "°")
        valide("relief", mapOf("pente" to "0", "alt" to "-12"))
        invalide("relief", nord + ("pente" to "0"))
        valide("relief", nord + ("pente" to "0,1"))
        mesure(0.0, regles.azimut(nord))
        assertTrue(alerte("relief", nord))
        assertTrue(alerte("relief", mapOf("pente" to "0", "topo" to "Mi-versant")))
    }

    @Test
    fun `le rappel de visée débute à cinq pour cent sans interdire les fortes pentes`() {
        assertFalse(alerte("relief", mapOf("pente" to "4,99")))
        assertTrue(alerte("relief", mapOf("pente" to "5")))
        val visee = mapOf("az" to "344", "unite" to "°")
        assertFalse(alerte("relief", visee + ("pente" to "5,01")))
        valide("relief", visee + ("pente" to "4,99"))
        valide("relief", visee + ("pente" to "132"))
        invalide("relief", visee + ("pente" to "-1"))
    }

    @Test
    fun `la conversion grades degrés préserve le nord et les axes`() {
        for ((gon, degres) in listOf("0" to 0.0, "50,5" to 45.45, "100" to 90.0, "200" to 180.0, "300" to 270.0)) {
            mesure(degres, regles.azimut(mapOf("unite" to "gon", "az" to gon)))
            mesure(degres, regles.azimut(mapOf("unite" to "°", "az" to degres.toString())))
        }
    }

    @Test
    fun `les périodes angulaires sont des bornes exclues selon l'unité de visée`() {
        val f = mapOf("pente" to "8", "az" to "360")
        invalide("relief", mapOf("pente" to "8", "az" to "12"))
        invalide("relief", f + ("unite" to "°"))
        valide("relief", f + ("unite" to "gon"))
        for ((unite, borne) in mapOf("°" to 360, "gon" to 400)) {
            val visée = f + ("unite" to unite)
            invalide("relief", visée + ("az" to "-1"))
            invalide("relief", visée + ("az" to borne.toString()))
            valide("relief", visée + ("az" to (borne - 0.01).toString()))
        }
    }

    @Test
    fun `un chemin mesuré prévaut sur la carte de part et d'autre du recul de vingt mètres`() {
        assertFalse(alerte("site", site))
        assertTrue(alerte("site", site, 7.6))
        assertFalse(alerte("site", site, 20.0))
        assertTrue(alerte("site", site + ("chemin" to "0"), 94.2))
        assertFalse(alerte("site", site + ("chemin" to "20"), 7.6))
        assertTrue(alerte("site", site + ("lisiere" to "19,99")))
        assertFalse(alerte("site", site + ("lisiere" to "20")))
        invalide("site", site + ("chemin" to "-1"))
        invalide("site", site + ("surface" to "0"))
        valide("site", site + mapOf("surface" to "400", "chemin" to "0"))
    }

    @Test
    fun `la période floristique et les perturbations sont des avertissements`() {
        for (date in listOf("2026-03-31", "2026-10-01")) {
            val visite = site + ("date" to date)
            valide("site", visite)
            assertTrue(alerte("flore", visite))
        }
        for (date in listOf("2026-04-01", "2026-09-30")) assertFalse(alerte("flore", site + ("date" to date)))
        for (v in listOf("Non", "Doute")) assertTrue(alerte("site", site + ("homogene" to v)))
        assertTrue(alerte("site", site + ("perturbe" to "Oui")))
    }

    @Test
    fun `la profondeur de première apparition est requise lorsque les traces sont observées`() {
        for ((etat, cote) in listOf("rouille" to "pox", "gley" to "pg")) {
            val observe = profil + (etat to "Observé")
            invalide("eau", observe)
            valide("eau", observe + (cote to "0"))
            valide("eau", observe + (cote to "45"))
            invalide("eau", observe + (cote to "45,1"))
            for (v in listOf("Non vu", "Non examiné", "Incertain")) valide("eau", profil + (etat to v))
        }
    }

    @Test
    fun `la correction du sondage recontrôle aussi les analyses et l'eau déjà saisies`() {
        val analyse = mapOf("ph" to "5,2", "protocole" to "pH eau", "zph" to "45")
        val cas = listOf(
            mapOf("rouille" to "Observé", "pox" to "45"), mapOf("gley" to "Observé", "pg" to "45"),
            mapOf("nappe" to "45"), analyse, mapOf("hcl" to "Négative", "zcal" to "45")
        )
        for (serie in cas) {
            valide("sol", profil + serie)
            invalide("sol", profil + serie + ("fin2" to "44,9"))
        }
        invalide("eau", profil + mapOf("rouille" to "Observé", "pox" to "60"))
        invalide("eau", profil + ("nappe" to "-1"))
    }

    @Test
    fun `un drainage apparemment bon avec traces demande de vérifier sans bloquer`() {
        for (indice in listOf(
            mapOf("nappe" to "0"), mapOf("rouille" to "Observé", "pox" to "32"),
            mapOf("gley" to "Observé", "pg" to "40")
        )) {
            val f = profil + indice
            for (drainage in listOf("Bon", "Rapide")) {
                val fiche = f + ("drainage" to drainage)
                valide("eau", fiche)
                assertTrue(alerte("eau", fiche))
            }
            assertFalse(alerte("eau", f + ("drainage" to "Imparfait")))
        }
        assertFalse(alerte("eau", profil + mapOf("rouille" to "Non vu", "drainage" to "Bon")))
    }

    @Test
    fun `le pH est localisé et sa méthode reste indispensable`() {
        val f = profil + mapOf("protocole" to "pH eau", "zph" to "0", "ph" to "5,5")
        for (x in listOf("0", "5.5", "5,5", "14")) valide("sol", f + ("ph" to x))
        for (x in listOf("-0,1", "14.1", "NaN", "5,5,0")) invalide("sol", f + ("ph" to x))
        for (cle in listOf("protocole", "zph", "ph")) invalide("sol", f - cle)
    }

    @Test
    fun `la réaction HCl est documentée indépendamment du pH`() {
        for (reaction in listOf("Positive", "Négative")) {
            val f = profil + ("hcl" to reaction)
            invalide("sol", f)
            valide("sol", f + ("zcal" to "0"))
            invalide("sol", f + ("zcal" to "46"))
        }
        for (etat in listOf("Non réalisé", "Incertain")) {
            valide("sol", profil + ("hcl" to etat))
            invalide("sol", profil + mapOf("hcl" to etat, "zcal" to "12"))
        }
    }
}
