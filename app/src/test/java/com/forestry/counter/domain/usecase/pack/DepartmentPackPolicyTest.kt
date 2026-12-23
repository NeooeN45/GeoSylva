package com.forestry.counter.domain.usecase.pack

import com.forestry.counter.domain.model.pack.*
import org.junit.Assert.*
import org.junit.Test

class DepartmentPackPolicyTest {
    private val publication = GeoPackDescriptor(
        "dept-24", PackLevel.DEPARTEMENTAL, "Dordogne", "24", version = "V2",
        buildDate = "2026-12-17T00:00:00Z", sizeKb = 1, status = PackStatus.UPDATE_PENDING,
        features = PackFeatures(), contentKind = "forestry_layers", territoryId = "department:24",
        checksum = "a".repeat(64), archiveBytes = 820L, signedManifest = SignedPackMetadata("{}", "test", "test"),
        downloadUrl = "https://example.org/pack", forestryLayerCounts = mapOf("cadastre" to 92),
    )
    private val first = publication.copy(version = "V1", buildDate = "2026-12-10T00:00:00Z", checksum = "b".repeat(64))
    private fun state(active: GeoPackDescriptor = first, offer: GeoPackDescriptor = publication) =
        PackManager.PackState(listOf(offer), activePacks = listOf(active), retainedPacks = listOf(active))

    @Test fun ajout_conserve_les_autres_departements_et_regions() {
        val stored = mapOf("region:75" to "Nouvelle-Aquitaine", "department:24" to "Dordogne")
        val after = departmentPreferences(stored, mapOf("33" to "Gironde"), setOf("24"))
        assertEquals(stored + ("department:33" to "Gironde"), after)
        assertEquals(stored, departmentPreferences(after, emptyMap(), setOf("24")))
        assertEquals(mapOf("region:75" to "Nouvelle-Aquitaine"), departmentPreferences(after, emptyMap(), emptySet()))
    }

    @Test fun correspondance_par_numero_et_par_nom() {
        assertTrue(matchesDepartment("24","Dordogne","dorD"))
        assertTrue(matchesDepartment("2A","Corse-du-Sud","2a"))
        assertTrue(matchesDepartment("974","La Réunion","reunion"))
        assertTrue(matchesDepartment("63","Puy-de-Dôme","puy de dome"))
        assertFalse(matchesDepartment("24","Dordogne","33"))
    }
    @Test fun le_volume_exclut_les_versions_deja_actives_et_les_territoires_non_publies() {
        val installed = state(publication)
        assertTrue(installed.pendingDepartments(setOf("24")).isEmpty())
        assertEquals(820L, state().pendingDepartments(setOf("24","33")).sumOf { requireNotNull(it.archiveBytes) })
        assertTrue(state(offer = publication.copy(downloadUrl = null)).pendingDepartments(setOf("24")).isEmpty())
        assertTrue(state(offer = publication.copy(signedManifest = null)).pendingDepartments(setOf("24")).isEmpty())
    }
    @Test fun selection_et_mise_a_jour_refusent_les_regressions() {
        for (offre in listOf(publication.copy(buildDate = first.buildDate), publication.copy(buildDate = "incorrect"),
            publication.copy(forestryLayerCounts = mapOf("cadastre" to 0)), publication.copy(contentKind = "administrative_boundaries"),
            publication.copy(version = first.version, checksum = publication.checksum))) {
            assertTrue(state(offer = offre).pendingDepartments(setOf("24")).isEmpty())
            assertTrue(state(offer = offre).automaticUpdates().isEmpty())
        }
    }

    @Test fun aucune_mise_a_jour_automatique_depuis_le_cache_ou_vers_une_version_plus_ancienne() {
        assertEquals(listOf(publication), state().automaticUpdates())
        assertTrue(state().copy(catalogFromCache = true).automaticUpdates().isEmpty())
        assertTrue(state().copy(catalogError = "hors ligne").automaticUpdates().isEmpty())
        assertTrue(state().copy(activePacks = emptyList()).automaticUpdates().isEmpty())
        assertTrue(state(offer = publication.copy(buildDate = "2026-10-01T00:00:00Z")).automaticUpdates().isEmpty())
        assertTrue(state(offer = publication.copy(version = first.version)).automaticUpdates().isEmpty())
        assertTrue(state(offer = publication.copy(forestryLayerCounts = emptyMap())).automaticUpdates().isEmpty())
        assertTrue(state(offer = publication.copy(territoryId = "department:33")).automaticUpdates().isEmpty())
    }
}
