package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.R
import com.forestry.counter.data.packs.AdministrativeTerritoryCoverage
import com.forestry.counter.domain.model.Foret
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ForestListTest {
    private val asset = listOf("src/main/assets", "app/src/main/assets").map {
        File(it, AdministrativeTerritoryCoverage.ASSET_PATH)
    }.first(File::isFile)
    private val names = asset.inputStream().use(AdministrativeTerritoryCoverage::departmentNames)
    private val index = ForestDepartments(names)

    private fun dossier(id: String, department: String?) = Foret(
        id, id, "", null, null, null, null, null, null, department, null, source = "manual",
    )

    @Test fun les_101_noms_et_codes_du_referentiel_sont_reconnus() {
        assertEquals(101, names.size)
        names.forEach { (code, name) ->
            assertEquals(code, index.resolve(code)?.code)
            assertEquals(code, index.resolve(name)?.code)
            assertEquals(code, index.resolve("$name · $code")?.code)
        }
        assertEquals("01", index.resolve("1")?.code)
        assertEquals("2A", index.resolve("2a")?.code)
        assertEquals("2B", index.resolve("haute corse")?.code)
        assertEquals("971", index.resolve("Guadeloupe (971)")?.code)
        assertEquals("976", index.resolve("department:976")?.code)
        assertEquals("35", index.resolve("35 - ille et vilaine")?.code)
        assertEquals("24", index.resolve("  DORDOGNE  ")?.code)
    }

    @Test fun un_libelle_ambigu_ne_compte_pas_et_ne_disparait_pas() {
        listOf("", "24 / 88", "24 - Vosges", "24000", "Corse", "00", "24B").forEach {
            assertNull(it, index.resolve(it))
        }
        val fallback = forestListEntries(listOf(dossier("A", "24 - Vosges")), ForestDepartments(emptyMap())).single()
        assertNull(fallback.department?.code)
        assertEquals("24 - Vosges", fallback.rawDepartment)
    }

    @Test(expected = IllegalArgumentException::class)
    fun un_referentiel_altere_ne_fournit_aucun_nom() {
        AdministrativeTerritoryCoverage.departmentNames("{}".byteInputStream())
    }

    @Test fun les_dossiers_inaccessibles_et_supprimes_ne_decident_pas_du_fond() {
        val records = listOf(dossier("C", "24"), dossier("D", "24").copy(deletedAt = 1),
            dossier("B", "88"), dossier("A", "Vosges"), dossier("E", "24"), dossier("F", "24"))
        val visible = forestListEntries(records, index) { it !in setOf("E", "F") }
        assertEquals(listOf("A", "B", "C"), visible.map { it.id })
        assertEquals("88", leadingDepartment(visible, "24"))
    }

    @Test fun on_compte_les_dossiers_et_non_les_hectares_et_on_conserve_seulement_un_ex_aequo() {
        val two = forestListEntries(listOf(dossier("A", "24"), dossier("B", "35")), index)
        val tied = two + forestListEntries(listOf(dossier("C", null), dossier("D", "hors zone")), index)
        assertNull(leadingDepartment(tied, null))
        assertNull(leadingDepartment(tied, "88"))
        assertEquals("35", leadingDepartment(tied.reversed(), "35"))
        assertEquals("24", leadingDepartment(tied + two[0].copy(id = "E", areaHa = 0.1), "35"))
        assertNull(leadingDepartment(emptyList(), "24"))
        assertNull(leadingDepartment(tied.drop(2), "24"))
    }

    @Test fun un_departement_sans_visuel_garde_la_priorite_sur_les_autres() {
        val entries = forestListEntries(listOf(dossier("A", "33"), dossier("B", "Gironde"), dossier("C", "24")), index)
        assertEquals("33", leadingDepartment(entries, "24"))
        assertEquals(R.drawable.forest_background, forestBackground(leadingDepartment(entries, "24")))
        assertEquals(R.drawable.forest_background, forestBackground(null))
        assertEquals(R.drawable.diagnostics_foret_perigord, forestBackground("24"))
        assertEquals(R.drawable.forets_vosges, forestBackground("88"))
        assertEquals(R.drawable.forets_ille_et_vilaine, forestBackground("35"))
    }

    @Test fun une_geometrie_invalide_ne_masque_pas_un_dossier_ni_sa_provenance() {
        val forest = dossier("B", null).copy(shape = "invalide", sourceForestDataset = "jeu initial")
        val item = forestListEntries(listOf(forest), index).single()
        assertNull(item.areaHa)
        assertEquals("jeu initial", item.source)
        assertEquals("manual", forestListEntries(listOf(forest.copy(sourceForestDataset = " ")), index).single().source)
    }
}
