package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.data.repository.ForestAttachments
import com.forestry.counter.domain.model.Foret
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageClockReading
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import org.junit.Assert.*
import org.junit.Test

class ForestDossierTest {
    private val forest = Foret(
        foretId = "dossier-1", nom = "Forêt domaniale de Lanmary", proprietaireNom = "",
        proprietaireEmail = null, gestionnaireNom = null, typeForet = null, objectifGestion = null,
        psgNumero = null, psgDateExpiration = null, departement = "24", remarques = null,
    )
    private val parcel = Parcelle(
        id = "parcelle-1", forestId = forest.foretId, name = "23", surfaceHa = 16.989215942382813,
        shape = null, slopePct = null, aspect = null, access = null, altitudeM = null,
        objectifType = null, objectifVal = null, tolerancePct = null, samplingMode = null,
        sampleAreaM2 = null, targetSpeciesCsv = null, srid = 4326, remarks = null,
    )

    @Test fun `les hectares saisis ne sont pas ceux de la foret publique`() {
        val reference = forestReference(forest.copy(sourceForestId = "F17273I"), listOf(parcel))
        val data = ForestDossier(listOf(ForestParcel(parcel)), reference)
        assertEquals("795 ha", data.management?.area)
        assertEquals("16,99", data.area.forestArea())
        assertEquals(parcel.surfaceHa, data.area)
        assertEquals("Dordogne (24)", forest.departmentTitle())
    }

    @Test fun `un redemarrage affiche la pause des la fiche sans modifier le releve`() {
        val session = InventaireSession(
            "releve", parcel.id, MartelageStates.TYPE, 1000L, null, null, null, null, null, null,
            martelageState = MartelageStates.RUNNING, segmentBootCount = 8, segmentStartedElapsedMs = 100L,
            activeDurationMs = 4300L,
        )
        val same = MartelageClockReading(8000L, 3500L, 8)
        assertSame(session, session.forForestDisplay(same))
        val recovery = session.forForestDisplay(same.copy(bootCount = 9))
        assertTrue(recovery.recoveryRequired)
        assertEquals(MartelageStates.PAUSED, recovery.martelageState)
        assertEquals(session.activeDurationMs, recovery.activeDurationMs)
        assertEquals(MartelageStates.RUNNING, session.martelageState)
        assertEquals(MartelageStates.PAUSED, session.forForestDisplay(same.copy(elapsedRealtimeMs = 60L)).martelageState)
        assertEquals(MartelageStates.CLOSED, session.copy(martelageState = MartelageStates.CLOSED)
            .forForestDisplay(same.copy(bootCount = null)).martelageState)
    }

    @Test fun `un nom identique et un departement ne suffisent pas pour afficher le document ONF`() {
        assertNull(forestReference(forest, listOf(parcel)))
        assertNull(forestReference(forest.copy(sourceForestId = "autre"), listOf(parcel)))
        assertNull(forestReference(forest, listOf(parcel.copy(shape = "POLYGON((0 45, 0 46, 1 46, 0 45))"))))
    }

    @Test fun `le total est inconnu si une parcelle manque et ne devient pas artificiellement zero`() {
        assertNull(trackedForestArea(emptyList()))
        for (area in listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0)) {
            assertNull(trackedForestArea(listOf(parcel, parcel.copy(id = "2", surfaceHa = area))))
        }
        assertEquals("20,49", trackedForestArea(listOf(parcel, parcel.copy(id = "2", surfaceHa = 3.5))).forestArea())
    }

    @Test fun `un inventaire en plein ne cree pas de placette fictive`() {
        val plot = Placette("1", parcel.id, "1", "CIRCULAR", 12.62, 500.0, null)
        val whole = plot.copy(id = "2", type = "ENTIRE_PARCEL")
        val item = ForestParcel(parcel, listOf(plot, whole))
        assertEquals(1, item.count)
        assertEquals("Placette 1", plot.forestLabel)
        assertEquals("Toute la parcelle", whole.forestLabel)
        assertEquals("16,99 ha · 1 placette · Parcelle entière", item.detail)
    }

    @Test fun `la date est stricte et respecte les annees bissextiles`() {
        assertNull(parseDeadline("29/02/2025"))
        assertNull(parseDeadline("31/04/2028"))
        assertNull(parseDeadline("32/13/2028"))
        assertNull(parseDeadline(""))
        assertEquals("29/02/2028", parseDeadline("29/02/2028")?.forestDate("dd/MM/uuuu"))
    }

    @Test fun `les pieces jointes exigent un format prevu et une taille bornee`() {
        assertEquals("application/pdf", ForestAttachments.documentType("%PDF-1.6".toByteArray()))
        assertEquals("image/png", ForestAttachments.documentType(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)))
        assertEquals("image/jpeg", ForestAttachments.documentType(byteArrayOf(-1,-40,-1,0,0,0,0,0)))
        assertTrue(runCatching { ForestAttachments.documentType("non.pdf".toByteArray()) }.isFailure)
        assertTrue(runCatching { ForestAttachments.documentType("<script>".toByteArray()) }.isFailure)
        assertTrue(runCatching { ForestAttachments.readStream(ByteArray(12 * 1024 * 1024 + 1).inputStream()) }.isFailure)
    }
}
