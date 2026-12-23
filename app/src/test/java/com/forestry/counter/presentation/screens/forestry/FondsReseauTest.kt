package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.presentation.components.maps.SuiviReseauCarte
import org.junit.Assert.*
import org.junit.Test

class FondsReseauTest {
    @Test fun perteConfirmeeNeRelitPasUnAncienEtatDuSysteme() {
        val suivi = SuiviReseauCarte<String>()
        suivi.annoncer("mobile")
        assertEquals(true,suivi.capacites("mobile",true))
        assertTrue(suivi.perdre("mobile"))
        assertNull(suivi.capacites("mobile",true))
        suivi.annoncer("wifi")
        assertEquals(false,suivi.capacites("wifi",false))
        assertEquals(true,suivi.capacites("wifi",true))
    }

    @Test fun transfertEntreReseauxEtEvenementsTardifs() {
        val suivi = SuiviReseauCarte<Int>()
        suivi.annoncer(1)
        suivi.annoncer(2)
        assertFalse(suivi.perdre(1))
        assertNull(suivi.capacites(1,false))
        assertEquals(true,suivi.capacites(2,true))
        assertTrue(suivi.perdre(2))
    }
}
