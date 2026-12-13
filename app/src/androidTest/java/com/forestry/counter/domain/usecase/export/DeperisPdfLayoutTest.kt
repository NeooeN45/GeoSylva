package com.forestry.counter.domain.usecase.export

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.data.local.CanonicalEssences
import com.forestry.counter.domain.diagnostic.CrownPosition
import com.forestry.counter.domain.diagnostic.Deperis
import com.forestry.counter.domain.diagnostic.DeperisRecord
import com.forestry.counter.domain.diagnostic.DeperisSeal
import com.forestry.counter.domain.diagnostic.DeperisTree
import com.forestry.counter.domain.diagnostic.deperisDigest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

/** Cas fictifs de mise en page. Ne consulte ni les dossiers ni les positions du téléphone. */
@RunWith(AndroidJUnit4::class)
class DeperisPdfLayoutTest {
    private val visite = "00000000-0000-4000-8000-000000000001"
    private val secteur = "Démonstration · Parcelle 23 · Placette 2"
    private val debut = 1797152400000L

    private fun observation(i: Int, mb: Int, perte: Int, gps: Boolean): DeperisRecord {
        val essence = CanonicalEssences.ALL[i]
        val heure = debut + i * 60_000L
        val arbre = DeperisTree(
            visite, "T${i + 1}", essence.name, requireNotNull(Deperis.grade(mb, perte)),
            fixTime = if (gps) heure else null,
        )
        return DeperisRecord(
            arbre, heure, requireNotNull(Deperis.criterion(essence.categorie)),
            mb, perte, "essai-$i", essence.code,
            if (gps) CrownPosition(0.82 + i * 0.0001, 45.24 + i % 3 * 0.0001, 4.0, heure) else null,
        )
    }

    private fun verifier(nom: String, lignes: List<DeperisRecord>, pages: Int) {
        val sceau = DeperisSeal(visite, secteur, debut + 3_600_000L, deperisDigest(secteur, lignes))
        assertThrows(IllegalArgumentException::class.java) {
            DeperisPdf.render(sceau.copy(scope = "Autre placette"), lignes)
        }
        val rapport = DeperisPdf.render(sceau, lignes.reversed())
        val dossier = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val fichier = File(dossier, "test-deperis-$nom.pdf")
        fichier.writeBytes(rapport)
        val fd = ParcelFileDescriptor.open(fichier, ParcelFileDescriptor.MODE_READ_ONLY)
        PdfRenderer(fd).use { lecteur ->
            assertEquals(pages, lecteur.pageCount)
            repeat(pages) { index ->
                lecteur.openPage(index).use { page ->
                    assertEquals(595, page.width)
                    assertEquals(842, page.height)
                }
            }
        }
    }

    @Test fun aucunVivantAucunePositionEtPositionUnique() {
        verifier("morts", listOf(observation(0, 5, 5, false)), 2)
        verifier("mixte", listOf(observation(0, 2, 2, true), observation(1, 1, 1, false)), 2)
    }

    @Test fun changementDePagePourLesEssencesPuisLesObservations() {
        val lignes = List(15) { observation(it, it % 6, it % 5, true) }
        verifier("13", lignes.take(13), 2)
        verifier("14", lignes.take(14), 3)
        verifier("15", lignes, 4)
    }
}
