package com.forestry.counter.domain.usecase.export

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.forestry.counter.domain.calculation.CubageMeasure.HO
import com.forestry.counter.domain.calculation.CubageMeasure.N_BROAD
import com.forestry.counter.domain.calculation.CubageMeasure.N_CONIFER
import com.forestry.counter.domain.calculation.CubageMeasure.ZONE
import com.forestry.counter.domain.calculation.ExtraMethod
import com.forestry.counter.domain.calculation.FamilyCubageSource
import com.forestry.counter.domain.calculation.SurveyChoice
import com.forestry.counter.domain.calculation.SurveyCubage
import com.forestry.counter.domain.calculation.SurveyReport
import com.forestry.counter.domain.model.Essence
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Relevés fictifs en mémoire. Les PDF de contrôle restent dans le cache de la cible de test. */
@RunWith(AndroidJUnit4::class)
class SurveySummaryPdfTest {
    private val date = Instant.parse("2026-12-13T09:30:00Z").toEpochMilli()
    private val source = FamilyCubageSource(
        Parcelle("PRIVE-P", null, name = "Test", surfaceHa = 1.0, shape = null, slopePct = null, aspect = null,
            access = null, altitudeM = null, objectifType = null, objectifVal = null, tolerancePct = null,
            samplingMode = null, sampleAreaM2 = null, targetSpeciesCsv = null, srid = null, remarks = null,
            createdAt = 1L, updatedAt = 1L),
        Placette("PRIVE-W", "PRIVE-P", "Test", "ENTIRE_PARCEL", null, 10_000.0, null,
            createdAt = 2L, updatedAt = 2L),
        InventaireSession("PRIVE-S", "PRIVE-P", MartelageStates.TYPE, 10L, null, "PRIVE-NOM", null,
            null, null, null, createdAt = 10L, martelageState = MartelageStates.RUNNING,
            campaignId = "PRIVE-C", placetteId = "PRIVE-W"),
        List(20) { i ->
            Tige("PRIVE-$i", "PRIVE-P", "PRIVE-W", if (i < 10) "CH_SESSILE" else "PIN_MARITIME",
                if (i < 10) 40.0 else 30.0, null, null, null, null, 11L, "PRIVE-NOTE", null, null, null,
                sessionId = "PRIVE-S", auteur = "PRIVE-AUTEUR")
        },
        listOf(Essence("CH_SESSILE", "Chêne sessile", "Feuillu", null),
            Essence("PIN_MARITIME", "Pin maritime", "Résineux", null)),
    )
    private val retained = mapOf(N_BROAD to "9", N_CONIFER to "10")
    private val comparison = SurveyChoice(ExtraMethod.ALGAN, retained, true, trial = retained + (N_BROAD to "10"))

    @Test fun essaiAlganSurLesMemesVingtTiges() {
        val report = requireNotNull(SurveyCubage.confirm(source, comparison, date))
        assertEquals(20.0, report.retained.volume, 0.0)
        assertEquals(21.0, requireNotNull(report.trial).volume, 0.0)
        assertEquals(1, verify(report, "test-synthese.pdf", listOf(
            "Chêne sessile", "Pin maritime", "n° 9", "n° 10", "20,000", "21,000", "+1,000",
            "13,000", "14,000", "7,000", "Massenet", "Gaudin", "13/12/2026",
        )))
    }

    @Test fun aucunDocumentAvecDesVolumesIncoherentsOuDesTigesManquantes() {
        val report = requireNotNull(SurveyCubage.confirm(source, comparison, date))
        val retained = report.retained
        val trial = requireNotNull(report.trial)
        val oak = trial.breakdown.first()
        val pin = trial.breakdown.last()
        val invalid = listOf(
            retained.copy(volume = 99.0) to trial,
            retained.copy(volume = Double.NaN) to trial,
            retained to trial.copy(breakdown = listOf(oak, oak)),
            retained to trial.copy(breakdown = listOf(oak.copy(count = 9), pin)),
            retained to trial.copy(breakdown = listOf(oak.copy(volume = -1.0), pin.copy(volume = 22.0))),
            retained to trial.copy(volume = 99.0),
            retained to null,
        )
        for ((a, b) in invalid) {
            val modified = SurveyReport(report.decision, a, b, report.stems, report.revision)
            assertThrows(IllegalArgumentException::class.java) {
                SurveySummaryPdf.render(modified, "Exemple", "Inventaire")
            }
        }
    }

