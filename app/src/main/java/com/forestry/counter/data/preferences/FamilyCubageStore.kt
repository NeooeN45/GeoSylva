package com.forestry.counter.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.calculation.CubageFamily
import com.forestry.counter.domain.calculation.FamilyCubage
import com.forestry.counter.domain.calculation.FamilyCubageOpening
import com.forestry.counter.domain.calculation.FamilyCubageResult
import com.forestry.counter.domain.calculation.FamilyCubageSource
import com.forestry.counter.domain.calculation.FamilySelection
import com.forestry.counter.domain.calculation.FamilyTariffMemory
import com.forestry.counter.domain.calculation.SchaefferClassCubage
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.familyCubagePreferences by preferencesDataStore(name = "family_cubage_preferences")

class FamilyCubageRequest internal constructor(
    val opening: FamilyCubageOpening,
    internal val access: BusinessReadAccess.AccessSnapshot,
) {
    private val used = AtomicBoolean(false)
    internal fun consume() = used.compareAndSet(false, true)
}

/**
 * Mémorise seulement la série et le numéro des choix récents et par défaut.
 * Aucun identifiant de parcelle, relevé, compte en clair, résultat ou consentement sur disque.
 * Le demandeur fournit le même instantané d'accès que celui ayant servi à lire les tiges.
 */
class FamilyCubageStore internal constructor(
    private val data: DataStore<Preferences>,
    private val access: BusinessReadAccess,
) {
    constructor(context: Context, access: BusinessReadAccess) :
        this(context.applicationContext.familyCubagePreferences, access)

    private fun keys(snapshot: BusinessReadAccess.AccessSnapshot): Map<CubageFamily, Preferences.Key<String>> {
        val scope = snapshot.accountId?.let { "ACCOUNT:$it" } ?: "LOCAL"
        val digest = MessageDigest.getInstance("SHA-256").digest(scope.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return CubageFamily.entries.associateWith {
            stringPreferencesKey("v1_${SchaefferClassCubage.VERSION}_${digest}_${it.name}")
        }
    }

    private fun read(prefs: Preferences, key: Preferences.Key<String>): FamilyTariffMemory {
        val raw = prefs.asMap()[key] as? String ?: return FamilyTariffMemory()
        return try {
            val value = Json.decodeFromString<FamilyTariffMemory>(raw)
            if (value.last?.valid == false || value.default?.valid == false) FamilyTariffMemory() else value
        } catch (_: IllegalArgumentException) {
            FamilyTariffMemory()
        }
    }

    private suspend fun allowed(snapshot: BusinessReadAccess.AccessSnapshot, source: FamilyCubageSource) =
        snapshot.accountId?.isBlank() != true && access.canReadParcelle(source.parcel.id, snapshot) &&
            access.revalidate(snapshot)

    /** À appeler à chaque ouverture et après toute modification du relevé. */
    suspend fun open(
        snapshot: BusinessReadAccess.AccessSnapshot,
        source: FamilyCubageSource,
    ): FamilyCubageRequest? {
        if (!allowed(snapshot, source)) return null
        val prefs = data.data.first()
        val memory = keys(snapshot).mapValues { read(prefs, it.value) }
        val opening = withContext(Dispatchers.Default) { FamilyCubage.open(source, memory) }
        return if (allowed(snapshot, source)) FamilyCubageRequest(opening, snapshot) else null
    }

    /** Un seul geste confirmé par demande. En cas de conflit, rouvrir sans écraser un choix plus récent. */
    suspend fun confirm(
        request: FamilyCubageRequest,
        current: FamilyCubageSource,
        choices: Map<CubageFamily, FamilySelection>,
    ): FamilyCubageResult? {
        val snapshot = request.access
        if (!allowed(snapshot, current)) return null
        val decisions = choices.toMap()
        val result = withContext(Dispatchers.Default) {
            FamilyCubage.confirm(current, request.opening, decisions)
        } ?: return null
        if (!allowed(snapshot, current) || !request.consume()) return null
        val keys = keys(snapshot)
        var saved = false
        data.edit { prefs ->
            if (!access.isCurrent(snapshot)) return@edit
            val prompts = request.opening.groups
            if (prompts.any { (group, prompt) -> read(prefs, keys.getValue(group)) != prompt.memory }) return@edit
            for ((group, decision) in decisions) {
                val memory = decision.remember(prompts.getValue(group).memory)
                prefs[keys.getValue(group)] = Json.encodeToString(memory)
            }
            saved = true
        }
        return if (saved && allowed(snapshot, current)) result else null
    }
}
