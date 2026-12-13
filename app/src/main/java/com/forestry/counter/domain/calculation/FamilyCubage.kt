package com.forestry.counter.domain.calculation

import com.forestry.counter.domain.model.Essence
import com.forestry.counter.domain.model.InventaireSession
import com.forestry.counter.domain.model.MartelageSnapshotCodec
import com.forestry.counter.domain.model.MartelageSnapshotFingerprint
import com.forestry.counter.domain.model.MartelageSnapshotV1
import com.forestry.counter.domain.model.MartelageStates
import com.forestry.counter.domain.model.Parcelle
import com.forestry.counter.domain.model.Placette
import com.forestry.counter.domain.model.Tige
import java.util.Collections
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class CubageFamily { FEUILLUS, RESINEUX }

@Serializable
data class FamilyTariff(val series: SchaefferSeries, val number: Int) {
    val valid: Boolean get() = number in 1..20
}

@Serializable
data class FamilyTariffMemory(val last: FamilyTariff? = null, val default: FamilyTariff? = null) {
    val suggested: FamilyTariff? get() = default ?: last
}

enum class DefaultAction { KEEP, SET, CLEAR }

data class FamilySelection(
    val tariff: FamilyTariff,
    val classesAt130Confirmed: Boolean,
    val defaultAction: DefaultAction = DefaultAction.KEEP,
) {
    fun remember(previous: FamilyTariffMemory) = FamilyTariffMemory(tariff, when (defaultAction) {
        DefaultAction.KEEP -> previous.default
        DefaultAction.SET -> tariff
        DefaultAction.CLEAR -> null
    })
}

/** Le relevé entier de la session sur une placette. Le catalogue peut contenir d'autres essences. */
data class FamilyCubageSource(
    val parcel: Parcelle,
    val plot: Placette,
    val session: InventaireSession,
    val trees: List<Tige>,
    val species: List<Essence>,
    val snapshot: MartelageSnapshotV1? = null,
)

enum class FamilyCubageIssue {
    INACTIVE_SESSION, INVALID_SCOPE, NO_TREES, INVALID_TREE, UNKNOWN_SPECIES_FAMILY,
    DIAMETER_OUTSIDE_CLASSES, INVALID_SOURCE, INVALID_ARCHIVE,
}

data class FamilyPrompt(
    val count: Int,
    val memory: FamilyTariffMemory,
    val speciesNames: List<String>,
    val speciesCode: String?,
    val diameters: Map<Int, Int>,
) {
    /** Le volume d’essai utilise les classes validées du relevé. Aucune attestation ni écriture. */
    fun preview(tariff: FamilyTariff?): Double? {
        if (tariff == null || !tariff.valid) return null
        return tariff.series.totalByClass(tariff.number, diameters)
    }
}

internal data class FamilySourceStamp(
    val fingerprint: String,
    val sessionId: String,
    val campaignId: String?,
    val revisionNumber: Int,
    val sessionVersion: Int,
    val closedAt: Long?,
    val names: Map<String, String>,
    val families: Map<String, CubageFamily>,
    val speciesVersions: Map<String, Int>,
)

/** Un rappel de choix, jamais un consentement, même si les deux tarifs ont un défaut. */
class FamilyCubageOpening internal constructor(
    val groups: Map<CubageFamily, FamilyPrompt>,
    val issue: FamilyCubageIssue?,
    internal val stamp: FamilySourceStamp?,
    internal val survey: CubageSurvey? = null,
    internal val sourceFingerprint: String? = stamp?.fingerprint,
) {
    /** Une seule famille sans choix suffit à suspendre le total de la placette. */
    fun preview(tariffs: Map<CubageFamily, FamilyTariff?>): Double? {
        if (issue != null || stamp == null || groups.isEmpty() || tariffs.keys != groups.keys) return null
        var total = 0.0
        for ((family, group) in groups) total += group.preview(tariffs[family]) ?: return null
        return total
    }
}

/** Volumes des seules tiges observées. Aucune conversion en volume payable ou en m³/ha. */
data class FamilyCubageResult(
    val totalM3: Double,
    val byEssence: Map<String, Double>,
    val byTreeM3: Map<String, Double>,
    val confirmations: Map<CubageFamily, ClassTariffConfirmation>,
    val sourceFingerprint: String,
    val isArchivedAnalysis: Boolean,
    val campaignId: String?,
    val revisionNumber: Int,
    val speciesVersions: Map<String, Int>,
    val families: Map<String, CubageFamily>,
)

