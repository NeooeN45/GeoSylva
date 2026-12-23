package com.forestry.counter.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.calculation.CubageFamily
import com.forestry.counter.domain.calculation.FamilyCubage
import com.forestry.counter.domain.calculation.FamilyCubageSource
import com.forestry.counter.domain.calculation.SurveyChoice
import com.forestry.counter.domain.calculation.SurveyCubage
import com.forestry.counter.domain.calculation.SurveyDecision
import com.forestry.counter.domain.calculation.SurveyReport
import java.io.IOException
import java.security.MessageDigest
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.surveyTariffs by preferencesDataStore(name = "survey_tariffs")
private val purgeGeneration = longPreferencesKey("generation")

internal suspend fun clearSurveyTariffs(context: Context) = clearSurveyTariffs(context.applicationContext.surveyTariffs)

internal suspend fun clearSurveyTariffs(data: DataStore<Preferences>) {
    data.edit { prefs ->
        val next = (prefs[purgeGeneration] ?: 0L) + 1
        prefs.clear()
        // Invalider aussi les écrans ouverts sur un lot encore sans décision avant l'effacement.
        prefs[purgeGeneration] = next
    }
}

private val surveyJson = Json { encodeDefaults = true }

/** Un geste de confirmation par ouverture. Les numéros proposés ne valent jamais attestation. */
internal class SurveyTicket(
    val saved: SurveyReport?,
    val defaults: Map<CubageFamily, Int>,
    internal val snapshot: BusinessReadAccess.AccessSnapshot,
    internal val fingerprint: String,
    internal val previous: String?,
    internal val generation: Long?,
) {
    private val used = AtomicBoolean()
    internal fun consume() = used.compareAndSet(false, true)
}

/** La portée locale est distincte de tous les comptes. Le hachage des clés ne chiffre pas les valeurs. */
private class SurveyKeys(snapshot: BusinessReadAccess.AccessSnapshot, source: FamilyCubageSource) {
    private fun hash(vararg parts: String): String {
        val input = parts.joinToString("") { "${it.length}:$it" }
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it) }
    }

    private val scope = snapshot.accountId?.let { "ACCOUNT:$it" } ?: "LOCAL"
    private val prefix = "v1_${SurveyCubage.VERSION}_"
    private val profile = hash(scope)
    val decision = stringPreferencesKey(prefix + hash(scope, source.parcel.id, source.plot.id, source.session.sessionId))
    val numbers = CubageFamily.entries.associateWith { intPreferencesKey("${prefix}${profile}_${it.name}") }

    fun previous(prefs: Preferences) = prefs.asMap()[decision] as? String
    fun number(prefs: Preferences, family: CubageFamily) =
        (prefs.asMap()[numbers.getValue(family)] as? Int)?.takeIf { it in 1..20 }
}

/**
 * Le choix confirmé reste lié au lot et se recalcule sur les observations autorisées.
 * Seuls les numéros Algan communs peuvent être proposés sur d'autres lots du même profil.
 */
internal class SurveyTariffStore(
    private val data: DataStore<Preferences>,
    private val access: BusinessReadAccess,
) {
    constructor(context: Context, access: BusinessReadAccess) : this(context.applicationContext.surveyTariffs, access)

    private suspend fun allowed(snapshot: BusinessReadAccess.AccessSnapshot, source: FamilyCubageSource) =
        snapshot.accountId?.isBlank() != true && access.canReadParcelle(source.parcel.id, snapshot) &&
            access.revalidate(snapshot)

    // DataStore reprend le contexte de l'appelant pendant edit. La transaction Room
    // de contrôle des droits doit aussi rester hors du fil de l'interface.
    private suspend fun <T> onDisk(action: suspend () -> T?): T? = try {
        withContext(Dispatchers.IO) { action() }
    } catch (_: IOException) {
        null
    }

    private fun replay(source: FamilyCubageSource, raw: String): SurveyReport? = try {
        SurveyCubage.replay(source, surveyJson.decodeFromString<SurveyDecision>(raw))
    } catch (_: IllegalArgumentException) {
        null
    }

    suspend fun open(
        snapshot: BusinessReadAccess.AccessSnapshot,
        source: FamilyCubageSource,
    ): SurveyTicket? = onDisk {
        if (!allowed(snapshot, source)) return@onDisk null
        val prefs = data.data.first()
        val keys = SurveyKeys(snapshot, source)
        val previous = keys.previous(prefs)
        val ticket = withContext(Dispatchers.Default) {
            val saved = previous?.let { replay(source, it) }
            val fingerprint = saved?.decision?.fingerprint ?: SurveyCubage.fingerprint(source) ?: return@withContext null
            if (source.snapshot != null && saved == null) return@withContext null
            val defaults = CubageFamily.entries.mapNotNull { family ->
                keys.number(prefs, family)?.let { family to it }
            }.toMap()
            val present = when {
                defaults.isEmpty() -> emptyList()
                saved != null -> saved.stems.map { it.family }.distinct()
                else -> FamilyCubage.open(source).survey?.families ?: return@withContext null
            }
            SurveyTicket(saved, Collections.unmodifiableMap(defaults.filterKeys { it in present }),
                snapshot, fingerprint, previous, prefs[purgeGeneration])
        } ?: return@onDisk null
        // Une autre confirmation peut avoir abouti pendant le recalcul du rapport.
        val latest = data.data.first()
        if (allowed(snapshot, source) && latest[purgeGeneration] == ticket.generation &&
            keys.previous(latest) == previous && access.isCurrent(snapshot)) {
            ticket
        } else null
    }

    suspend fun confirm(
        ticket: SurveyTicket,
        current: FamilyCubageSource,
        choice: SurveyChoice,
        remember: Boolean,
    ): SurveyReport? = onDisk {
        val snapshot = ticket.snapshot
        if (!ticket.consume() || !allowed(snapshot, current)) return@onDisk null
        val selected = choice.copy(values = choice.values.toMap(), checked = choice.checked.toSet(),
            trial = choice.trial?.toMap())
        val result = withContext(Dispatchers.Default) {
            SurveyCubage.confirm(current, selected, System.currentTimeMillis())
                ?.takeIf { it.decision.fingerprint == ticket.fingerprint }
        } ?: return@onDisk null
        val keys = SurveyKeys(snapshot, current)
        val numbers = SurveyCubage.defaults(result)
        val encoded = surveyJson.encodeToString(result.decision)
        var saved = false
        data.edit { prefs ->
            // Comparer dans l'écriture atomique, y compris si un autre lot a changé un défaut commun.
            if (prefs[purgeGeneration] != ticket.generation || keys.previous(prefs) != ticket.previous ||
                numbers.keys.any { keys.number(prefs, it) != ticket.defaults[it] } ||
                !allowed(snapshot, current)
            ) return@edit
            prefs[keys.decision] = encoded
            for ((family, number) in numbers) {
                val key = keys.numbers.getValue(family)
                if (remember) prefs[key] = number else prefs.remove(key)
            }
            saved = true
        }
        if (saved && allowed(snapshot, current) && keys.previous(data.data.first()) == encoded &&
            access.isCurrent(snapshot)
        ) result else null
    }

    /** Contrôle du rapport à exporter après relecture de la décision courante et recalcul du lot. */
    suspend fun verify(
        snapshot: BusinessReadAccess.AccessSnapshot,
        current: FamilyCubageSource,
        expected: SurveyReport,
    ): Boolean = open(snapshot, current)?.saved?.decision == expected.decision
}
