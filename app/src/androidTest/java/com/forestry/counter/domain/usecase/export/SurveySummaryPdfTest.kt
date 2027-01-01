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
import com.forestry.counter.domain.calculation.CubageCheckResult
import com.forestry.counter.domain.calculation.CubageStem
import com.forestry.counter.domain.calculation.ExtraMethod
import com.forestry.counter.domain.calculation.FamilyCubageSource
import com.forestry.counter.domain.calculation.SurveyChoice
import com.forestry.counter.domain.calculation.SurveyCubage
import com.forestry.counter.domain.calculation.SurveyDecision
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
            "13,000", "14,000", "7,000", "Massenet", "Gaudin", "13/12/2026", "Inventaire",
        )))
    }

    @Test fun should_imprimer_le_second_lot_when_huit_chenes_et_douze_pins() {
        val lot = source.copy(trees = source.trees.mapIndexed { i, stem ->
            if (i == 8 || i == 9) source.trees.last().copy(id = stem.id) else stem
        })
        val report = requireNotNull(SurveyCubage.confirm(lot, comparison, date))
        assertEquals(18.8, report.retained.volume, 0.0)
        assertEquals(19.6, requireNotNull(report.trial).volume, 0.0)
        assertEquals(1, verify(report, "test-synthese-martelage.pdf", listOf(
            "Chêne sessile", "Pin maritime", "18,800", "19,600", "+0,800",
            "10,400", "11,200", "8,400", "Martelage",
        ), purpose = "Martelage"))
    }

    private fun SurveyReport.modified(
        decision: SurveyDecision = this.decision,
        retained: CubageCheckResult.Total = this.retained,
        stems: List<CubageStem> = this.stems,
        revision: Int = this.revision,
    ) = SurveyReport(decision, retained, trial, stems, revision, origin)

    private fun local(input: FamilyCubageSource, method: ExtraMethod): SurveyReport {
        val fields = mapOf(ZONE to method.name)
        val values = if (method == ExtraMethod.DOUGLAS_HO) fields + (HO to "28") else fields
        val checked = if (method == ExtraMethod.DOUGLAS_HT) input.trees.mapTo(hashSetOf()) { it.id } else emptySet()
        return requireNotNull(SurveyCubage.confirm(input, SurveyChoice(method, values, true, checked), date))
    }

    private val lobsann = source.copy(trees = listOf(source.trees.first().copy(diamCm = 20.0)),
        parcel = source.parcel.copy(codeInseeCommune = "67271"))
    private val reichshoffen = source.copy(parcel = source.parcel.copy(codeInseeCommune = "67388"))
    private val douglas = source.copy(
        trees = listOf(source.trees.first().copy(essenceCode = "DOUGLAS_VERT", hauteurM = 20.0)),
        species = listOf(Essence("DOUGLAS_VERT", "Douglas", "Résineux", null)),
    )

    @Test fun should_retenir_les_series_historiques_when_reichshoffen_classe_quinze() {
        val lot = reichshoffen.copy(trees = (source.trees.take(3) + source.trees.takeLast(2))
            .map { it.copy(diamCm = 15.0) })
        val report = local(lot, ExtraMethod.REICHSHOFFEN)
        val total = report.retained
        val oak = total.breakdown.first()
        val pine = total.breakdown.last()
        assertEquals(0.39, oak.volume, 0.0)
        assertEquals(0.20, pine.volume, 0.0)
        assertEquals(0.59, total.volume, 0.0)
        assertEquals(1, verify(report, "test-reichshoffen-d15.pdf",
            listOf("Reichshoffen", "n° 13", "n° 11", "0,390", "0,200", "0,590", "5 tiges")))
        val swapped = listOf(oak.copy(volume = 0.30), pine.copy(volume = 0.26))
        refusals(mapOf("séries inversées" to report.modified(retained = total.copy(volume = 0.56, breakdown = swapped))))
    }

    @Test fun should_arrondir_apres_cumul_when_deux_douglas_de_hauteurs_differentes() {
        val tree = douglas.trees.single()
        val lot = douglas.copy(trees = listOf(
            tree.copy(id = "PRIVE-A", diamCm = 30.0, hauteurM = 22.0),
            tree.copy(id = "PRIVE-B", diamCm = 40.0, hauteurM = 26.0),
        ))
        val report = local(lot, ExtraMethod.DOUGLAS_HT)
        assertEquals(2.0178652, report.retained.volume, 1e-12)
        assertEquals(1, verify(report, "test-douglas-cumul.pdf",
            listOf("2 tiges", "2,018", "30 à 40", "22 à 26 m", "7 cm")))
        fun withVolume(volume: Double) = report.modified(retained = report.retained.copy(
            volume = volume, breakdown = listOf(report.retained.breakdown.single().copy(volume = volume))))
        val swapped = report.stems.map { it.copy(height = if (it.diameter == 30.0) 26.0 else 22.0) }
        refusals(mapOf(
            "arrondi avant cumul" to withVolume(2.017),
            "hauteurs interverties" to report.modified(stems = swapped),
            "total des hauteurs interverties" to withVolume(1.9355188),
        ))
    }

    private fun refusals(cases: Map<String, SurveyReport>) {
        val accepted = mutableListOf<String>()
        val late = mutableListOf<String>()
        for ((name, report) in cases) {
            try {
                SurveySummaryPdf.render(report, "Exemple", "Inventaire")
                accepted.add(name)
            } catch (_: IllegalArgumentException) {
                // Refus explicite du relevé incohérent avant composition du document.
            } catch (_: NoSuchElementException) {
                late.add(name)
            }
        }
        assertTrue("Rapports acceptés à tort · $accepted. Erreur de rendu · $late", accepted.isEmpty() && late.isEmpty())
    }

    @Test fun should_refuser_la_compensation_when_ventilation_et_classes_locales_modifiees() {
        val east = local(reichshoffen, ExtraMethod.REICHSHOFFEN)
        val oak = east.retained.breakdown.first()
        val pine = east.retained.breakdown.last()
        val wrong = listOf(oak.copy(volume = 15.0), pine.copy(volume = 8.0))
        val table = local(lobsann, ExtraMethod.LOBSANN)
        val single = table.retained.breakdown.single()
        val tree = table.stems.single()
        val other = local(lobsann.copy(parcel = reichshoffen.parcel), ExtraMethod.REICHSHOFFEN)
        // D20 vaut 0,25 m³ pour ces deux tables. Le montant ne prouve pas l'origine du relevé.
        assertEquals(table.retained.volume, other.retained.volume, 0.0)
        refusals(mapOf(
            "commune opposée à volume égal" to table.modified(decision = other.decision, retained = other.retained),
            "répartition compensée 15 + 8" to east.modified(retained = east.retained.copy(breakdown = wrong)),
            "montant total et ligne faux" to table.modified(retained = table.retained.copy(
                volume = 0.5, breakdown = listOf(single.copy(volume = 0.5)))),
            "tarif affiché" to east.modified(retained = east.retained.copy(details = listOf("Tarif fictif"))),
            "classe modifiée" to table.modified(stems = listOf(tree.copy(diameter = 30.0))),
            "diamètre en millimètres" to table.modified(stems = listOf(tree.copy(diameter = 200.0))),
            "zone étrangère" to table.modified(decision = table.decision.copy(values = mapOf(ZONE to "REICHSHOFFEN"))),
            "mauvaise révision" to east.modified(revision = east.revision + 1),
            "identifiant de tige réutilisé" to east.modified(stems = east.stems.drop(1) + east.stems[1]),
            "empreinte d’un autre lot" to east.modified(decision = east.decision.copy(fingerprint = table.decision.fingerprint)),
        ))
    }

    @Test fun should_refuser_les_valeurs_incompatibles_when_douglas_et_unites() {
        val stand = local(douglas, ExtraMethod.DOUGLAS_HO)
        val tree = local(douglas, ExtraMethod.DOUGLAS_HT)
        val stem = tree.stems.single()
        fun dominant(value: String) = stand.modified(
            decision = stand.decision.copy(values = stand.decision.values + (HO to value)))
        refusals(mapOf(
            "hauteur dominante en cm" to dominant("2800"),
            "hauteur dominante plausible mais fausse" to dominant("30"),
            "hauteur individuelle en cm" to tree.modified(stems = listOf(stem.copy(height = 2000.0))),
            "hauteur individuelle plausible mais fausse" to tree.modified(stems = listOf(stem.copy(height = 22.0))),
            "essai hors méthode" to tree.modified(decision = tree.decision.copy(trial = tree.decision.values)),
            "paramètre dominant parasite" to tree.modified(decision = tree.decision.copy(
                values = tree.decision.values + (HO to "20"))),
            "source égarée" to tree.modified(retained = tree.retained.copy(details = listOf("Aire 25 ha"))),
            "hauteur totale absente" to tree.modified(stems = listOf(stem.copy(height = null))),
            "diamètre en mètres" to tree.modified(stems = listOf(stem.copy(diameter = 0.40))),
            "méthode de la ligne" to tree.modified(retained = stand.retained),
        ))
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
            // Un m³ affecté à la mauvaise essence reste invisible dans la somme du scénario.
            retained to trial.copy(breakdown = listOf(oak.copy(volume = 13.0), pin.copy(volume = 8.0))),
            retained to trial.copy(volume = 99.0),
            retained to null,
        )
        for ((a, b) in invalid) {
            val modified = SurveyReport(report.decision, a, b, report.stems, report.revision, report.origin)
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
        fun check(input: FamilyCubageSource, method: ExtraMethod, vararg labels: String) {
            val report = local(input, method)
            assertEquals(1, verify(report, "test-synthese-${method.name}.pdf", labels.toList()))
        }
        check(lobsann, ExtraMethod.LOBSANN, "Lobsann", "n° 12", "0,250")
        check(reichshoffen, ExtraMethod.REICHSHOFFEN, "Reichshoffen", "n° 13", "n° 11", "23,000")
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
                if (purpose == "Inventaire") assertFalse(normalized.contains("Martelage"))
                if (purpose == "Martelage") assertFalse(normalized.contains("Inventaire"))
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
