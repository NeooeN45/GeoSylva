package com.forestry.counter.presentation.utils

import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldDisplayFormatsTest {
    // Ce lundi appartient déjà à la première semaine ISO de 2019.
    private val releve = Date.from(Instant.parse("2018-12-31T23:04:37Z"))
    private val utc = TimeZone.getTimeZone("UTC")
    private val paris = TimeZone.getTimeZone("Europe/Paris")

    @Test
    fun respecte_la_precision_de_chaque_mesure_et_la_langue_d_affichage() {
        assertEquals("6,6274", NumberFormatter.decimal(6.62741, 4, Locale.FRANCE))
        assertEquals("6.63", NumberFormatter.decimal(6.62741, 2, Locale.US))
        assertEquals("6,500", NumberFormatter.decimal(6.5, 3, Locale.FRANCE))
        assertEquals("7", NumberFormatter.decimal(6.62741, 0, Locale.US))
    }

    @Test
    fun retire_le_signe_uniquement_si_la_mesure_affichee_est_nulle() {
        assertEquals("0,00", NumberFormatter.decimal(-0.0, 2, Locale.FRANCE))
        assertEquals("0.00", NumberFormatter.decimal(-0.004, 2, Locale.US))
        assertEquals("0", NumberFormatter.decimal(-0.4, 0, Locale.FRANCE))
        assertEquals("-0,004", NumberFormatter.decimal(-0.004, 3, Locale.FRANCE))
        assertEquals("-0.01", NumberFormatter.decimal(-0.006, 2, Locale.US))
    }

    @Test
    fun distingue_les_signes_meme_avec_des_chiffres_non_latins() {
        val langue = Locale.forLanguageTag("en-US-u-nu-arab")
        val positif = NumberFormatter.decimal(1.25, 2, langue)
        val negatif = NumberFormatter.decimal(-1.25, 2, langue)
        assertFalse(positif == negatif)
        assertEquals(NumberFormatter.decimal(0.0, 2, langue), NumberFormatter.decimal(-0.004, 2, langue))
    }

    @Test
    fun marque_une_mesure_non_finie_comme_indisponible() {
        listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { valeur ->
            assertEquals("—", NumberFormatter.decimal(valeur, 2, Locale.FRANCE))
            assertEquals("—", NumberFormatter.decimal(valeur, 2, Locale.US))
        }
    }

    @Test
    fun localise_les_coordonnees_sans_reconversion_numerique_ni_perte_de_chiffres() {
        val anglais = "-1.23456789012345678900"
        val francais = "-1,23456789012345678900"
        assertEquals(francais, NumberFormatter.decimalText(anglais, Locale.FRANCE))
        assertEquals(anglais, NumberFormatter.decimalText(francais, Locale.US))
        assertEquals(francais, NumberFormatter.decimalText(francais, Locale.FRANCE))
        assertEquals("-0.00000001", NumberFormatter.decimalText("-0,00000001", Locale.US))
        assertEquals("48", NumberFormatter.decimalText("48", Locale.FRANCE))
        assertEquals("", NumberFormatter.decimalText("", Locale.US))
    }

    @Test
    fun accorde_les_denombrements_francais_sans_modifier_la_quantite() {
        assertEquals("-5 points", NumberFormatter.countFr(-5, "point"))
        assertEquals("-1 point", NumberFormatter.countFr(-1, "point"))
        assertEquals("-2147483648 points", NumberFormatter.countFr(Int.MIN_VALUE, "point"))
        assertEquals("0 arbre", NumberFormatter.countFr(0, "arbre"))
        assertEquals("1 arbre", NumberFormatter.countFr(1, "arbre"))
        assertEquals("2 arbres", NumberFormatter.countFr(2, "arbre"))
        assertEquals("1 travail", NumberFormatter.countFr(1, "travail", "travaux"))
        assertEquals("2 travaux", NumberFormatter.countFr(2, "travail", "travaux"))
        assertEquals("2147483647 arbres", NumberFormatter.countFr(Int.MAX_VALUE, "arbre"))
    }

    @Test
    fun respecte_les_espaces_colles_et_distingue_zero_des_champs_vides() {
        assertEquals("2 espèces", NumberFormatter.riverCountFr(" 2 ", "espèce"))
        assertEquals("1 observation", NumberFormatter.riverCountFr(" 01 ", "observation"))
        assertEquals("0 pied", NumberFormatter.riverCountFr("0", "pied"))
        assertEquals("99999 pieds", NumberFormatter.riverCountFr("99999", "pied"))
        for (invalide in listOf("  ", "2,1", "-1", "000001", "+3")) {
            assertEquals(null, NumberFormatter.riverCountFr(invalide, "pied"))
        }
    }

    @Test
    fun conserve_l_annee_civile_et_le_fuseau_de_chaque_date() {
        val dateUtc = DateTimeFormatter.displayDate(Locale.FRANCE).apply { timeZone = utc }
        val dateParis = DateTimeFormatter.displayDate(Locale.FRANCE).apply { timeZone = paris }
        assertNotSame(dateUtc, dateParis)
        assertEquals("31/12/2018", dateUtc.format(releve))
        assertEquals("01/01/2019", dateParis.format(releve))
    }

    @Test
    fun separe_les_fuseaux_et_les_precisions_horaires_en_francais() {
        val heureUtc = DateTimeFormatter.displayDateTime(Locale.FRANCE).apply { timeZone = utc }
        val heureParis = DateTimeFormatter.displayDateTime(Locale.FRANCE).apply { timeZone = paris }
        val secondes = DateTimeFormatter.displayDateTime(Locale.FRANCE, withSeconds = true)
            .apply { timeZone = paris }
        assertNotSame(heureUtc, heureParis)
        assertEquals("31/12/2018 23:04", heureUtc.format(releve))
        assertEquals("01/01/2019 00:04", heureParis.format(releve))
        assertEquals("01/01/2019 00:04:37", secondes.format(releve))
    }

    @Test
    fun affiche_le_mois_et_l_heure_en_anglais_sans_imposer_la_ponctuation_du_systeme() {
        val date = DateTimeFormatter.displayDate(Locale.US).apply { timeZone = utc }.format(releve)
        val minutes = DateTimeFormatter.displayDateTime(Locale.US).apply { timeZone = utc }.format(releve)
        val secondes = DateTimeFormatter.displayDateTime(Locale.US, withSeconds = true)
            .apply { timeZone = utc }.format(releve)

        listOf(date, minutes, secondes).forEach { texte ->
            assertTrue(texte, texte.contains("Dec") && texte.contains("31") && texte.contains("2018"))
        }
        assertFalse(date, date.contains(':'))
        assertTrue(minutes, minutes.contains("11:04") && minutes.contains("PM", ignoreCase = true))
        assertFalse(minutes, minutes.contains(":37"))
        assertTrue(secondes, secondes.contains("11:04:37") && secondes.contains("PM", ignoreCase = true))
    }
}
