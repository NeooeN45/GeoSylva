package com.forestry.counter.domain.usecase.export

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.forestry.counter.domain.model.*
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

object IbpPdfExporter {

    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    fun export(context: Context, eval: IbpEvaluation, out: OutputStream, placetteName: String = "") {
        val doc = PdfDocument()
        val pageWidth = 595   // A4 width in points (72 dpi)
        val pageHeight = 842  // A4 height in points

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        drawPage(canvas, eval, pageWidth, pageHeight, placetteName)
        doc.finishPage(page)

        val pageInfo2 = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 2).create()
        val page2 = doc.startPage(pageInfo2)
        drawDetailPage(page2.canvas, eval, pageWidth, pageHeight)
        doc.finishPage(page2)

        doc.writeTo(out)
        doc.close()
    }

    private fun drawPage(canvas: Canvas, eval: IbpEvaluation, w: Int, h: Int, placetteName: String = "") {
        val margin = 40f
        var y = margin

        // ── Header band ──────────────────────────────────────────
        val headerPaint = Paint().apply { color = Color.parseColor("#1B5E20"); isAntiAlias = true }
        canvas.drawRect(0f, 0f, w.toFloat(), 90f, headerPaint)

        // Title
        val titlePaint = Paint().apply {
            color = Color.WHITE; textSize = 22f; isFakeBoldText = true
            isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("IBP — Indice de Biodiversité Potentielle", margin, 38f, titlePaint)

        val subTitlePaint = Paint().apply { color = Color.WHITE; textSize = 11f; isAntiAlias = true; alpha = 200 }
        canvas.drawText("${eval.answers.methodLabel} — Évaluation terrain", margin, 58f, subTitlePaint)

        // GeoSylva brand (right-aligned, below title to avoid overlap)
        val brandPaint = Paint().apply { color = Color.WHITE; textSize = 9f; isAntiAlias = true; alpha = 200; textAlign = Paint.Align.RIGHT }
        canvas.drawText("GeoSylva", w - margin, 38f, brandPaint)
        canvas.drawText("Généré le ${dateFormat.format(Date())}", w - margin, 56f, brandPaint)

        y = 110f

        // ── Meta section ─────────────────────────────────────────
        val metaBg = Paint().apply { color = Color.parseColor("#F1F8E9"); isAntiAlias = true }
        canvas.drawRoundRect(margin, y, w - margin, y + 60f, 6f, 6f, metaBg)
        val metaBorder = Paint().apply { color = Color.parseColor("#A5D6A7"); style = Paint.Style.STROKE; strokeWidth = 1f }
        canvas.drawRoundRect(margin, y, w - margin, y + 60f, 6f, 6f, metaBorder)

        val labelPaint = Paint().apply { color = Color.parseColor("#558B2F"); textSize = 9f; isAntiAlias = true }
        val valuePaint = Paint().apply { color = Color.parseColor("#212121"); textSize = 11f; isFakeBoldText = true; isAntiAlias = true }

        canvas.drawText("ÉVALUATEUR", margin + 12f, y + 18f, labelPaint)
        canvas.drawText(court(eval.evaluatorName.ifBlank { "—" },valuePaint,175f), margin + 12f, y + 34f, valuePaint)
        canvas.drawText("DATE D'OBSERVATION", margin + 200f, y + 18f, labelPaint)
        canvas.drawText(dateFormat.format(Date(eval.observationDate)), margin + 200f, y + 34f, valuePaint)
        canvas.drawText("PLACETTE", margin + 360f, y + 18f, labelPaint)
        val displayName = placetteName.ifBlank { eval.placetteId.take(12) }
        canvas.drawText(court(displayName,valuePaint,147f), margin + 360f, y + 34f, valuePaint)
        canvas.drawText("Page 1/2", margin + 360f, y + 50f, labelPaint)

        y += 80f

        // ── Score summary ────────────────────────────────────────
        val scoreTotal = eval.scoreTotal
        val zone = eval.answers.zone
        val levelColor = Color.parseColor("#15583A")

        val scoreBg = Paint().apply { color = levelColor; isAntiAlias = true; alpha = 30 }
        canvas.drawRoundRect(margin, y, w - margin, y + 90f, 8f, 8f, scoreBg)
        val scoreBorder = Paint().apply { color = levelColor; style = Paint.Style.STROKE; strokeWidth = 2f }
        canvas.drawRoundRect(margin, y, w - margin, y + 90f, 8f, 8f, scoreBorder)

        val bigScorePaint = Paint().apply {
            color = levelColor; textSize = 48f; isFakeBoldText = true; isAntiAlias = true
            typeface = Typeface.DEFAULT_BOLD
        }
        val scoreText = if (scoreTotal >= 0) "$scoreTotal" else "—"
        canvas.drawText(scoreText, margin + 24f, y + 62f, bigScorePaint)

        val outOf20 = Paint().apply { color = Color.parseColor("#616161"); textSize = 18f; isAntiAlias = true }
        canvas.drawText("/ 50", margin + 80f, y + 62f, outOf20)

        // Level badge
        val levelBgPaint = Paint().apply { color = levelColor; isAntiAlias = true }
        canvas.drawRoundRect(margin + 140f, y + 22f, margin + 300f, y + 50f, 4f, 4f, levelBgPaint)
        val levelTextPaint = Paint().apply { color = Color.WHITE; textSize = 13f; isFakeBoldText = true; isAntiAlias = true }
        canvas.drawText(if (eval.isComplete) "Somme indicative" else "Incomplet", margin + 148f, y + 41f, levelTextPaint)

        // Sub-scores
        val subLabelPaint = Paint().apply { color = Color.parseColor("#757575"); textSize = 9f; isAntiAlias = true }
        val subValPaint = Paint().apply { color = Color.parseColor("#212121"); textSize = 14f; isFakeBoldText = true; isAntiAlias = true }
        val aScore = eval.scoreA; val bScore = eval.scoreB
        canvas.drawText("Peuplement A–G", margin + 320f, y + 28f, subLabelPaint)
        canvas.drawText("${if (aScore >= 0) aScore else "—"} / 35", margin + 320f, y + 46f, subValPaint)
        canvas.drawText("Contexte H–J", margin + 440f, y + 28f, subLabelPaint)
        canvas.drawText("${if (bScore >= 0) bScore else "—"} / 15", margin + 440f, y + 46f, subValPaint)

        // Interpretation
        val commentPaint = Paint().apply { color = Color.parseColor("#424242"); textSize = 10f; isAntiAlias = true }
        canvas.drawText(if (zone == null) eval.answers.methodLabel else "Biodiversité potentielle · Peuplement " + IbpCnpf.classePeuplement(aScore).lowercase() + "  /  Contexte " + IbpCnpf.classeContexte(bScore).lowercase(), margin + 24f, y + 82f, commentPaint)

        y += 110f

        // ── Progress bar ─────────────────────────────────────────
        val barBg = Paint().apply { color = Color.parseColor("#E0E0E0") }
        canvas.drawRoundRect(margin, y, w - margin, y + 10f, 5f, 5f, barBg)
        if (scoreTotal >= 0) {
            val barLen = (w - 2 * margin) * (scoreTotal / 50f)
            val barFill = Paint().apply { color = levelColor; isAntiAlias = true }
            canvas.drawRoundRect(margin, y, margin + barLen, y + 10f, 5f, 5f, barFill)
        }

        y += 24f

        val recPaint = Paint().apply { color = Color.parseColor("#424242"); textSize = 10f; isAntiAlias = true }
        if (zone != null) {
            val format = java.text.NumberFormat.getNumberInstance(Locale.FRANCE)
            val etendue = if (zone.lineaire) format.format(zone.longueurM) + " m linéaires"
                else zone.surfaceM2?.let { format.format(it) + " m²" } ?: "Surface à préciser"
            canvas.drawText("${zone.methode.titre}   ·   ${etendue}   ·   Cas ${zone.cas}" +
                if (zone.exceptionCas2) " avec dérogation pour A et G" else "", margin, y, recPaint)
            y += 16f
            canvas.drawText("Les deux composantes s’interprètent séparément. La somme ne définit pas une classe CNPF.",margin,y,recPaint)
            y += 20f
        }

        // ── Score radar / table ───────────────────────────────────
        val sectionTitle = Paint().apply { color = Color.parseColor("#1B5E20"); textSize = 12f; isFakeBoldText = true; isAntiAlias = true }
        canvas.drawText("Peuplement et gestion · Facteurs A à G", margin, y, sectionTitle)
        y += 10f

        y = drawCriteriaTable(canvas, eval, IbpCriterionId.GROUP_A, margin, y, w, Color.parseColor("#2E7D32")) + 24f

        // ── Notes ─────────────────────────────────────────────────
        if (eval.globalNote.isNotBlank()) {
            val noteLabelPaint = Paint().apply { color = Color.parseColor("#2E7D32"); textSize = 11f; isFakeBoldText = true; isAntiAlias = true }
            canvas.drawText("Notes de terrain", margin, y, noteLabelPaint)
            y += 15f
            val notePaint = Paint().apply { color = Color.parseColor("#424242"); textSize = 10f; isAntiAlias = true }
            val maxWidth = (w - 2 * margin).toInt()
            wrapText(canvas, eval.globalNote, notePaint, margin, y, maxWidth.toFloat(), 14f)
        }

        // Footer
        drawFooter(canvas, "Rapport IBP — GeoSylva — Page 1/2", w, h)
    }

    private fun drawDetailPage(canvas: Canvas, eval: IbpEvaluation, w: Int, h: Int) {
        val margin = 40f
        var y = margin

        // Header band
        val headerPaint = Paint().apply { color = Color.parseColor("#1565C0"); isAntiAlias = true }
        canvas.drawRect(0f, 0f, w.toFloat(), 60f, headerPaint)
        val titlePaint = Paint().apply { color = Color.WHITE; textSize = 16f; isFakeBoldText = true; isAntiAlias = true }
        canvas.drawText("Contexte et synthèse — ${eval.answers.methodLabel}", margin, 38f, titlePaint)
        y = 80f

        // Group B table
        val sectionTitle = Paint().apply { color = Color.parseColor("#1565C0"); textSize = 12f; isFakeBoldText = true; isAntiAlias = true }
        canvas.drawText("Contexte · Facteurs H à J", margin, y, sectionTitle)
        y += 10f
        y = drawCriteriaTable(canvas, eval, IbpCriterionId.GROUP_B, margin, y, w, Color.parseColor("#1565C0")) + 24f

        // Radar chart (simple)
        canvas.drawText("Profil des dix facteurs", margin, y, sectionTitle)
        y += 14f
        drawRadarChart(canvas, eval, margin, y, (w - 2 * margin).toInt(), 220)
        y += 240f

        // Complete criteria detail
        val detailTitle = Paint().apply { color = Color.parseColor("#424242"); textSize = 12f; isFakeBoldText = true; isAntiAlias = true }
        canvas.drawText("Référentiel : ${eval.answers.methodLabel}", margin, y, detailTitle)
        y += 14f

        val smallPaint = Paint().apply { color = Color.parseColor("#616161"); textSize = 9f; isAntiAlias = true }
        val criteria = if (eval.answers.isCurrentMethod) listOf(
            "A – Essences autochtones" to "Genres retenus selon le cas. Plafond de 2 si le couvert est inférieur à 50 %.",
            "B – Structure verticale" to "Retenir les strates atteignant 20 % de couvert.",
            "C et D – Bois morts" to "Distinguer les bois sur pied et au sol. Diamètres selon le cas.",
            "E – Très gros bois vivants" to "Distinguer les très gros bois des gros bois.",
            "F – Dendromicrohabitats" to "Plafond par groupe de 2 arbres/ha ou de 7 arbres/km en linéaire.",
            "G – Milieux ouverts" to "Pourcentage florifère selon le cas et prise en compte des lisières.",
            "H – Continuité" to "Vérifier l’état boisé depuis le minimum forestier du XIXe siècle.",
            "I – Milieux aquatiques" to "Types distincts en forêt et en bordure, hors épisodes de crue.",
            "J – Milieux rocheux" to "Surface cumulée strictement supérieure à 20 m² par type."
        ) else listOf("Méthode historique" to "Scores conservés sans recalcul avec le référentiel v3.2.")
        criteria.forEach { (name, desc) ->
            val labelPaint = Paint().apply { color = Color.parseColor("#424242"); textSize = 9f; isFakeBoldText = true; isAntiAlias = true }
            canvas.drawText(name, margin, y, labelPaint)
            canvas.drawText(desc, margin + 150f, y, smallPaint)
            y += 13f
        }

        y += 10f

        // IBP source reference
        val refPaint = Paint().apply { color = Color.parseColor("#9E9E9E"); textSize = 8f; isAntiAlias = true; textSkewX = -0.25f }
        canvas.drawText("Méthode enregistrée : ${eval.answers.methodLabel} (schéma ${eval.answers.schemaVersion}).", margin, y, refPaint)
        y += 12f
        canvas.drawText(if (eval.answers.isCurrentMethod) IbpCriterionData.REFERENCE_URL else "Historique GeoSylva en lecture seule.", margin, y, refPaint)

        drawFooter(canvas, "Rapport IBP — GeoSylva — Page 2/2", w, h)
    }

    private fun drawCriteriaTable(canvas: Canvas, eval: IbpEvaluation, criteria: List<IbpCriterionId>, x: Float, startY: Float, w: Int, accentColor: Int): Float {
        var y = startY
        val rowH = 28f
        val colWidths = floatArrayOf(60f, 200f, 50f, w - x * 2 - 320f)

        // Header
        val headerBg = Paint().apply { color = accentColor; isAntiAlias = true; alpha = 220 }
        canvas.drawRect(x, y, w - x, y + rowH, headerBg)
        val headPaint = Paint().apply { color = Color.WHITE; textSize = 9f; isFakeBoldText = true; isAntiAlias = true }
        canvas.drawText("Code", x + 6f, y + 18f, headPaint)
        canvas.drawText("Critère", x + colWidths[0] + 4f, y + 18f, headPaint)
        canvas.drawText("Score", x + colWidths[0] + colWidths[1] + 4f, y + 18f, headPaint)
        canvas.drawText("Observations", x + colWidths[0] + colWidths[1] + colWidths[2] + 4f, y + 18f, headPaint)
        y += rowH

        criteria.forEachIndexed { i, cid ->
            val rowBg = Paint().apply { color = if (i % 2 == 0) Color.parseColor("#FAFAFA") else Color.parseColor("#F3F3F3") }
            canvas.drawRect(x, y, w - x, y + rowH, rowBg)

            val score = eval.answers.get(cid)
            val isAnswered = score >= 0

            // Score cell color
            if (isAnswered) {
                val scoreCellColor = when (score) {
                    0 -> Color.parseColor("#FFCDD2")
                    1 -> Color.parseColor("#FFE0B2")
                    2 -> Color.parseColor("#FFF9C4")
                    else -> Color.parseColor("#C8E6C9")
                }
                canvas.drawRect(x + colWidths[0] + colWidths[1], y + 2f, x + colWidths[0] + colWidths[1] + colWidths[2] - 2f, y + rowH - 2f, Paint().apply { color = scoreCellColor })
            }

            val cellPaint = Paint().apply { color = Color.parseColor("#424242"); textSize = 9f; isAntiAlias = true }
            val codePaint = Paint().apply { color = accentColor; textSize = 9f; isFakeBoldText = true; isAntiAlias = true }
            canvas.drawText(cid.displayCode, x + 6f, y + 18f, codePaint)
            canvas.drawText(ibpCriterionTitleStatic(cid).substringAfter(" – "), x + colWidths[0] + 4f, y + 18f, cellPaint)
            canvas.drawText(if (isAnswered) "$score / 5" else "—", x + colWidths[0] + colWidths[1] + 8f, y + 18f, cellPaint)
            if (isAnswered) {
                val optionShort = observation(eval.answers.zone,cid)
                canvas.drawText(court(optionShort,cellPaint,colWidths[3]), x + colWidths[0] + colWidths[1] + colWidths[2] + 4f, y + 18f, cellPaint)
            }

            // Border
            val border = Paint().apply { color = Color.parseColor("#E0E0E0"); style = Paint.Style.STROKE; strokeWidth = 0.5f }
            canvas.drawRect(x, y, w - x, y + rowH, border)
            y += rowH
        }
        // Le bas mesuré comprend la ligne d’en-tête et chaque facteur.
        return y
    }

    private fun drawRadarChart(canvas: Canvas, eval: IbpEvaluation, x: Float, startY: Float, w: Int, h: Int) {
        val cx = x + w / 2f
        val cy = startY + h / 2f
        val outerR = minOf(w, h) / 2f * 0.82f
        val criteria = IbpCriterionId.ALL
        val n = criteria.size
        val angleStep = (2 * Math.PI / n).toFloat()

        // Background rings
        val ringPaint = Paint().apply { color = Color.parseColor("#E0E0E0"); style = Paint.Style.STROKE; strokeWidth = 1f; isAntiAlias = true }
        for (ring in 1..2) {
            val r = outerR * ring / 2f
            canvas.drawCircle(cx, cy, r, ringPaint)
        }
        canvas.drawCircle(cx, cy, outerR, ringPaint)

        // Axis lines
        val axisPaint = Paint().apply { color = Color.parseColor("#BDBDBD"); strokeWidth = 0.5f; isAntiAlias = true }
        criteria.forEachIndexed { i, _ ->
            val angle = angleStep * i - Math.PI.toFloat() / 2f
            canvas.drawLine(cx, cy, cx + outerR * kotlin.math.cos(angle), cy + outerR * kotlin.math.sin(angle), axisPaint)
        }

        // Data polygon
        val dataPath = Path()
        val dataPaint = Paint().apply {
            color = Color.parseColor("#2E7D32"); alpha = 100
            style = Paint.Style.FILL; isAntiAlias = true
        }
        val dataStroke = Paint().apply {
            color = Color.parseColor("#2E7D32"); style = Paint.Style.STROKE
            strokeWidth = 2f; isAntiAlias = true
        }
        criteria.forEachIndexed { i, cid ->
            val score = eval.answers.get(cid).coerceAtLeast(0)
            val r = outerR * score / 5f
            val angle = angleStep * i - Math.PI.toFloat() / 2f
            val px = cx + r * kotlin.math.cos(angle)
            val py = cy + r * kotlin.math.sin(angle)
            if (i == 0) dataPath.moveTo(px, py) else dataPath.lineTo(px, py)
        }
        dataPath.close()
        canvas.drawPath(dataPath, dataPaint)
        canvas.drawPath(dataPath, dataStroke)

        // Labels
        val labelPaint = Paint().apply { color = Color.parseColor("#424242"); textSize = 8f; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        criteria.forEachIndexed { i, cid ->
            val angle = angleStep * i - Math.PI.toFloat() / 2f
            val r = outerR + 14f
            val lx = cx + r * kotlin.math.cos(angle)
            val ly = cy + r * kotlin.math.sin(angle)
            canvas.drawText(cid.displayCode, lx, ly + 3f, labelPaint)
        }
    }

    private fun drawFooter(canvas: Canvas, text: String, w: Int, h: Int) {
        val footerPaint = Paint().apply { color = Color.parseColor("#BDBDBD"); style = Paint.Style.STROKE; strokeWidth = 0.5f }
        canvas.drawLine(40f, h - 30f, w - 40f, h - 30f, footerPaint)
        val footTextPaint = Paint().apply { color = Color.parseColor("#9E9E9E"); textSize = 8f; isAntiAlias = true }
        canvas.drawText(text, 40f, h - 18f, footTextPaint)
    }

    private fun wrapText(canvas: Canvas, text: String, paint: Paint, x: Float, startY: Float, maxWidth: Float, lineH: Float) {
        var y = startY
        val words = text.split(" ")
        var line = ""
        for (word in words) {
            val test = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(test) > maxWidth) {
                if (line.isNotEmpty()) { canvas.drawText(line, x, y, paint); y += lineH }
                line = word
            } else { line = test }
        }
        if (line.isNotEmpty()) canvas.drawText(line, x, y, paint)
    }

    private fun ibpCriterionTitleStatic(id: IbpCriterionId): String = when (id) {
        IbpCriterionId.E1  -> "A – Essences autochtones"
        IbpCriterionId.E2  -> "B – Structure verticale"
        IbpCriterionId.GB  -> "E – Très gros bois vivants"
        IbpCriterionId.BMS -> "C – Bois morts sur pied"
        IbpCriterionId.BMC -> "D – Bois morts au sol"
        IbpCriterionId.DMH -> "F – Dendromicrohabitats (dmh)"
        IbpCriterionId.VS  -> "G – Milieux ouverts florifères"
        IbpCriterionId.CF  -> "H – Continuité temporelle"
        IbpCriterionId.CO  -> "I – Milieux aquatiques"
        IbpCriterionId.HC  -> "J – Milieux rocheux"
    }

    private fun court(texte:String, peinture:Paint, largeur:Float):String {
        if (peinture.measureText(texte) <= largeur) return texte
        return texte.take(peinture.breakText(texte,true,largeur - peinture.measureText("…"),null)) + "…"
    }

    private fun effectif(n:Int, nom:String) = "$n " + nom + if (n > 1) "s" else ""

    private fun observation(zone:IbpZone?,id:IbpCriterionId):String {
        val m = zone?.mesures?.get(id.displayCode) ?: return "Note historique"
        val valeurs = m.valeurs
        return when (id.displayCode) {
            "A" -> effectif(m.choix.size,"genre") + " · couvert " +
                if (m.couvertHaut ?: (valeurs.firstOrNull()?.let { it >= 50 } == true)) "≥ 50 %" else "< 50 %"
            "B" -> effectif(if (valeurs.isEmpty()) m.choix.size else valeurs.count { it >= 20 },"strate") + " à 20 % ou plus"
            "C","D" -> "${valeurs[0].toInt()} gros et ${valeurs[1].toInt()} moyens"
            "E" -> "${valeurs[0].toInt()} très gros et ${valeurs[1].toInt()} gros"
            "F" -> effectif(valeurs.count { it > 0 },"groupe") + " avec observations"
            "G" -> if (m.choix.isNotEmpty()) "Lisière florifère" else
                valeurs.single().toString().replace('.',',') + " %" +
                    if (zone.lisiereHorsZoneM > 0) " + ${zone.lisiereHorsZoneM} m de lisière" else ""
            "H" -> when (m.choix.single()) {
                "ANCIENNE" -> "Forêt ancienne"
                "RECENTE" -> "Forêt récente"
                "SOL_TRAVAILLE" -> "Reboisement avec travail du sol en plein"
                else -> "Continuité partielle"
            }
            "I" -> effectif(m.choix.size,"type")
            else -> effectif(valeurs.count { it > 20 },"type") + " de plus de 20 m²"
        }
    }
}
