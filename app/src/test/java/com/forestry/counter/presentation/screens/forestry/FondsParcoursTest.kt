package com.forestry.counter.presentation.screens.forestry

import androidx.compose.ui.unit.dp
import com.forestry.counter.data.packs.*
import com.forestry.counter.domain.calculation.cartography.CartographicCoordinate
import com.forestry.counter.domain.location.MapSourcePolicy
import com.forestry.counter.domain.location.ParcelBounds
import com.forestry.counter.domain.model.pack.*
import org.junit.Assert.*
import org.junit.Test

class FondsParcoursTest {
    private val zone = ParcelBounds(.8,45.22,.81,45.23)
    private val pack = GeoPackDescriptor("fr-department-24",PackLevel.DEPARTEMENTAL,"Dordogne","24",
        version = "24.1",buildDate = "2026-12",sizeKb = 1,status = PackStatus.INSTALLED,
        features = PackFeatures(),forestryLayerCounts = atlasKeys.associateWith { 1 })

    @Test fun laRotationNeTransmetRienAUneNouvelleSessionNiApresUnRetourAuMenu() {
        val memoire = RotationFonds()
        val dossier = SessionFonds(false).apply { choisir(FondCarte.TERRAIN) }
        fun tourner() = memoire.quitter(true) { RepriseFonds(5,dossier,3,cible = "p") }
        tourner()
        assertNull(memoire.reprendre(6,false,3))
        tourner()
        assertNull(memoire.reprendre(5,true,3))
        tourner()
        assertNull(memoire.reprendre(5,false,4))
        tourner()
        val retour = requireNotNull(memoire.reprendre(5,false,3))
        assertEquals(FondCarte.TERRAIN,retour.fonds.choix.fond)
        assertEquals("p",retour.cible)
        assertNull(memoire.reprendre(5,false,3))
        tourner()
        memoire.quitter(false) { error("Un retour ordinaire doit oublier le dossier") }
        assertNull(memoire.reprendre(5,false,3))
    }

    @Test fun seulLeRetourExpliciteFermeLaCarteDansLaMemeEntreeDeNavigation() {
        val entree = RotationFonds()
        assertNull(entree.mode)
        entree.changerMode(CarteMode.RECHERCHE)
        val dossier = SessionFonds(false).apply { choisir(FondCarte.TERRAIN) }
        entree.quitter(true) { RepriseFonds(5,dossier,3,cible = "p") }
        assertEquals(CarteMode.RECHERCHE,entree.mode)
        assertSame(dossier,entree.reprendre(5,false,3)?.fonds)
        entree.quitter(true) { RepriseFonds(5,dossier,3,cible = "p") }
        entree.changerMode(null)
        assertNull(entree.mode)
        assertNull(entree.reprendre(5,false,3))
        entree.changerMode(CarteMode.LIBRE)
        assertNull(RotationFonds().mode)
    }

    @Test fun leRepereNeSurvitPasAuRemplacementDuPack() {
        val lieu = LieuDuPack("id","Bois",com.mapbox.geojson.Point.fromLngLat(.8,45.2))
        val repere = LieuSurCarte(lieu,pack.id,pack.version,"a")
        val origine = pack.copy(checksum = "a")
        assertSame(lieu,repere.retrouver(origine))
        assertNull(repere.retrouver(null))
        assertNull(repere.retrouver(origine.copy(version = "24.2")))
        assertNull(repere.retrouver(origine.copy(id = "fr-department-33")))
        assertNull(repere.retrouver(origine.copy(checksum = "b")))
        assertNull(repere.copy(empreinte = null).retrouver(pack))
    }

    @Test fun paysageConserveLeCadrageEtLesAttributionsAuDessusDuPied() {
        assertFalse(panneauLateral(540.dp,360.dp,false))
        assertTrue(panneauLateral(800.dp,400.dp,false))
        assertFalse(panneauLateral(800.dp,400.dp,true))
        val lateral = requireNotNull(cadrageFonds(zone,800.dp,400.dp,104.dp,380.dp,384.dp,20.dp,2f))
        assertEquals(92.0,lateral.paddingBottomPx,0.0)
        assertEquals(920.0,lateral.paddingRightPx,0.0)
        val bas = requireNotNull(cadrageFonds(zone,540.dp,360.dp,104.dp,315.dp,0.dp,20.dp,1f))
        assertEquals(196.0,bas.paddingBottomPx,0.0)
        assertEquals(76.0,bas.paddingRightPx,0.0)
        assertNull(cadrageFonds(zone,320.dp,114.dp,104.dp,315.dp,0.dp,20.dp,1f))
        assertEquals(.8,bas.coordinates[0].longitude,0.0)
        assertEquals(45.23,bas.coordinates[1].latitude,0.0)
    }

    @Test fun unLieuEnLigneNestPasAttribueAuPackInstalle() {
        assertEquals("Paris",lieuCarte(null,"Paris","Dordogne",CouvertureDuPack.COMPLETE))
        assertEquals("Lanmary · Dordogne",lieuCarte("Lanmary",null,"Dordogne",null))
        assertEquals("Explorer un lieu",lieuCarte(null,null,"Dordogne",CouvertureDuPack.HORS_ZONE))
        assertEquals("Dordogne",lieuCarte(null,null,"Dordogne",CouvertureDuPack.PARTIELLE))
    }

    @Test fun oeilDisponibleApresVidageDuCacheSousMasquage() {
        val s = SessionFonds(true)
        val carte = DonneesFonds(s,pack,false,true,CacheFonds())
        assertFalse(carte.afficherOeil)
        s.choix = s.choix.masquer()
        assertTrue(carte.afficherOeil)
        carte.donnees.vider()
        assertTrue(carte.afficherOeil)
        assertTrue(carte.visibles.isEmpty())
        assertFalse(DonneesFonds(s,null,false,true,CacheFonds()).afficherOeil)
    }

