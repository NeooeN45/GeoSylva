package com.forestry.counter.presentation.screens.forestry

import com.forestry.counter.domain.model.Parcelle
import java.text.NumberFormat
import java.util.Locale

internal fun displayNumber(value: Double, digits: Int, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        maximumFractionDigits = digits
    }.format(value)

private val decimalForm = Regex("""[+-]?(?:\d+(?:[,.]\d*)?|[,.]\d+)""")

/** null laisse la carte proposer sa valeur. Une mesure saisie reste indépendante de la carte. */
internal data class ParcelDraft(
    val name: String, val initialSurface: String?, val surface: String?,
    val slope: String?, val altitude: String?, val aspect: String?, val access: String,
    val mode: String, val tolerance: String, val notes: String, val shape: String,
) {
    val valid get() = name.isNotBlank() &&
        number(surface, 0.0) && number(slope, 0.0) && number(altitude) && number(tolerance, 0.0, 100.0)

    fun applyTo(p: Parcelle, contourAreaHa: Double? = null): Parcelle {
        require(valid)
        return p.copy(
            name = if (name == p.name) p.name else name.trim(),
            surfaceHa = when {
                surface == initialSurface -> p.surfaceHa
                surface == null -> contourAreaHa
                else -> parcelDecimal(surface)
            },
            shape = if (shape == p.shape.orEmpty() || !p.geometrieIgnWkt.isNullOrBlank()) p.shape
                else shape.trim().ifBlank { null },
            slopePct = slope?.let(::parcelDecimal),
            altitudeM = altitude?.let(::parcelDecimal),
            aspect = if (aspect == p.aspect) p.aspect else aspect?.trim()?.ifBlank { null },
            access = if (access == p.access.orEmpty()) p.access else access.trim().ifBlank { null },
            samplingMode = if (mode == (p.samplingMode ?: "CIRCULAR")) p.samplingMode else mode,
            tolerancePct = parcelDecimal(tolerance),
            remarks = if (notes == p.remarks.orEmpty()) p.remarks else notes.trim().ifBlank { null },
        )
    }

    private fun number(raw: String?, min: Double = -Double.MAX_VALUE, max: Double = Double.MAX_VALUE): Boolean {
        if (raw.isNullOrBlank()) return true
        return decimalForm.matches(raw.trim()) && parcelDecimal(raw)?.let { it in min..max } == true
    }
}

internal fun ParcelDraft(p: Parcelle, locale: Locale): ParcelDraft {
    fun edit(n: Double) = if (n.isFinite()) displayNumber(n, 340, locale) else n.toString()
    val surface = p.surfaceHa?.let { displayNumber(it, if (it < 0.01) 4 else 2, locale) }
    return ParcelDraft(
        p.name, surface, surface, p.slopePct?.let(::edit), p.altitudeM?.let(::edit),
        p.aspect, p.access.orEmpty(), p.samplingMode ?: "CIRCULAR", p.tolerancePct?.let(::edit).orEmpty(),
        p.remarks.orEmpty(), p.shape.orEmpty(),
    )
}
