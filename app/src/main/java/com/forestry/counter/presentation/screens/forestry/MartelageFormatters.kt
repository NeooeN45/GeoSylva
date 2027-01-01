package com.forestry.counter.presentation.screens.forestry

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import com.forestry.counter.presentation.utils.NumberFormatter
import kotlin.math.abs

// Helpers de formatage simples, uniquement pour l'affichage
internal fun formatVolume(v: Double): String {
    val a = abs(v)
    val decimals = when {
        a < 10.0 -> 3
        a < 100.0 -> 2
        else -> 1
    }
    return NumberFormatter.decimal(v, decimals)
}

internal fun formatG(g: Double): String = NumberFormatter.decimal(g, 2)

internal fun formatMoney(v: Double?, placeholder: String, euroSymbol: String): String =
    v?.let { "${NumberFormatter.decimal(it, 0)} $euroSymbol" } ?: placeholder

internal fun formatPrice(p: Double?, placeholder: String): String =
    p?.let { NumberFormatter.decimal(it, 0) } ?: placeholder

internal fun formatIntPerHa(nPerHa: Double): String = NumberFormatter.decimal(nPerHa, 0)

internal fun formatDiameter(dm: Double?, placeholder: String): String =
    dm?.let { NumberFormatter.decimal(it, 1) } ?: placeholder

internal fun formatHeight(h: Double?, placeholder: String): String =
    h?.let { NumberFormatter.decimal(it, 1) } ?: placeholder

internal fun essenceTintColor(
    essenceCode: String,
    essences: List<com.forestry.counter.domain.model.Essence>
): Color? {
    val hex = essences.firstOrNull { it.code == essenceCode }?.colorHex
    if (hex.isNullOrBlank()) return null
    return try {
        Color(AndroidColor.parseColor(hex))
    } catch (_: Throwable) {
        null
    }
}
