package com.forestry.counter.domain.model

import java.util.Locale

/** Le numéro appartient au dossier de terrain et ne dépend jamais de sa position dans une liste. */
internal object PlotNumbering {
    private val suffix = Regex("""(?:^|\s)([0-9]+)$""")
    private val standard = Regex("""(?:(?:placette|plot)\s+)?[0-9]+""", RegexOption.IGNORE_CASE)

    fun number(name: String?): Long? = name?.trim()?.let { suffix.find(it) }
        ?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it > 0 }

    /** Un nom libre conserve le numéro de terrain, un suffixe saisi permet de le corriger. */
    fun editedName(previous: String?, input: String?): String? {
        val proposed = input?.trim()?.takeIf { it.isNotEmpty() }
        val existing = number(previous) ?: return proposed
        return when {
            proposed == null -> previous
            number(proposed) != null -> proposed
            else -> "$proposed $existing"
        }
    }

    fun nextNames(names: Iterable<String?>): Long {
        val maximum = names.maxOfOrNull { number(it) ?: 0L } ?: 0L
        if (maximum <= Long.MAX_VALUE - 500L) return maximum + 1
        // Une importation peut employer des identifiants à la limite du type Long.
        // Dans ce seul cas, chercher un intervalle libre pour un lot entier, sans déborder.
        var upper = Long.MAX_VALUE
        for (used in names.mapNotNull(::number).sortedDescending()) {
            if (upper - used >= 500L) return used + 1
            upper = used - 1
        }
        check(upper >= 500L)
        return 1L
    }

    fun next(rows: List<Placette>, parcelId: String): Long = nextNames(
        rows.filter { it.parcelleId == parcelId && it.type != "ENTIRE_PARCEL" }.map { it.name }
    )

    fun isStandard(name: String?) = name != null && standard.matches(name.trim()) && number(name) != null

    private data class Key(val plot: Placette, val prefix: String, val ordinal: Long)

    private fun key(plot: Placette): Key {
        val name = plot.name.orEmpty().trim()
        val ordinal = number(name)
        val base = when {
            isStandard(name) -> "placette"
            ordinal != null -> name.replace(suffix, "").trimEnd().lowercase(Locale.ROOT)
            else -> name.lowercase(Locale.ROOT)
        }
        return Key(plot, base, ordinal ?: 0L)
    }

    private fun order(rows: List<Placette>, byDate: Boolean): List<Placette> {
        val byName = compareBy<Key> { it.prefix }.thenBy { it.ordinal }
            .thenBy { it.plot.createdAt }.thenBy { it.plot.id }
        val comparator = if (byDate) compareByDescending<Key> { it.plot.updatedAt }.then(byName) else byName
        return rows.map(::key).sortedWith(comparator).map { it.plot }
    }

    fun partitions(rows: List<Placette>, byDate: Boolean = false): Pair<List<Placette>, List<Placette>> {
        val (whole, points) = rows.filter { it.deletedAt == null }.partition { it.type == "ENTIRE_PARCEL" }
        return order(whole, byDate = true) to order(points, byDate)
    }

    fun sorted(rows: List<Placette>, byDate: Boolean = false) = partitions(rows, byDate).second
}

internal class PlotNumberConflict(val nextNumber: Long) : IllegalStateException("PLOT_NUMBER_CHANGED")
