package com.forestry.counter.presentation.screens.forestry

import androidx.annotation.DrawableRes
import com.forestry.counter.R
import com.forestry.counter.domain.location.ParcelGeometry
import com.forestry.counter.domain.model.Foret
import java.text.Normalizer
import java.util.Locale

internal data class ForestDepartment(val code: String, val name: String)

/** Les anciens dossiers acceptaient du texte libre. Seules les correspondances entières comptent. */
internal class ForestDepartments(names: Map<String, String>) {
    private val accents = Regex("\\p{M}+")
    private val separators = Regex("[-\\s·()’'–—:]+")
    private fun key(text: String): String = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accents, "").replace(separators, " ").trim()

    private val aliases = buildMap {
        for ((code, name) in names) {
            val department = ForestDepartment(code, name)
            val label = key(name)
            val id = code.lowercase(Locale.ROOT)
            put(id, department)
            if (id.startsWith('0')) put(id.drop(1), department)
            put("department $id", department)
            put(label, department)
            put("$id $label", department)
            put("$label $id", department)
        }
    }

    fun resolve(raw: String?): ForestDepartment? {
        val text = raw?.trim()?.takeUnless { it.isEmpty() || it.startsWith('-') } ?: return null
        return aliases[key(text)]
    }
}

internal data class ForestListEntry(
    val id: String,
    val name: String,
    val areaHa: Double?,
    val source: String?,
    val department: ForestDepartment?,
    val rawDepartment: String? = null,
)

internal fun forestListEntries(
    forests: List<Foret>,
    departments: ForestDepartments,
    canRead: (String) -> Boolean = { true },
): List<ForestListEntry> = forests.asSequence()
    .filter { it.deletedAt == null && canRead(it.foretId) }
    .map { forest ->
        ForestListEntry(
            id = forest.foretId,
            name = forest.nom,
            areaHa = forest.shape?.let { shape ->
                try {
                    ParcelGeometry.fromWkt(shape).areaSquareMetres / 10_000.0
                } catch (_: IllegalArgumentException) {
                    null
                }
            },
            source = forest.sourceForestDataset?.takeIf(String::isNotBlank) ?: forest.source?.takeIf(String::isNotBlank),
            department = departments.resolve(forest.departement),
            rawDepartment = forest.departement?.trim()?.takeIf(String::isNotEmpty),
        )
    }.sortedBy { it.name.lowercase(Locale.ROOT) }.toList()

/** Un vote par dossier visible. L’ordre de lecture et les surfaces n’interviennent jamais. */
internal fun leadingDepartment(entries: List<ForestListEntry>, previous: String?): String? {
    val counts = entries.asSequence().mapNotNull { it.department?.code }.groupingBy { it }.eachCount()
    val maximum = counts.values.maxOrNull() ?: return null
    if (previous != null && counts[previous] == maximum) return previous
    return counts.entries.singleOrNull { it.value == maximum }?.key
}

@DrawableRes
internal fun forestBackground(department: String?): Int = when (department) {
    "24" -> R.drawable.diagnostics_foret_perigord
    "35" -> R.drawable.forets_ille_et_vilaine
    "88" -> R.drawable.forets_vosges
    else -> R.drawable.forest_background
}
