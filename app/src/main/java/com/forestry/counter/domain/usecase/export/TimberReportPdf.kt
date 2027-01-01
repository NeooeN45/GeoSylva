package com.forestry.counter.domain.usecase.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.forestry.counter.domain.calculation.*
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class TimberAnalysis(
    val sector: String, val purpose: String, val source: FamilyCubageSource, val volume: FamilyCubageResult,
    val products: List<ProductAllocation>, val quotes: Map<WoodSaleMode, SaleQuote>,
    val confirmed: Boolean, val day: LocalDate,
    // Renseignée pour le seul martelage identifié. Aucune déduction à partir du libellé traduit.
    val markingIntent: MarkingIntent? = null,
) {
    val names = source.species.associate { it.code.uppercase(Locale.ROOT) to it.name }
    val counts = source.trees.groupingBy { it.essenceCode.trim().uppercase(Locale.ROOT) }.eachCount()
    val allocated = products.fold(BigDecimal.ZERO) { total, p ->
        total + (TimberSale.decimal(p.cubicMetres) ?: BigDecimal.ZERO)
    }
    val unpriced = volume.byEssence.values.fold(BigDecimal.ZERO) { total, v -> total + TimberSale.volume(v) } - allocated
    val amounts = quotes.mapNotNull { (mode, q) ->
        TimberSale.compare(volume.byEssence, products, confirmed, q, day)?.takeIf { q.mode == mode }?.let { mode to it }
    }.toMap()
    fun label(key: String) = names[key] ?: key
}

internal fun woodMoney(n: BigDecimal): String = NumberFormat.getNumberInstance(Locale.FRANCE).apply {
    minimumFractionDigits = if (n.stripTrailingZeros().scale() > 0) 2 else 0
    maximumFractionDigits = 2
}.format(n).replace('\u202f', ' ').replace('\u00a0', ' ') + " €"
internal fun woodVolume(x: Double) = String.format(Locale.FRANCE, "%.3f m³", x)


