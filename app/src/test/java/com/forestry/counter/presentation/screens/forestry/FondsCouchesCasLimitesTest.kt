package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.presentation.screens.forestry.cartes.LayerChoices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FondsCouchesCasLimitesTest {
    private val autorisees = setOf("cadastre", "routes", "lieux", "relief", "vegetation")
    private val distants = listOf(FondCarte.SATELLITE, FondCarte.ORTHO)

    @Test fun libreEtRechercheOntDesRaccourcisEtOpacitesDistincts() {
        val libre = ChoixFonds.initial(libre = true)
        val recherche = ChoixFonds.initial(libre = false)
        for (choix in listOf(libre, recherche)) {
            assertEquals(FondCarte.SATELLITE, choix.fond)
            assertEquals(choix.raccourcis.toSet(), choix.couches.visible)
            assertEquals(.90f, choix.couches.alpha("routes"), .0001f)
        }
        assertEquals(listOf("routes", "lieux"), libre.raccourcis)
        assertEquals(.85f, libre.couches.alpha("lieux"), .0001f)
        assertEquals(listOf("cadastre", "routes"), recherche.raccourcis)
        assertEquals(.60f, recherche.couches.alpha("cadastre"), .0001f)
    }

    @Test fun masquerPuisRetablirNePerdAucuneCoucheNiSonOpacite() {
        val choix = ChoixFonds.initial(false).basculer("relief", autorisees)
            .opacite("relief", .62f, autorisees)
        val masque = choix.masquer()
        assertTrue(masque.couches.visible.isEmpty())
        assertEquals(setOf("cadastre", "routes", "relief"), masque.couches.active)
        assertEquals(.62f, masque.couches.alpha("relief"), .0001f)
        assertEquals(choix, masque.masquer())
        assertEquals(3, choix.couches.visible.size)
    }

    @Test fun basculerPendantLeMasquageRetablitLesAutresCouches() {
        val masque = ChoixFonds.initial(true).masquer()
        assertEquals(setOf("routes"), masque.basculer("lieux", autorisees).couches.visible)
        assertEquals(setOf("routes", "lieux", "relief"), masque.basculer("relief", autorisees).couches.visible)
    }

    @Test fun lesRaccourcisNeLimitentPasLaSelectionEtRestentAccessiblesApresDesactivation() {
        val initial = ChoixFonds.initial(false)
        val choix = initial.basculer("relief", autorisees).basculer("vegetation", autorisees)
        assertEquals(setOf("cadastre", "routes", "relief", "vegetation"), choix.couches.visible)
        assertEquals(2, choix.raccourcis.size)
        assertTrue("vegetation" in choix.raccourcis)
        val desactive = choix.basculer("vegetation", autorisees)
        assertTrue("vegetation" in desactive.raccourcis)
        assertFalse("vegetation" in desactive.couches.active)
        val reactive = desactive.basculer("vegetation", autorisees)
        assertEquals(2, reactive.raccourcis.distinct().size)
        assertEquals(2, reactive.raccourcis.size)
        assertEquals(setOf("cadastre", "routes"), initial.couches.active)
    }

    @Test fun valeursNonFiniesSansEffetEtBornesIncluses() {
        val choix = ChoixFonds.initial(false)
        for (valeur in listOf(Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY)) {
            assertEquals(choix, choix.opacite("routes", valeur, autorisees))
        }
        for ((valeur, attendu) in listOf(-1f to .05f, 0f to .05f, .05f to .05f,
            .62f to .62f, 1f to 1f, 1.01f to 1f)) {
            val resultat = choix.opacite("routes", valeur, autorisees)
            assertEquals(attendu, resultat.couches.alpha("routes"), .0001f)
            assertEquals(.60f, resultat.couches.alpha("cadastre"), .0001f)
        }
        assertEquals(.90f, choix.couches.alpha("routes"), .0001f)
    }

    @Test fun uneCleInconnueOuInterditeNeRetablitPasLesCouchesMasquees() {
        val masque = ChoixFonds.initial(true).masquer()
        val droits = autorisees + setOf("inconnue", "", "ROUTES")
        for (cle in listOf("onf_parcels", "inconnue", "", "ROUTES")) {
            assertEquals(masque, masque.basculer(cle, droits))
            assertEquals(masque, masque.opacite(cle, .31f, droits))
        }
    }

    @Test fun retraitDuDroitOnfPurgeSelectionRaccourcisEtOpaciteMemeSousMasquage() {
        val cle = "onf_parcels"
        val onf = autorisees + cle
        val choix = ChoixFonds.initial(true).basculer(cle, onf).opacite(cle, .41f, onf)
        assertTrue(cle in choix.couches.visible)
        assertTrue(cle in choix.raccourcis)
        assertEquals(.41f, choix.couches.alpha(cle), .0001f)
        val restreint = choix.masquer().filtrer(autorisees)
        assertTrue(restreint.couches.visible.isEmpty())
        assertEquals(setOf("routes", "lieux"), restreint.couches.active)
        assertFalse(cle in restreint.raccourcis)
        assertFalse(cle in restreint.couches.opacities)
        assertFalse(cle in restreint.masquer().filtrer(onf).couches.visible)
    }

    @Test fun unAncienSignetNePeutPasReintroduireUneCleHorsCatalogue() {
        val anciennes = setOf("routes", "ancienne_couche")
        val choix = ChoixFonds.initial(true).copy(
            couches = LayerChoices(active = anciennes, opacities = anciennes.associateWith { .37f }),
            raccourcis = anciennes.toList(),
        )
        val filtre = choix.filtrer(anciennes)
        assertEquals(setOf("routes"), filtre.couches.visible)
        assertEquals(mapOf("routes" to .37f), filtre.couches.opacities)
        assertEquals(listOf("routes"), filtre.raccourcis)
        assertEquals(filtre, filtre.filtrer(anciennes))
    }

    @Test fun retraitDuPackVideTouteLaSelectionSansModifierLeFondChoisi() {
        val choix = ChoixFonds.initial(false).copy(fond = FondCarte.ORTHO)
        val sansPack = choix.filtrer(emptySet())
        assertEquals(FondCarte.ORTHO, sansPack.fond)
        assertTrue(sansPack.couches.active.isEmpty())
        assertTrue(sansPack.couches.opacities.isEmpty())
        assertTrue(sansPack.raccourcis.isEmpty())
    }

    @Test fun perteDeConnexionSansIncidentRetrouveLeFondDemandeAuRetourDuReseau() {
        for (fond in distants) {
            val etat = EtatFond().choisir(fond)
            assertEquals(FondCarte.TERRAIN, etat.affiche(false, true))
            assertEquals(FondCarte.NEUTRE, etat.affiche(false, false))
            assertEquals(fond, etat.affiche(true, false))
            assertEquals(fond, etat.affiche(true, true))
            assertFalse(etat.echec)
        }
    }

    @Test fun echecDistantNeBouclePasEtAttendUnNouvelEssaiExplicite() {
        for (fond in distants) {
            val panne = EtatFond().choisir(fond).echouer(fond)
            assertTrue(panne.echec)
            assertEquals(fond, panne.demande)
            assertEquals(panne, panne.echouer(fond))
            assertEquals(FondCarte.TERRAIN, panne.affiche(true, true))
            assertEquals(FondCarte.NEUTRE, panne.affiche(true, false))
            assertEquals(FondCarte.NEUTRE, panne.affiche(false, false))
            assertEquals(FondCarte.TERRAIN, panne.affiche(true, true))
            val nouvelEssai = panne.choisir(fond)
            assertFalse(nouvelEssai.echec)
            assertEquals(fond, nouvelEssai.affiche(true, true))
        }
    }

    @Test fun erreurTardiveDuneSourcePrecedenteNeMasquePasLeNouveauFond() {
        for (fond in distants) {
            val autre = distants.single { it != fond }
            val nouveau = EtatFond().choisir(fond).echouer(fond).choisir(autre)
            assertEquals(nouveau, nouveau.echouer(fond))
            assertFalse(nouveau.echec)
            assertEquals(autre, nouveau.affiche(true, true))
        }
    }

    @Test fun choixLocalPendantUnePanneRespecteAuRetourDuReseau() {
        val panne = EtatFond().choisir(FondCarte.ORTHO).echouer(FondCarte.ORTHO)
        for (local in listOf(FondCarte.NEUTRE, FondCarte.TERRAIN)) {
            val manuel = panne.choisir(local)
            assertEquals(manuel, manuel.echouer(local))
            assertEquals(manuel, manuel.echouer(FondCarte.ORTHO))
            for (connexion in listOf(false, true)) {
                assertEquals(local, manuel.affiche(connexion, true))
                assertEquals(FondCarte.NEUTRE, manuel.affiche(connexion, false))
            }
        }
    }
}
