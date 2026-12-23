package com.forestry.counter.presentation.screens.packs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DepartmentOutlineMapTest {
    private companion object {
        val assets = listOf(File("src/main/assets/packs"), File("app/src/main/assets/packs"))
            .first(File::isDirectory)
        val labels = assets.resolve("departments-labels.geojson").readText()
        val contours = assets.resolve("departments.geojson").readText()
        val departments = readDepartmentOutlines(contours, labels)
        val frame = Size(376f, 294f)
    }

    @Test fun les_101_ancres_ign_selectionnent_uniquement_leur_departement() {
        assertEquals(101, departments.size)
        departments.forEach { department ->
            assertEquals(department, departments.single { department.anchor in it })
        }
        assertTrue(departments.map { it.code }.containsAll(listOf("01", "2A", "2B", "974", "976")))
    }

    @Test fun le_clic_distingue_les_iles_les_trous_et_la_mer() {
        fun code(x: Double, y: Double) = departments.singleOrNull { projectDepartmentPoint(x, y) in it }?.code
        assertEquals("17", code(-1.367, 46.188)) // Île de Ré
        assertEquals("84", code(4.991, 44.385)) // Enclave de Valréas dans la Drôme
        assertEquals("2A", code(8.739, 41.92))
        assertEquals("974", code(55.48, -21.12))
        assertNull(code(-2.0, 45.0))
    }

    @Test fun les_positions_de_la_maquette_ciblent_la_dordogne_et_la_gironde() {
        val selection = setOf("24", "33")
        val view = departmentView(departments, selection, null)
        assertEquals(view, departmentView(departments, emptySet(), "24"))
        assertEquals(view, departmentView(departments, selection, "33"))
        assertEquals("24", departments.single { view.world(Offset(225f, 130f), frame) in it }.code)
        assertEquals("33", departments.single { view.world(Offset(110f, 164f), frame) in it }.code)
        assertEquals(223f, view.screen(departments.single { it.code == "24" }.anchor, frame).x, 1f)
    }

    @Test fun la_recherche_recentre_aussi_sur_les_departements_ultramarins() {
        assertEquals(DepartmentView.Overview, departmentView(departments, emptySet(), null))
        for (code in listOf("974", "976", "2A", "75", "35")) {
            val view = departmentView(departments, emptySet(), code)
            val target = departments.single { it.code == code }
            assertEquals(target.bounds.center, view.center)
            assertTrue(view.screen(target.anchor, frame).x in 0f..frame.width)
            assertTrue(view.screen(target.anchor, frame).y in 0f..frame.height)
        }
    }

    @Test fun la_vue_initiale_montre_la_metropole_et_la_corse_sans_couper_les_contours() {
        val country = departments.filter { it.code.length == 2 }
        assertEquals(96, country.size)
        for (size in listOf(frame, Size(320f, 630f), Size(640f, 200f))) {
            val bounds = DepartmentView.Overview.bounds(size)
            for (department in country) {
                assertTrue(department.bounds.topLeft in bounds)
                assertTrue(department.bounds.bottomRight in bounds)
            }
        }
    }

    @Test fun le_pincement_garde_le_point_autour_duquel_on_zoome_et_suit_la_translation() {
        val start = departmentView(departments, emptySet(), "24")
        val finger = Offset(123f, 100f)
        val pan = Offset(-20f, 9f)
        val end = start.transform(frame, finger, pan, 1.8f)
        assertTrue((end.screen(start.world(finger, frame), frame) - finger - pan).getDistance() < 0.01f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun une_ancre_incoherente_ne_doit_pas_faire_choisir_un_mauvais_departement() {
        readDepartmentOutlines(contours, labels.replace("Dordogne", "Gironde"))
    }
}