/** A4 sur pied. Aucun prix ne figure dans le document technique transmis à un acheteur. */
internal object TimberReportPdf {
    fun render(data: TimberAnalysis, sale: Boolean): ByteArray {
        require(!sale || (data.amounts.isNotEmpty() && data.markingIntent?.allowsSale != false))
        val marked = data.markingIntent != null
        val src = data.source
        val volume = data.volume
        val expected = FamilyCubage.open(src)
        val checked = FamilyCubage.confirm(src, expected, volume.confirmations.mapValues { (_, v) ->
            FamilySelection(FamilyTariff(v.series, v.number), true)
        })
        require(checked == volume) { "Les observations ou les tarifs ont changé" }
        val lines = mutableListOf<Line>()
        fun section(title: String) { lines += Line(listOf(title), Type.HEADING) }
        fun note(text: String) { lines += Line(listOf(text), Type.NOTE) }
        fun row(vararg fields: String, kind: Type = Type.BODY) { lines += Line(fields.toList(), kind) }
        val date = data.day.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        if (!sale) {
            section("01    Méthodes retenues")
            for ((family, c) in volume.confirmations.toSortedMap()) {
                val name = if (family == CubageFamily.FEUILLUS) "Feuillus" else "Résineux"
                note("$name   /   ${c.series.label} n° ${c.number}     ·     Classes de diamètre à 1,30 m     ·     v${c.methodVersion}")
            }
            section("02    Tiges observées par classe")
            row("Essence", "Ø 1,30 m", "Tiges", "Unitaire", "Volume", kind = Type.KEYS)
            val groups = src.trees.groupBy { it.essenceCode.trim().uppercase(Locale.ROOT) }
            for ((code, trees) in groups.toSortedMap()) {
                val choice = volume.confirmations.getValue(volume.families.getValue(code))
                for ((d, items) in trees.groupBy { it.diamCm }.toSortedMap()) {
                    row(data.label(code), "${d.toInt()} cm", items.size.toString(),
                        woodVolume(volume.byTreeM3.getValue(items.first().id)),
                        woodVolume(requireNotNull(choice.series.total(choice.number, items))))
                }
                row("Sous-total", data.label(code), trees.size.toString(), "", woodVolume(volume.byEssence.getValue(code)), kind = Type.SUM)
            }
            row(if (marked) "Total marqué" else "Total sur pied", "", src.trees.size.toString(), "", woodVolume(volume.totalM3), kind = Type.SUM)
            section("03    Portée de l’estimation")
            note("Tiges observées uniquement. Aucune extrapolation à l’hectare. Totaux calculés avant arrondi.")
            data.markingIntent?.let { intent ->
                val instruction = when (intent) {
                    MarkingIntent.UNKNOWN -> "Consigne non précisée"
                    MarkingIntent.CUT -> "Marque à couper"
                    MarkingIntent.KEEP -> "Marque à conserver"
                    MarkingIntent.MIXED -> "Marques mixtes"
                }
                note("$instruction. Le total porte sur les tiges marquées et ne constate aucune coupe.")
            }
            note("Le volume sur pied ne constitue ni une réception de grumes ni une garantie de volume marchand.")
            note("J.-Y. Massenet, Tarifs de cubage, chap. 6, tableaux 3 et 5. Tarifs confirmés par l’utilisateur.")
        } else {
            section("01    Comparaison des hypothèses vendeur")
            for ((family, c) in volume.confirmations.toSortedMap()) {
                val name = if (family == CubageFamily.FEUILLUS) "Feuillus" else "Résineux"
                note("$name   /   ${c.series.label} n° ${c.number}     ·     Classes à 1,30 m     ·     v${c.methodVersion}")
            }
            row("Présentation et prix", "Brut HT", "Exploitation", "Autres frais¹", "Net HT", kind = Type.KEYS)
            for ((mode, result) in data.amounts.toSortedMap(compareBy({ it.delivery }, { it.settlement }))) {
                row(mode.nameFr(), woodMoney(result.gross), woodMoney(result.operation),
                    woodMoney(result.fees + result.other), woodMoney(result.net), kind = Type.SUM)
            }
            note("¹ Honoraires et autres charges déclarées. Net avant fiscalité. Les montants ne sont pas encaissés.")
            if (data.amounts.keys.any { it.settlement == WoodSettlement.UNIT }) {
                section("02    Quantités marchandes proposées")
                note("À l’unité    ·    ${woodVolume(data.allocated.toDouble())} ventilés    /    ${woodVolume(data.unpriced.toDouble())} non valorisés.")
                if ((data.allocated + data.unpriced).compareTo(TimberSale.volume(volume.totalM3)) != 0)
                    note("Les volumes par essence sont arrondis au millième de m³. Leur somme peut différer du total du lot.")
                if (data.unpriced.signum() > 0) note("Attention aux périmètres différents. Le prix en bloc concerne tout le lot.")
                row("Essence", "Produit", "Qualité", "Quantité", "", kind = Type.KEYS)
                for (p in data.products) row(data.label(p.species), p.product, p.grade,
                    woodVolume(requireNotNull(TimberSale.decimal(p.cubicMetres)).toDouble()), "")
                note("Quantités estimées à confirmer au tri et à la réception. Aucun coefficient automatique de qualité.")
            }
            for ((mode, amounts) in data.amounts) {
                val q = data.quotes.getValue(mode)
                section(mode.nameFr())
                val nature = if (q.origin == WoodPriceSource.QUOTATION) "Offre déclarée" else "Hypothèse"
                note("$nature    /    ${q.date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE))}    ·    ${q.reference}")
                if (mode.settlement == WoodSettlement.UNIT) {
                    row("Essence et produit", "Qualité", "Volume", "Prix / m³", "Brut HT", kind = Type.KEYS)
                    for (p in data.products) {
                        val price = q.prices.getValue(p.key)
                        val value = requireNotNull(TimberSale.line(p.cubicMetres, WoodUnit.M3, price, WoodUnit.M3))
                        row("${data.label(p.species)} · ${p.product}", p.grade, woodVolume(requireNotNull(TimberSale.decimal(p.cubicMetres)).toDouble()),
                            woodMoney(requireNotNull(TimberSale.money(price))), woodMoney(value))
                    }
                }
                val operation = if (mode.delivery == WoodDelivery.ROADSIDE) "Exploitation  ${woodMoney(amounts.operation)}     ·     " else ""
                note("${operation}Honoraires  ${woodMoney(amounts.fees)}     ·     Autres frais  ${woodMoney(amounts.other)}     ·     Net  ${woodMoney(amounts.net)}")
            }
        }
        val ink = Color.rgb(27, 44, 49)
        val accent = Color.rgb(15, 80, 66)
        val pale = Color.rgb(230, 239, 234)
        val grey = Color.rgb(79, 97, 99)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val widths = listOf(160, 92, 83, 92, 96)
        fun pieces(value: String, width: Int, size: Float, bold: Boolean): List<String> {
            paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.textSize = size
            var rest = value.replace(Regex("[\\p{Cntrl}]+"), " ").trim()
            val parts = mutableListOf<String>()
            while (rest.isNotEmpty()) {
                var n = paint.breakText(rest, true, width.toFloat(), null).coerceAtLeast(1)
                if (n < rest.length) rest.lastIndexOf(' ', n - 1).takeIf { it > n / 3 }?.let { n = it }
                parts += rest.take(n)
                rest = rest.drop(n).trimStart()
            }
            return parts
        }
        fun expand(r: Line): List<Line> {
            val blocks = r.fields.mapIndexed { i, s ->
                pieces(s, if (r.fields.size == 1) 511 else widths[i] - 12, r.kind.size, r.kind.strong)
            }
            return List(blocks.maxOf { it.size }.coerceAtLeast(1)) { j -> Line(blocks.map { it.getOrNull(j).orEmpty() }, r.kind) }
        }
        // Conserver chaque petite section sur une seule page, y compris les frais de l’offre.
        val capacity = 590
        val blocks = lines.map { expand(it) }
        val span = IntArray(lines.size)
        var height = 0
        for (i in lines.indices.reversed()) {
            height += lines[i].kind.height * blocks[i].size
            span[i] = height
            if (lines[i].kind == Type.HEADING) height = 0
        }
        val pages = mutableListOf<MutableList<Line>>(mutableListOf())
        var used = 0
        var heading: Line? = null
        var header: Line? = null
        fun append(row: Line) {
            pages.last().add(row)
            used += row.kind.height
        }
        fun nextPage() {
            pages.add(mutableListOf())
            used = 0
            heading?.let { append(Line(listOf(it.fields.first() + "   (suite)"), Type.HEADING)) }
            header?.let { append(it) }
        }
        for ((i, row) in lines.withIndex()) {
            val wrapped = blocks[i]
            val rowHeight = wrapped.size * row.kind.height
            if (row.kind == Type.HEADING) {
                heading = null
                header = null
                val minimum = if (span[i] <= capacity) span[i] else rowHeight + 80
                if (used > 0 && used + minimum > capacity) nextPage()
                heading = row
            } else {
                if (row.kind == Type.NOTE || row.kind == Type.KEYS) header = null
                // Éviter un en-tête isolé ou un total seul en haut de page.
                val tail = lines.getOrNull(i + 1)?.kind
                val reserve = when {
                    row.kind == Type.KEYS -> Type.BODY.height
                    row.kind == Type.BODY && (tail == Type.SUM || tail == Type.NOTE) ->
                        (span[i] - rowHeight).coerceAtMost(2 * Type.SUM.height)
                    else -> 0
                }
                if (used + rowHeight + reserve > capacity && used > 0) nextPage()
                if (row.kind == Type.KEYS) header = row
            }
            for (part in wrapped) {
                if (used + part.kind.height > capacity) nextPage()
                append(part)
            }
        }
        val output = ByteArrayOutputStream()
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { index, rows ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                val c = page.canvas
                fun text(v: String, x: Int, y: Int, size: Float = 9f, bold: Boolean = false, color: Int = ink, right: Boolean = false) {
                    paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    paint.textSize = size
                    paint.color = color
                    paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
                    c.drawText(v, x.toFloat(), y.toFloat(), paint)
                }
                fun band(y: Int, h: Int, color: Int) {
                    paint.color = color
                    c.drawRect(36f, y.toFloat(), 559f, (y + h).toFloat(), paint)
                }
                text("GEOSYLVA    /    TECHNICIEN FORESTIER", 36, 39, 10f, true, accent)
                text("$date     ·     R${src.session.revisionNumber}     /     ${index + 1} sur ${pages.size}", 559, 39, 9f, true, grey, true)
                band(50, 2, accent)
                text(if (sale) "Simulation de vente des bois" else "Bordereau estimatif de cubage", 36, 82, 20f, true)
                val sector = pieces(data.sector, 519, 11f, true)
                sector.take(3).forEachIndexed { j, s ->
                    text(if (j == 2 && sector.size > 3) s.dropLast(2) + "…" else s, 36, 104 + j * 13, 11f, true, accent)
                }
                val status = if (src.snapshot != null) "Recalcul sur révision clôturée" else "Relevé en cours"
                val count = if (src.trees.size == 1) "1 tige" else "${src.trees.size} tiges"
                val label = if (marked) "Volume marqué" else "Volume sur pied"
                text("${data.purpose}    ·    $status    ·    $count    ·    $label ${woodVolume(volume.totalM3)}", 36, 149, 10f, false, grey)
                var y = 161
                for ((cells, kind) in rows) {
                    when (kind) {
                        Type.SUM -> band(y, kind.height, pale)
                        Type.KEYS -> band(y, kind.height, accent)
                        Type.BODY -> band(y + kind.height - 1, 1, pale)
                        else -> Unit
                    }
                    var x = 36
                    cells.forEachIndexed { j, v ->
                        val right = j >= 2
                        text(v, if (right) x + widths[j] - 6 else x + 6, y + kind.height - 6, kind.size, kind.strong,
                            when (kind) { Type.KEYS -> Color.WHITE; Type.HEADING -> accent; Type.NOTE -> grey; else -> ink }, right)
                        x += widths[j]
                    }
                    y += kind.height
                }
                band(764, 1, accent)
                text(if (sale) "CONFIDENTIEL    /    Aide à la décision du vendeur, hors taxes, sans valeur contractuelle."
                    else "ESTIMATION    /    Classes de diamètre sur pied. Le cubage de réception reste distinct.", 36, 782, 9f, true, accent)
                text("Empreinte des observations    ·    ${volume.sourceFingerprint}", 36, 798, 8f, false, grey)
                pdf.finishPage(page)
            }
            pdf.writeTo(output)
        } finally { pdf.close() }
        return output.toByteArray()
    }

    private fun WoodSaleMode.nameFr() =
        (if (delivery == WoodDelivery.STANDING) "Sur pied" else "Bord de route") +
            if (settlement == WoodSettlement.BLOCK) " · En bloc" else " · À l’unité"
    private enum class Type(val size: Float, val height: Int, val strong: Boolean) {
        HEADING(11f, 24, true), KEYS(9f, 18, true), SUM(9f, 18, true), BODY(9f, 17, false), NOTE(9f, 16, false)
    }
    private data class Line(val fields: List<String>, val kind: Type)
}
