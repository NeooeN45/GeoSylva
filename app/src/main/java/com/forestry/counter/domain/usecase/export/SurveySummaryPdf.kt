package com.forestry.counter.domain.usecase.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.forestry.counter.domain.calculation.CubageCheckResult
import com.forestry.counter.domain.calculation.CubageFamily
import com.forestry.counter.domain.calculation.CubageMeasure
import com.forestry.counter.domain.calculation.CubageStem
import com.forestry.counter.domain.calculation.CubageSubtotal
import com.forestry.counter.domain.calculation.ExtraMethod
import com.forestry.counter.domain.calculation.SurveyCubage
import com.forestry.counter.domain.calculation.SurveyReport
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Synthèse A4 du seul relevé confirmé. La comparaison porte sur les mêmes tiges et le même compartiment. */
internal object SurveySummaryPdf {
    private const val LEFT = 36
    private const val RIGHT = 559
    private const val FIRST_TABLE = 422
    private const val NEXT_TABLE = 190
    private const val ROW = 44
    private const val KEYS = 24
    private const val TOTAL = 27
    private const val TABLE_BOTTOM = 700
    private val ink = Color.rgb(27, 44, 49)
    private val green = Color.rgb(15, 80, 66)
    private val grey = Color.rgb(72, 92, 94)
    private val pale = Color.rgb(230, 239, 234)
    private val spaces = Regex("[\\p{Cc}\\p{Cf}\\p{Z}]+")
    private val date = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm 'UTC'", Locale.FRANCE)
        .withZone(ZoneOffset.UTC)

    private data class Row(val retained: CubageSubtotal, val trial: CubageSubtotal?, val diameter: String)

    private fun range(stems: List<CubageStem>, value: (CubageStem) -> Double): String {
        fun number(n: Double) = BigDecimal.valueOf(n).stripTrailingZeros().toPlainString().replace('.', ',')
        val low = stems.minOf(value)
        val high = stems.maxOf(value)
        return if (low == high) number(low) else "${number(low)} à ${number(high)}"
    }

    /** Le nom seul ne distingue pas deux entrées homonymes du catalogue. */
    private fun rows(report: SurveyReport): List<Row> {
        val stems = report.stems.groupBy { it.species }
        require(stems.isNotEmpty() && report.decision.method.onSurvey)
        require((report.decision.trial == null) == (report.trial == null))
        require(report.trial == null || report.decision.method == ExtraMethod.ALGAN)
        fun checked(total: CubageCheckResult.Total): Map<String, CubageSubtotal> {
            val rows = total.breakdown.associateBy { it.speciesCode }
            require(total.method == report.decision.method && total.volume.isFinite())
            require(rows.size == total.breakdown.size && rows.keys == stems.keys)
            for ((code, row) in rows) {
                val trees = stems.getValue(code)
                require(row.volume.isFinite() && row.volume > 0.0 && row.count == trees.size)
                require(trees.all { it.family == row.family && it.name == row.species })
            }
            // Les tables Algan sont décimales. Les deux tarifs Douglas ne concernent qu’une essence.
            require(rows.values.sumOf { BigDecimal.valueOf(it.volume) }.toDouble() == total.volume)
            return rows
        }
        val trial = report.trial?.let(::checked)
        return checked(report.retained).map { (code, row) ->
            Row(row, trial?.getValue(code), range(stems.getValue(code)) { it.diameter })
        }
    }