object FamilyCubage {
    private fun code(value: String) = value.trim().uppercase(Locale.ROOT)

    // Tige.categorie décrit notamment les arbres particuliers, pas la famille botanique.
    private fun family(essence: Essence) = when (essence.categorie?.trim()?.lowercase(Locale.ROOT)) {
        "feuillu", "feuillus" -> CubageFamily.FEUILLUS
        "résineux", "resineux", "conifère", "conifères" -> CubageFamily.RESINEUX
        else -> null
    }

    private fun blocked(issue: FamilyCubageIssue) = FamilyCubageOpening(emptyMap(), issue, null)

    /** La simulation sur révision est en lecture seule. La V1 sans placette reste consultable en l'état. */
    private fun validArchive(source: FamilyCubageSource, fingerprint: String): Boolean {
        val snapshot = source.snapshot ?: return false
        val calculation = snapshot.calculation ?: return false
        val session = source.session
        val stored = session.closedSnapshotJson ?: return false
        if (snapshot.schemaVersion != 2 || snapshot.sessionId != session.sessionId ||
            snapshot.campaignId != session.campaignId || snapshot.previousSessionId != session.previousSessionId ||
            snapshot.revisionNumber != session.revisionNumber || snapshot.startedAt != session.dateDebut ||
            snapshot.closedAt != session.dateFin || snapshot.activeDurationMs != session.activeDurationMs ||
            snapshot.parcelle != source.parcel || snapshot.placettes.singleOrNull() != source.plot ||
            snapshot.tiges != source.trees || calculation.sourceFingerprint != fingerprint
        ) return false
        return try {
            val saved = Json.decodeFromJsonElement(SynthesisReport.serializer(), calculation.results)
            saved.schemaVersion == 1 && saved.sessionId == snapshot.sessionId && saved.parcelId == snapshot.parcelleId &&
                saved.selectedPlotId == snapshot.placetteId && saved.campaignId == snapshot.campaignId &&
                saved.revisionNumber == snapshot.revisionNumber && saved.engineVersion == calculation.engineVersion &&
                saved.generatedAt == calculation.generatedAt && saved.observationCount == source.trees.size &&
                MartelageSnapshotCodec.decode(stored) == snapshot
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    fun open(
        source: FamilyCubageSource,
        memory: Map<CubageFamily, FamilyTariffMemory> = emptyMap(),
    ): FamilyCubageOpening {
        val (parcel, plot, session, trees, species) = source
        val closed = session.martelageState == MartelageStates.CLOSED
        if (session.typeSession != MartelageStates.TYPE || session.deletedAt != null ||
            (!closed && (session.martelageState !in MartelageStates.ACTIVE || source.snapshot != null ||
                session.dateFin != null || session.closedSnapshotJson != null))
        ) return blocked(FamilyCubageIssue.INACTIVE_SESSION)
        if (parcel.id.isBlank() || plot.id.isBlank() || session.sessionId.isBlank() ||
            session.revisionNumber < 1 || session.version < 1 || session.placetteId != plot.id ||
            session.parcelleId != parcel.id || plot.parcelleId != parcel.id ||
            parcel.deletedAt != null || plot.deletedAt != null
        ) return blocked(FamilyCubageIssue.INVALID_SCOPE)
        if (trees.isEmpty()) return blocked(FamilyCubageIssue.NO_TREES)
        val catalog = species.filter { it.deletedAt == null }.groupBy { code(it.code) }
        val ids = HashSet<String>()
        val families = mutableMapOf<String, CubageFamily>()
        val versions = mutableMapOf<String, Int>()
        val names = mutableMapOf<String, String>()
        val classes = mutableMapOf<CubageFamily, MutableMap<Int, Int>>()
        var outsideSchaeffer = false
        for (tree in trees) {
            if (tree.id.isBlank() || !ids.add(tree.id) || tree.version < 1 || tree.deletedAt != null ||
                tree.parcelleId != parcel.id || tree.placetteId != plot.id || tree.sessionId != session.sessionId ||
                tree.essenceCode.isBlank()
            ) return blocked(FamilyCubageIssue.INVALID_TREE)
            if (!tree.diamCm.isFinite() || tree.diamCm <= 0.0) return blocked(FamilyCubageIssue.DIAMETER_OUTSIDE_CLASSES)
            if (!SchaefferSeries.accepts(tree.diamCm)) outsideSchaeffer = true
            val key = code(tree.essenceCode)
            val group = families.getOrPut(key) {
                val row = catalog[key]?.singleOrNull()?.takeIf { it.version >= 1 }
                    ?: return blocked(FamilyCubageIssue.UNKNOWN_SPECIES_FAMILY)
                versions[key] = row.version
                names[key] = row.name.trim().ifBlank { key }
                family(row) ?: return blocked(FamilyCubageIssue.UNKNOWN_SPECIES_FAMILY)
            }
            if (key == "DOUGLAS_VERT" && group != CubageFamily.RESINEUX) {
                return blocked(FamilyCubageIssue.UNKNOWN_SPECIES_FAMILY)
            }
            if (outsideSchaeffer) continue
            val diameters = classes.getOrPut(group) { sortedMapOf() }
            val diameter = tree.diamCm.toInt()
            diameters[diameter] = diameters.getOrDefault(diameter, 0) + 1
        }
        val fingerprint = try {
            MartelageSnapshotFingerprint.compute(parcel, listOf(plot), trees)
        } catch (_: IllegalArgumentException) {
            return blocked(FamilyCubageIssue.INVALID_SOURCE)
        }
        if (closed && !validArchive(source, fingerprint)) return blocked(FamilyCubageIssue.INVALID_ARCHIVE)
        // Les autres méthodes peuvent accepter une mesure continue ou une classe supérieure à D100.
        // La portée, le catalogue, les doublons et l'archive sont vérifiés avant de leur ouvrir les tiges.
        val survey = CubageSurvey(parcel.codeInseeCommune, trees.map { tree ->
            val key = code(tree.essenceCode)
            CubageStem(tree.id, families.getValue(key), key, names.getValue(key), tree.diamCm, tree.hauteurM, tree.numero)
        })
        if (outsideSchaeffer) return FamilyCubageOpening(emptyMap(), FamilyCubageIssue.DIAMETER_OUTSIDE_CLASSES, null, survey, fingerprint)
        val prompts = CubageFamily.entries.filter { it in classes }.associateWith { group ->
            val previous = memory[group]
            val diameters = classes.getValue(group)
            val groupNames = names.filterKeys { families[it] == group }
            FamilyPrompt(diameters.values.sum(), FamilyTariffMemory(
                previous?.last?.takeIf { it.valid }, previous?.default?.takeIf { it.valid },
            ), groupNames.values.sorted(), groupNames.keys.singleOrNull(), Collections.unmodifiableMap(diameters))
        }
        val stamp = FamilySourceStamp(fingerprint, session.sessionId, session.campaignId,
            session.revisionNumber, session.version, session.dateFin, names, Collections.unmodifiableMap(families),
            Collections.unmodifiableMap(versions))
        return FamilyCubageOpening(Collections.unmodifiableMap(prompts), null, stamp, survey)
    }

    /** Refuse un consentement périmé, toute famille manquante ou surnuméraire et tout total partiel. */
    fun confirm(
        source: FamilyCubageSource,
        opening: FamilyCubageOpening,
        choices: Map<CubageFamily, FamilySelection>,
    ): FamilyCubageResult? {
        val stamp = opening.stamp ?: return null
        if (choices.keys != opening.groups.keys || choices.values.any { !it.classesAt130Confirmed || !it.tariff.valid }) {
            return null
        }
        if (open(source).stamp != stamp) return null
        val treesByFamily = source.trees.groupBy { stamp.families.getValue(code(it.essenceCode)) }
        val confirmations = mutableMapOf<CubageFamily, ClassTariffConfirmation>()
        val byEssence = mutableMapOf<String, Double>()
        val byTree = mutableMapOf<String, Double>()
        var total = 0.0
        for ((group, trees) in treesByFamily) {
            val (series, number) = choices.getValue(group).tariff
            confirmations[group] = SchaefferClassCubage.confirm(
                series, number, source.parcel, source.plot, stamp.sessionId, trees,
            ) ?: return null
            total += series.total(number, trees) ?: return null
            for ((key, rows) in trees.groupBy { code(it.essenceCode) }) {
                byEssence[key] = series.total(number, rows) ?: return null
                for (tree in rows) byTree[tree.id] = series.volumeM3(number, tree.diamCm) ?: return null
            }
        }
        return FamilyCubageResult(total, Collections.unmodifiableMap(byEssence), Collections.unmodifiableMap(byTree),
            Collections.unmodifiableMap(confirmations), stamp.fingerprint, stamp.closedAt != null,
            stamp.campaignId, stamp.revisionNumber,
            stamp.speciesVersions, stamp.families)
    }
}