    @Test fun signetDesTuilesLocalesEtEchecSansRequeteDistante() {
        val s = SessionFonds(true)
        s.historique = true
        s.signet = s.choix.pourSignet()
        s.choisir(FondCarte.ORTHO)
        s.rappeler(atlasKeys)
        assertTrue(s.historique)
        s.echecLocal()
        assertFalse(s.historique)
        assertEquals(FondCarte.NEUTRE,s.etat.affiche(true,true))
        s.choisir(FondCarte.SATELLITE)
        s.echecLocal()
        assertEquals(FondCarte.SATELLITE,s.etat.affiche(true,true))
    }

    @Test fun repereVisibleEntreBandeauEtEchelleSurPetiteCarteEtEnPaysage() {
        for ((largeur,hauteur,pied) in listOf(Triple(411,915,446),Triple(360,650,415),Triple(860,390,24))) {
            val volet = if (largeur > hauteur) 390 else 0
            val marges = margesRepere(largeur.dp,hauteur.dp,24.dp,pied.dp,volet.dp,2f)
            val x = largeur / 2.0 - marges.right / 4.0
            val y = hauteur / 2.0 + (marges.top - marges.bottom) / 4.0
            assertTrue(x in 80.0..(largeur-volet-50.0))
            assertTrue(y in 138.0..(hauteur-pied-54.0))
        }
    }

    @Test fun titreDuToponymeConserveLesNomsPropresEtLaSource() {
        assertEquals("Forêt domaniale de Lanmary","FORÊT DOMANIALE DE LANMARY".titreDuLieu())
        assertEquals("Château de Lanmary","CHATEAU DE LANMARY".titreDuLieu())
        assertEquals("Forêt de Lanmary","FORET DE LANMARY".titreDuLieu())
        assertEquals("Bois de l’Orme","BOIS DE L’ORME".titreDuLieu())
        assertEquals("Les Clauds","LES CLAUDS".titreDuLieu())
        assertEquals("Dordogne",DonneesFonds(SessionFonds(true),
            pack.copy(name = "Cartographie forestière — Dordogne"),false,true,CacheFonds()).departement)
    }

    @Test fun rappelLocalDeRechercheNeContacteAucunFondDistantMemeSiLesTuilesManquent() {
        val s = SessionFonds(false)
        val carte = DonneesFonds(s,pack,false,true,CacheFonds())
        s.historique = true
        s.signet = s.choix.pourSignet()
        s.choisir(FondCarte.SATELLITE)
        s.rappeler(atlasKeys)
        assertEquals("Fond local",carte.titreFond)
        assertFalse(carte.fond.distant)
        for (nuit in listOf(false,true)) {
            val attente = carte.style(nuit)
            assertEquals("recherche-contours",attente.id)
            assertNull(attente.demSourceUrl)
            val surDisque = carte.style(nuit,"{}")
            assertEquals(MapSourcePolicy.LOCAL_LAYER_KEY,surDisque.id)
            assertNull(surDisque.demSourceUrl)
        }
        s.echecLocal()
        assertEquals("Contours",carte.titreFond)
    }

    @Test fun unDeplacementMemeMinimeRequalifieLaCouvertureAuBordDuDepartement() {
        val cache = CacheFonds()
        val ancienne = ParcelBounds(.7984,45.2184,.8216,45.2416)
        val deplacee = ParcelBounds(.7994,45.2184,.8226,45.2416)
        val vue = ParcelBounds(.801,45.22,.821,45.24)
        cache.fenetre = ancienne
        for (c in listOf(CouvertureDuPack.HORS_ZONE,CouvertureDuPack.PARTIELLE,null)) {
            cache.couverture = c
            assertNull(cache.reutilisable(deplacee,vue))
        }
        cache.couverture = CouvertureDuPack.COMPLETE
        assertEquals(ancienne,cache.reutilisable(deplacee,vue))
        assertNull(cache.reutilisable(deplacee,ParcelBounds(.80,45.22,.822,45.24)))
    }

    @Test fun uneMesureFournitUneCibleAuDossierSansContour() {
        assertNull(limitesDuTrace(emptyList()))
        val points = listOf(CartographicCoordinate(45.2,.8),CartographicCoordinate(45.25,.84))
        val limite = requireNotNull(limitesDuTrace(points))
        assertTrue(limite.west < .8 && limite.east > .84 && limite.south < 45.2 && limite.north > 45.25)
        val point = requireNotNull(limitesDuTrace(points.take(1)))
        assertTrue(point.west < point.east && point.south < point.north)
    }

    @Test fun laLectureDuProfilNautoriseRienEtSeulUnRetraitConfirmePurgeLeSignet() {
        val s = SessionFonds(false)
        val cle = "onf_parcels"
        s.choix = s.choix.basculer(cle,atlasKeys)
        s.signet = s.choix.pourSignet()
        s.verifierProfil(null)
        assertFalse(cle in DonneesFonds(s,pack,false,true,CacheFonds()).choix.couches.active)
        s.verifierProfil(true)
        assertTrue(cle in DonneesFonds(s,pack,true,true,CacheFonds()).choix.couches.active)
        assertTrue(cle in requireNotNull(s.signet).couches.active)
        s.verifierProfil(false)
        assertFalse(cle in requireNotNull(s.signet).couches.active)
        assertFalse(cle in s.choix.couches.active)
    }
}