    fun render(report: SurveyReport, sector: String, purpose: String): ByteArray {
        SurveyCubage.verify(report)
        val all = rows(report)
        val first = (TABLE_BOTTOM - FIRST_TABLE - KEYS - TOTAL) / ROW
        val next = (TABLE_BOTTOM - NEXT_TABLE - KEYS - TOTAL) / ROW
        val pages = listOf(all.take(first)) + all.drop(first).chunked(next)
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { index, entries ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                try {
                    val writer = Page(page.canvas, report)
                    writer.header(sector, purpose, index + 1, pages.size)
                    if (index == 0) writer.summary()
                    writer.table(entries, first = index == 0, last = index == pages.lastIndex)
                    writer.footer()
                } finally {
                    pdf.finishPage(page)
                }
            }
            return ByteArrayOutputStream().use { output -> pdf.writeTo(output); output.toByteArray() }
        } finally {
            pdf.close()
        }
    }

    private class Page(private val canvas: Canvas, private val report: SurveyReport) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val decision = report.decision
        private val method = decision.method
        private val trial = report.trial
        private val count = report.stems.size
        private val species = report.retained.breakdown.size
        private val widths = if (trial == null) intArrayOf(218, 119, 76, 110) else intArrayOf(161, 72, 48, 80, 80, 82)

        private fun band(y: Int, height: Int, color: Int) {
            paint.color = color
            canvas.drawRect(LEFT.toFloat(), y.toFloat(), RIGHT.toFloat(), (y + height).toFloat(), paint)
        }

        // Les libellés de terrain peuvent contenir des retours, des contrôles directionnels ou de longs mots.
        // Limiter le travail avant mesure, signaler toute abréviation et conserver le code botanique en dessous.
        private fun text(
            value: String, x: Int, y: Int, width: Int, size: Int = 10, bold: Boolean = false,
            color: Int = ink, right: Boolean = false, lines: Int = 1,
        ) {
            paint.color = color
            paint.textSize = size.toFloat()
            paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            val clean = value.take(512).replace(spaces, " ").trim()
            val parts = wrapPdfText(clean, width.toFloat()) { s, w -> paint.breakText(s, true, w, null) }
            parts.take(lines).forEachIndexed { index, part ->
                val label = if (index == lines - 1 && (parts.size > lines || value.length > 512)) {
                    val end = paint.breakText(part, true, width - paint.measureText("…"), null)
                    part.take(end).trimEnd { it.isWhitespace() || it.isHighSurrogate() } + "…"
                } else part
                canvas.drawText(label, x.toFloat(), (y + index * (size + 3)).toFloat(), paint)
            }
        }

        fun header(sector: String, purpose: String, page: Int, pages: Int) {
            text("GEOSYLVA    /    TECHNICIEN FORESTIER", LEFT, 38, 290, 10, true, green)
            text("Révision ${report.revision}     /     Page $page sur $pages", RIGHT, 38, 224, 9, true, grey, true)
            band(49, 2, green)
            text("Synthèse définitive de cubage", LEFT, 82, 520, 21, true)
            text(sector, LEFT, 105, 520, 11, true, green, lines = 2)
            text(purpose, LEFT, 139, 253, 10, true, grey)
            val whenConfirmed = date.format(Instant.ofEpochMilli(decision.confirmedAt))
            text("Choix confirmé le $whenConfirmed", RIGHT, 139, 263, 10, color = grey, right = true)
        }

        private fun volume(value: Double, signed: Boolean = false): String {
            val prefix = if (signed && value > 0) "+" else ""
            return prefix + String.format(Locale.FRANCE, "%.3f", value)
        }

        fun summary() {
            band(156, 66, pale)
            fun metric(x: Int, label: String, value: String) {
                text(label, x, 178, 160, 9, true, green)
                val size = if (value.length > 13) 15 else 19
                text(value, x, 206, 160, size, true, ink)
            }
            val total = report.retained.volume
            metric(49, "VOLUME RETENU", woodVolume(total))
            if (trial == null) {
                metric(226, "TIGES OBSERVÉES", count.toString())
                metric(404, "ESSENCES", species.toString())
            } else {
                metric(226, "VOLUME D’ESSAI", woodVolume(trial.volume))
                metric(404, "ÉCART AU RETENU", "${volume(trial.volume - total, true)} m³")
            }
            text(method.quantity.title, LEFT, 242, 519, 11, true)
            text("01     ${method.title}", LEFT, 277, 306, 13, true, green)
            text("Diamètres à 1,30 m confirmés", RIGHT, 277, 209, 10, color = grey, right = true)
            parameters(LEFT, "Paramètres retenus", report.retained, decision.values)
            if (trial != null) parameters(305, "Paramètres d’essai", trial, requireNotNull(decision.trial))
        }

        private fun parameters(
            x: Int, title: String, result: CubageCheckResult.Total, values: Map<CubageMeasure, String>,
        ) {
            val width = if (trial == null) 520 else 252
            text(title, x, 304, width, bold = true)
            val items = buildList {
                values[CubageMeasure.ZONE]?.let { add(result.method.options(CubageMeasure.ZONE).getValue(it)) }
                addAll(result.details)
                when (result.method) {
                    ExtraMethod.DOUGLAS_HO ->
                        add("Hauteur dominante du peuplement · ${values.getValue(CubageMeasure.HO).trim().replace('.', ',')} m")
                    ExtraMethod.DOUGLAS_HT -> {
                        val heights = range(report.stems) { requireNotNull(it.height) }
                        add("Hauteurs totales vérifiées tige par tige · $heights m")
                    }
                    else -> Unit
                }
            }
            items.forEachIndexed { i, item -> text(item, x, 324 + i * 17, width) }
            text("Source · ${result.method.source}", x, 329 + items.size * 17, width, 9, color = grey)
        }

        fun table(entries: List<Row>, first: Boolean, last: Boolean) {
            var y = if (first) FIRST_TABLE else NEXT_TABLE
            val title = if (first) "02     Volumes par essence" else "02     Volumes par essence (suite)"
            text(title, LEFT, y - 14, 288, 13, true, green)
            val counts = (if (count == 1) "1 tige" else "$count tiges") +
                (if (species == 1) "    /    1 essence" else "    /    $species essences")
            text(counts, RIGHT, y - 14, 225, 10, true, grey, true)
            band(y, KEYS, green)
            val labels = listOf("Essence", "D (cm)", "Tiges", "Retenu (m³)", "Essai (m³)", "Écart (m³)")
            widths.indices.forEach { cell(it, labels[it], y + 16, true, Color.WHITE) }
            y += KEYS
            for ((retained, alternative, diameter) in entries) {
                text(retained.species, LEFT + 6, y + 13, widths[0] - 12, 10, true, lines = 2)
                val family = if (retained.family == CubageFamily.FEUILLUS) "Feuillus" else "Résineux"
                text("$family · ${retained.speciesCode}", LEFT + 6, y + 38, widths[0] - 12, 8, color = grey)
                cell(1, diameter, y + 18, lines = 2)
                numbers(y + 23, retained.count, retained.volume, alternative?.volume, false)
                y += ROW
                band(y - 1, 1, pale)
            }
            if (last) {
                band(y, TOTAL, pale)
                cell(0, "Total du relevé", y + 17, true, green)
                numbers(y + 17, count, report.retained.volume, trial?.volume, true)
                y += TOTAL
            }
            val note = if (trial == null) "Les volumes sont arrondis après cumul."
                else "L’écart correspond au volume d’essai moins le volume retenu. Les deux volumes ne s’additionnent pas."
            text(note, LEFT, y + 19, 522, 9, color = grey)
            text(method.guide, LEFT, y + 37, 522, 9, color = grey, lines = 2)
        }

        private fun numbers(y: Int, n: Int, retained: Double, alternative: Double?, bold: Boolean) {
            cell(2, n.toString(), y, bold)
            cell(3, volume(retained), y, true, green)
            if (alternative != null) {
                cell(4, volume(alternative), y, bold)
                cell(5, volume(alternative - retained, true), y, bold)
            }
        }

        private fun cell(col: Int, label: String, y: Int, bold: Boolean = false, color: Int = ink, lines: Int = 1) {
            val x = if (col == 0) LEFT + 6 else LEFT + widths.take(col + 1).sum() - 6
            text(label, x, y, widths[col] - 12, 9, bold, color, right = col > 0, lines = lines)
        }

        fun footer() {
            band(767, 1, green)
            text("Estimation sur les seules tiges observées. Aucune extrapolation à l’hectare ni quantité payable.",
                LEFT, 786, 523, 9, true, green)
            text("Version du calcul · ${decision.version}", LEFT, 804, 280, 9, color = grey)
            text("Empreinte du relevé · ${decision.fingerprint.take(16)}", RIGHT, 804, 235, 9, color = grey, right = true)
        }
    }
}
