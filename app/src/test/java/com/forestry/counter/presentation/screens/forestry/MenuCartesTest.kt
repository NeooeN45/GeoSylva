package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.data.packs.atlasParcel
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.model.pack.*
import com.forestry.counter.presentation.screens.forestry.cartes.*
import org.junit.Assert.*
import org.junit.Test

class MenuCartesTest {
    private val forme = ParcelGeometry.fromWkt("POLYGON ((0.821 45.242, 0.822 45.242, 0.822 45.243, 0.821 45.242))")
    private fun cible(id: String) = AtlasTarget("onf_parcels", atlasParcel(forme, "23", id), "Forêt $id")

    @Test fun deuxNumerosIdentiquesReprennentLeBonDossierEtLeBonCadrage() {
        val a = cible("A")
        val b = cible("B")
        val liste = AtlasCatalog(targets = listOf(a,b))
        assertEquals(b, liste.apercuMenu("B")?.parcelle)
        assertTrue(liste.apercuMenu("B")?.consultee == true)
        val atlas = AtlasState(liste, null, false, false, b)
        assertSame(b, atlas.initial)
        assertSame(b, atlas.selected)
        assertEquals(b.item.bounds, atlas.focusBounds)
        assertSame(a, AtlasState(liste, null, false, false).initial)
    }

    @Test fun parcelleAbsenteNeDevientJamaisUneFausseReprise() {
        val liste = AtlasCatalog(targets = listOf(cible("A")))
        assertNull(AtlasCatalog().apercuMenu("B"))
        assertFalse(requireNotNull(liste.apercuMenu("B")).consultee)
        assertFalse(requireNotNull(liste.apercuMenu(null)).consultee)
        val demande = OuvertureParcelle("B", 2L, 3L)
        assertNull(demande.resoudre(liste.targets, 2L, 3L))
        val ajour = listOf(cible("B"))
        assertNull(demande.resoudre(ajour, 3L, 3L))
        assertNull(demande.resoudre(ajour, 2L, 4L))
        assertSame(ajour.single(), demande.resoudre(ajour, 2L, 3L))
    }

    @Test fun quitterLeMenuReinitialiseLesRaccourcisSansChangerLesTroisModes() {
        val nav = RotationFonds()
        nav.ouvrirParcelle(OuvertureParcelle("B", 5L, 3L))
        assertEquals(CarteMode.MAPS, nav.mode)
        assertEquals("B", nav.ouverture?.id)
        nav.suivreParcelle(OuvertureParcelle("C", 5L, 3L))
        assertEquals("C", nav.ouverture?.id)
        nav.changerMode(null)
        nav.suivreParcelle(OuvertureParcelle("C", 5L, 3L))
        assertNull(nav.ouverture)
        nav.localiser()
        assertTrue(nav.choisirZone)
        assertEquals(CarteMode.RECHERCHE, nav.mode)
        nav.changerMode(null)
        nav.changerMode(CarteMode.RECHERCHE)
        assertFalse(nav.choisirZone)
    }

    @Test fun seulsLesDepartementsActifsSignesSontComptesUneFois() {
        fun pack(code: String) = GeoPackDescriptor("fr.$code", PackLevel.DEPARTEMENTAL,"Nom $code",code,
            version = "1",buildDate = "2026-12",sizeKb = 1,status = PackStatus.INSTALLED,
            features = PackFeatures(), territoryId = "department:$code", contentKind = "forestry_layers",
            signedManifest = SignedPackMetadata("manifest","signature","cle"))
        val actif = pack("24")
        assertEquals(listOf("Nom 24","Nom 33"), departementsMenu(listOf(
            actif, actif.copy(contentKind = "administrative_boundaries"), pack("33"),
            pack("16").copy(signedManifest = null), pack("19").copy(territoryId = "region:19"))))
        assertTrue(departementsMenu(emptyList()).isEmpty())
    }

    @Test fun unePhotoLocaleNePeutPasServirDeFondAUneAutreZone() {
        val pres = cadrageMenu(cible("A").item, 380, 240)
        assertTrue(pres.couvert)
        val loin = ParcelGeometry.fromWkt("POLYGON ((2 44, 2.01 44, 2.01 44.01, 2 44))")
        assertFalse(cadrageMenu(atlasParcel(loin,"23","D"),380,240).couvert)
        assertFalse(cadrageMenu(cible("A").item, 5000, 40).couvert)
    }
}
