package com.forestry.counter.domain.usecase.export

import com.forestry.counter.domain.calculation.ExtraMethod
import com.forestry.counter.domain.model.SurveyPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CubagePdfNameTest {
    private val digest = "abcd01234567" + "0".repeat(52)

    @Test fun deuxRelevesDeMemeRevisionGardentLeurFinalite() {
        assertEquals(
            "GeoSylva-cubage-algan-inventaire-r1-abcd01234567.pdf",
            cubagePdfName(SurveyPurpose.INVENTORY, 1, digest, ExtraMethod.ALGAN),
        )
        assertEquals(
            "GeoSylva-cubage-algan-martelage-r1-abcd01234567.pdf",
            cubagePdfName(SurveyPurpose.MARKING, 1, digest, ExtraMethod.ALGAN),
        )
    }

    @Test fun bordereauxSchaefferDeLotsDifferents() {
        val name = cubagePdfName(SurveyPurpose.MARKING, 3, digest)
        assertEquals("GeoSylva-cubage-estimatif-martelage-r3-abcd01234567.pdf", name)
        assertNotEquals(name, cubagePdfName(SurveyPurpose.INVENTORY, 3, digest))
        assertNotEquals(name, cubagePdfName(SurveyPurpose.MARKING, 3, "f".repeat(64)))
        assertNotEquals(name, cubagePdfName(SurveyPurpose.MARKING, 4, digest))
    }

    @Test fun finaliteAbsenteOuHistoriqueResteNeutre() {
        for (purpose in listOf(null, SurveyPurpose.COMBINED)) {
            assertEquals(
                "GeoSylva-cubage-douglas_ht-releve-r2-abcd01234567.pdf",
                cubagePdfName(purpose, 2, digest, ExtraMethod.DOUGLAS_HT),
            )
        }
    }

    @Test fun libelleInattenduJamaisInjecteDansLeNom() {
        for (value in listOf("", "8bc2", "../dossier/privé.pdf", "a".repeat(63) + "/")) {
            val name = cubagePdfName(SurveyPurpose.INVENTORY, 1, value)
            assertEquals("GeoSylva-cubage-estimatif-inventaire-r1.pdf", name)
            assertFalse(name.contains("/"))
        }
    }
}
