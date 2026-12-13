package com.forestry.counter.domain.usecase.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.forestry.counter.domain.diagnostic.*
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Rapport autonome A4. Les heures de terrain sont restituées dans un fuseau explicite. */
internal object DeperisPdf {
    fun render(seal: DeperisSeal, records: List<DeperisRecord>): ByteArray {
        require(records.isNotEmpty() && records.all { it.tree.visitId == seal.visitId })
        require(deperisDigest(seal.scope, records) == seal.hash)
        val rows = records.sortedWith(compareBy({ it.observedAt }, { it.observationId }))
        val date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).apply {
            timeZone = TimeZone.getTimeZone("Europe/Paris")
        }
        val stats = Deperis.summary(rows.map { it.tree.grade })
        val located = rows.count { it.position != null }
        val green = Color.rgb(16, 82, 63)
        val ink = Color.rgb(23, 45, 37)
        val muted = Color.rgb(67, 87, 77)
        val pale = Color.rgb(234, 241, 234)
        val paints = listOf("#0C553A", "#307947", "#587723", "#AD5505", "#BD401E", "#932733", "#454743")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pageSize = 14
        val bySpecies = rows.groupBy { it.speciesCode }.toSortedMap().values.toList()
        val speciesPages = bySpecies.chunked(13)
        val tables = rows.chunked(pageSize)
        val total = speciesPages.size + tables.size
        val document = PdfDocument()
        return try {
            repeat(total) { index ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                val canvas = page.canvas
                fun box(x: Int, y: Int, width: Int, height: Int, color: Int) {
                    paint.color = color
                    canvas.drawRoundRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat(), 6f, 6f, paint)
                }
                fun text(value: String, x: Int, y: Int, width: Int, size: Int = 10, bold: Boolean = false, color: Int = ink) {
                    paint.color = color
                    paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    paint.textSize = size.toFloat()
                    val label = value.replace(Regex("[\\n\\r\\t]"), " ")
                    while (paint.textSize > 8f && paint.measureText(label) > width) paint.textSize -= .5f
                    val display = if (paint.measureText(label) <= width) label else
                        label.take(paint.breakText(label, true, width - paint.measureText("…"), null)) + "…"
                    canvas.drawText(display, x.toFloat(), y.toFloat(), paint)
                }
                text("GeoSylva   /   DIAGNOSTICS FORESTIERS", 34, 37, 365, 11, true, green)
                text("DEPERIS    ·    ${index + 1} / $total", 455, 37, 110, 11, true, green)
                val first = index < speciesPages.size
                text(if (first) "État des houppiers" else "Registre des arbres", 34, 78, 526, 27, true)
                text(seal.scope, 34, 102, 526, 13, true, green)
                text("Visite du ${date.format(Date(rows.first().observedAt))}     ·     Clôture le ${date.format(Date(seal.closedAt))}     ·     Paris",
                    34, 121, 526, 10, false, muted)
                if (first) {
                    val indicators = listOf("Observés" to rows.size, "Vivants notés" to stats.living, "Morts" to stats.dead, "Localisés" to located)
                    indicators.forEachIndexed { n, (name, count) ->
                        val x = 34 + n * 133
                        box(x, 142, 126, 62, pale)
                        text(name, x + 12, 161, 100, 10, true, green)
                        text(count.toString(), x + 12, 191, 100, 22, true, green)
                    }
                    text("Répartition des classes", 34, 235, 526, 15, true)
                    DeperisGrade.entries.forEachIndexed { n, grade ->
                        val x = 34 + n * 76
                        box(x, 247, 70, 38, Color.parseColor(paints[n]))
                        val name = if (grade == DeperisGrade.MORT) "Mort" else grade.name
                        text("$name   ${rows.count { it.tree.grade == grade }}", x + 10, 271, 57, 13, true, Color.WHITE)
                    }
                    box(34, 301, 526, 60, Color.rgb(255, 235, 211))
                    text("Dégradés (D à F)    ${stats.degraded} sur ${stats.living} vivants", 46, 325, 360, 14, true)
                    text("Dont très dégradés (E et F)    ${stats.severelyDegraded}", 46, 346, 355)
                    text(stats.degradedPercent?.let { String.format(Locale.FRANCE, "%.1f %%", it) } ?: "n.d.", 445, 341, 108, 23, true, Color.rgb(148, 66, 12))
                    text("Par essence", 34, 391, 526, 15, true)
                    box(34, 400, 526, 24, green)
                    val x = listOf(44, 250, 320, 388, 453, 508)
                    listOf("Essence", "Total", "Vivants", "D à F", "E et F", "Morts").forEachIndexed { n, name ->
                        text(name, x[n], 416, if (n == 0) 197 else 52, 10, true, Color.WHITE)
                    }
                    speciesPages[index].forEachIndexed { n, group ->
                        val s = Deperis.summary(group.map { it.tree.grade })
                        val y = 441 + n * 19
                        if (n % 2 == 0) box(34, y - 13, 526, 18, pale)
                        text(group.first().tree.species, 44, y, 197)
                        listOf(group.size, s.living, s.degraded, s.severelyDegraded, s.dead).forEachIndexed { j, v ->
                            text(v.toString(), x[j + 1], y, 45)
                        }
                    }
                    // Croquis local en projection équirectangulaire, sans fond distant ni contour inventé.
                    val points = rows.filter { it.position != null }
                    if (index == 0 && speciesPages.first().size <= 4 && points.isNotEmpty()) {
                        val west = points.minOf { requireNotNull(it.position).longitude }
                        val east = points.maxOf { requireNotNull(it.position).longitude }
                        val north = points.maxOf { requireNotNull(it.position).latitude }
                        val south = points.minOf { requireNotNull(it.position).latitude }
                        val mid = (north + south) / 2
                        val longitudeScale = kotlin.math.cos(Math.toRadians(mid))
                        val spanX = (east - west) * longitudeScale
                        val spanY = north - south
                        val scale = maxOf(spanX / 212.0, spanY / 102.0)
                        if (scale > 0.0 && east - west < 1.0 && north - south < 1.0 && kotlin.math.abs(mid) < 85) {
                            text("Répartition spatiale", 34, 533, 280, 13, true, green)
                            box(34, 545, 262, 134, pale)
                            text("N ↑", 270, 561, 23, 10, true, green)
                            points.forEach { row ->
                                val p = requireNotNull(row.position)
                                val pointX = (165 + (p.longitude - (west + east) / 2) * longitudeScale / scale).toFloat()
                                val y = (612 - (p.latitude - mid) / scale).toFloat()
                                paint.color = Color.WHITE
                                canvas.drawCircle(pointX, y, 6f, paint)
                                paint.color = Color.parseColor(paints[row.tree.grade.ordinal])
                                canvas.drawCircle(pointX, y, 4.5f, paint)
                            }
                            text("Points GPS du relevé", 314, 570, 244, 12, true, green)
                            text("$located sur ${rows.size} arbres localisés", 314, 594, 244, 11, true)
                            text("Une couleur par classe. Plusieurs observations", 314, 618, 244)
                            text("peuvent se superposer sur ce croquis.", 314, 633, 244)
                            text("Consulter le registre pour les positions et la", 314, 653, 244, 9, false, muted)
                            text("carte de la visite pour sélectionner un arbre.", 314, 665, 244, 9, false, muted)
                        } else {
                            box(34, 542, 526, 85, pale)
                            text("Couverture GPS   ·   $located / ${rows.size}", 48, 567, 482, 13, true, green)
                            text("Les positions disponibles figurent dans le registre. Aucun emplacement n’est estimé.", 48, 589, 490)
                            text("La précision sous couvert dépend des conditions de réception au pied de l’arbre.", 48, 606, 490)
                        }
                    }
                    text("Lecture du bilan", 34, 700, 526, 12, true, green)
                    text("Le pourcentage porte sur les seuls arbres vivants notés. Les arbres morts sont dénombrés à part.", 34, 718, 526)
                    text("Aucune extrapolation au peuplement. La classe décrit le houppier au jour de la visite.", 34, 734, 526)
                    text("Source méthodologique  ·  Département de la santé des forêts, fiches DEPERIS par essence.", 34, 751, 526, 9, false, muted)
                } else {
                    val group = tables[index - speciesPages.size]
                    box(34, 143, 526, 24, green)
                    val xs = listOf(43, 133, 308, 353, 407, 457)
                    listOf("Repère", "Essence", "MB", "MR/MA", "Classe", "Précision GPS").forEachIndexed { n, name ->
                        text(name, xs[n], 159, if (n == 5) 100 else 56, 10, true, Color.WHITE)
                    }
                    group.forEachIndexed { n, row ->
                        val y = 185 + 39 * n
                        if (n % 2 == 0) box(34, y - 14, 526, 37, pale)
                        text(row.tree.tag, 43, y, 85, 10, true)
                        text(row.tree.species, 133, y, 170)
                        text(row.branches.toString(), 308, y, 38)
                        text("${row.criterion} ${row.loss}", 353, y, 49)
                        text(row.tree.grade.name, 407, y, 46, 11, true, Color.parseColor(paints[row.tree.grade.ordinal]))
                        val p = row.position
                        text(p?.let { String.format(Locale.FRANCE, "± %.1f m", it.accuracyM) } ?: "Non localisé", 457, y, 97)
                        val coordinates = p?.let { String.format(Locale.ROOT, "WGS84   %.6f   %.6f", it.latitude, it.longitude) } ?: "Position absente"
                        text("${date.format(Date(row.observedAt))}     ·     $coordinates     ·     ${row.speciesCode}     ·     ${row.observationId.take(8)}", 43, y + 15, 505, 9, false, muted)
                    }
                    text("MB   Mortalité des branches     ·     MR   Manque de ramification     ·     MA   Manque d’aiguilles", 34, 733, 526, 10, true, green)
                    text("Coordonnées en degrés décimaux, latitude puis longitude. La précision est celle annoncée par le téléphone.", 34, 751, 526, 9)
                }
                text("Visite   ${seal.visitId}    ·    ${Deperis.PROTOCOL}", 34, 785, 526, 9, true, green)
                text("SHA-256 des observations   ${seal.hash}", 34, 801, 526, 9, false, muted)
                document.finishPage(page)
            }
            ByteArrayOutputStream().use { output -> document.writeTo(output); output.toByteArray() }
        } finally {
            document.close()
        }
    }
}
