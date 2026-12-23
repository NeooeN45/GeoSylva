package com.forestry.counter.domain.usecase.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.forestry.counter.domain.model.station.StationObservation
import com.forestry.counter.domain.usecase.station.stationReport

/** Fiche descriptive paginée. Les photos demeurent dans le dossier, sans URI dans le PDF. */
internal fun exportStationSurvey(context: Context, uri: Uri, obs: StationObservation, parcel: String) {
    val green = Color.rgb(19,81,58)
    val black = Color.rgb(29,48,41)
    val muted = Color.rgb(71,92,80)
    val tint = Color.rgb(232,242,235)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val document = PdfDocument()
    try {
        var page: PdfDocument.Page? = null
        var n = 0
        var y = 0f
        fun text(value: String,x: Float,top: Float,size: Float,color: Int,bold: Boolean = false) {
            paint.apply { this.color = color; textSize = size; isFakeBoldText = bold }
            requireNotNull(page).canvas.drawText(value,x,top,paint)
        }
        fun next() {
            page?.let(document::finishPage)
            n++
            page = document.startPage(PdfDocument.PageInfo.Builder(595,842,n).create())
            paint.color = green
            val c = requireNotNull(page).canvas
            c.drawRect(0f,0f,595f,80f,paint)
            text("GeoSylva   /   TECHNICIEN",36f,27f,10f,Color.WHITE,true)
            text("Diagnostic stationnel",36f,58f,21f,Color.WHITE,true)
            text(if (obs.isDraft) "BROUILLON" else "FICHE DE TERRAIN",440f,56f,11f,Color.WHITE,true)
            paint.apply { textSize = 11f; isFakeBoldText = true }
            val count = paint.breakText(parcel,true,500f,null)
            text(if (count < parcel.length) parcel.take(count)+"…" else parcel,36f,101f,11f,green,true)
            text("Relevé  ${obs.id}   ·   v${obs.version}",36f,815f,9f,muted)
            text("Page $n",505f,815f,9f,muted)
            y = 115f
        }
        fun linesFor(values: List<String>): List<String> = buildList {
            paint.apply { textSize = 11f; isFakeBoldText = false }
            for (value in values) for (part in value.lineSequence()) {
                var start = 0
                while (start < part.length) {
                    val count = paint.breakText(part,start,part.length,true,500f,null).coerceAtLeast(1)
                    val end = (start+count).coerceAtMost(part.length)
                    val cut = if (end == part.length) end else part.lastIndexOf(' ',end).takeIf { it > start } ?: end
                    add(part.substring(start,cut))
                    start = cut
                    while (start < part.length && part[start].isWhitespace()) start++
                }
            }
        }
        fun heading(title: String) {
            paint.color = tint
            requireNotNull(page).canvas.drawRect(36f,y,559f,y+24f,paint)
            text(title,45f,y+16f,12f,green,true)
            y += 41f
        }
        try {
            next()
            for ((title,values) in obs.stationReport()) {
                val rows = linesFor(values)
                // Conserver les horizons et les mesures réunis si la rubrique tient sur une page.
                val height = 41f + (rows.size-1).coerceAtLeast(0)*16f
                if (y + height > 786f && (height <= 671f || y > 725f)) next()
                heading(title)
                for (line in rows) {
                    if (y > 786f) {
                        next()
                        heading("$title (suite)")
                    }
                    text(line,46f,y,11f,black)
                    y += 16f
                }
                y += 9f
            }
        } finally { page?.let(document::finishPage) }
        requireNotNull(context.contentResolver.openOutputStream(uri)).use(document::writeTo)
    } finally { document.close() }
}