    @Test fun grandesSeriesHomonymesEtLibellesHorsLargeur() {
        val species = List(80) { i ->
            val name = if (i < 2) "Chêne homonyme" else "Essence $i\t" + "Érable".repeat(90)
            Essence("ESS$i", name, if (i < 40) "Feuillus" else "Résineux", null)
        }
        val mixed = source.copy(species = species, trees = List(2_000) { i ->
            source.trees.first().copy(id = "PRIVE-$i", essenceCode = species[i % species.size].code,
                diamCm = if (i % 2 == 0) 40.0 else 30.0)
        })
        val report = requireNotNull(SurveyCubage.confirm(mixed, comparison, date))
        assertEquals(80, report.retained.breakdown.size)
        val long = "Forêt des\n" + "W".repeat(2_000) + "\u202e"
        val pages = verify(report, "test-synthese-longue.pdf", listOf("ESS0", "ESS1", "Essence 79"),
            sector = long, purpose = long)
        assertTrue("La ventilation des 80 essences doit être paginée", pages > 4)
    }

    @Test fun tablesLocalesEtHauteursDouglasSansEssai() {
        val oak = source.copy(trees = listOf(source.trees.first().copy(diamCm = 20.0)),
            parcel = source.parcel.copy(codeInseeCommune = "67271"))
        val east = source.copy(parcel = source.parcel.copy(codeInseeCommune = "67388"))
        val douglas = source.copy(
            trees = listOf(source.trees.first().copy(essenceCode = "DOUGLAS_VERT", hauteurM = 20.0)),
            species = listOf(Essence("DOUGLAS_VERT", "Douglas", "Résineux", null)),
        )
        fun check(input: FamilyCubageSource, method: ExtraMethod, vararg labels: String) {
            val fields = mapOf(ZONE to method.name)
            val values = if (method == ExtraMethod.DOUGLAS_HO) fields + (HO to "28") else fields
            val checked = if (method == ExtraMethod.DOUGLAS_HT) setOf(input.trees.single().id) else emptySet()
            val report = requireNotNull(SurveyCubage.confirm(input, SurveyChoice(method, values, true, checked), date))
            assertEquals(1, verify(report, "test-synthese-${method.name}.pdf", labels.toList()))
        }
        check(oak, ExtraMethod.LOBSANN, "Lobsann", "n° 12", "0,250")
        check(east, ExtraMethod.REICHSHOFFEN, "Reichshoffen", "n° 13", "n° 11")
        check(douglas, ExtraMethod.DOUGLAS_HO, "AFOCEL", "28 m", "1,404", "7 cm")
        check(douglas, ExtraMethod.DOUGLAS_HT, "AFOCEL", "20 m", "1,025", "7 cm")
    }

    private fun verify(
        report: SurveyReport, filename: String, expected: List<String>,
        sector: String = "Démonstration · Parcelle 23 · Placette 2", purpose: String = "Inventaire",
    ): Int {
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, filename)
        file.writeBytes(SurveySummaryPdf.render(report, sector, purpose))
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return PdfRenderer(descriptor).use { renderer ->
            val text = StringBuilder()
            repeat(renderer.pageCount) { i ->
                renderer.openPage(i).use { page ->
                    assertEquals(595, page.width)
                    assertEquals(842, page.height)
                    checkPrint(page)
                    if (Build.VERSION.SDK_INT >= 35) {
                        page.textContents.forEach { text.append(it.text) }
                    }
                }
            }
            // Les versions antérieures à Android 15 savent imprimer, sans extraction du texte.
            if (Build.VERSION.SDK_INT >= 35) {
                val normalized = text.toString().filterNot(Char::isWhitespace)
                for (token in expected + report.decision.fingerprint.take(12) + report.decision.version) {
                    assertTrue("Libellé absent du PDF $filename · $token",
                        normalized.contains(token.filterNot(Char::isWhitespace)))
                }
                assertFalse(normalized.contains("PRIVE"))
                assertFalse(normalized.contains("m³/ha"))
                if (report.trial == null) assertFalse(normalized.contains("essai", ignoreCase = true))
            }
            renderer.pageCount
        }
    }

    private fun checkPrint(page: PdfRenderer.Page) {
        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
            val pixels = IntArray(page.width * page.height)
            bitmap.getPixels(pixels, 0, page.width, 0, 0, page.width, page.height)
            var ink = 0
            for (y in 0 until page.height) for (x in 0 until page.width) {
                val pixel = pixels[y * page.width + x]
                if (Color.green(pixel) >= 180) continue
                if (x !in 30..565 || y !in 20..820) {
                    throw AssertionError("Débordement sur la page ${page.index + 1} en ($x, $y)")
                }
                if (y in 150..730) ink++
            }
            assertTrue("Corps vide sur la page ${page.index + 1}", ink > 100)
        } finally {
            bitmap.recycle()
        }
    }
}
