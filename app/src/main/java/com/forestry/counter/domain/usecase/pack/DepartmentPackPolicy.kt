package com.forestry.counter.domain.usecase.pack

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.*
import com.forestry.counter.domain.model.pack.GeoPackDescriptor
import com.forestry.counter.domain.model.pack.PackLevel
import com.forestry.counter.domain.model.pack.PackStatus
import java.io.IOException
import java.text.Normalizer
import java.time.OffsetDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

private val accents = Regex("\\p{M}+")
private val separators = Regex("[^a-z0-9]")
private fun folded(value: String) = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(accents, "").replace(separators, "")

internal fun matchesDepartment(code: String, name: String, input: String): Boolean {
    val term = folded(input)
    return code.lowercase(Locale.ROOT).startsWith(term) || folded(name).contains(term)
}

internal fun departmentPreferences(previous: Map<String, String>, added: Map<String, String>,
    keep: Set<String>): Map<String, String> = previous.filterKeys {
    !it.startsWith("department:") || it.substringAfter(':') in keep
} + added.mapKeys { "department:" + it.key }

internal fun GeoPackDescriptor.departmentFile() =
    level == PackLevel.DEPARTEMENTAL && territoryId == "department:$codeINSEE" &&
        contentKind in setOf("administrative_boundaries", "forestry_layers") && signedManifest != null

/** Une restauration volontaire passe par le registre local, jamais par la mise à jour. */
internal fun GeoPackDescriptor.succeeds(old: GeoPackDescriptor): Boolean =
    id == old.id && territoryId == old.territoryId && version != old.version &&
        contentKind == old.contentKind && forestryLayerCounts.keys.containsAll(old.forestryLayerCounts.keys) &&
        old.forestryLayerCounts.none { (layer, count) -> count > 0 && (forestryLayerCounts[layer] ?: 0) <= 0 } &&
        runCatching { OffsetDateTime.parse(buildDate).isAfter(OffsetDateTime.parse(old.buildDate)) }.getOrDefault(false)

internal fun PackManager.PackState.offers() = allPacks.filter { next ->
    val old = activePacks.firstOrNull { it.id == next.id }
    next.departmentFile() && !next.downloadUrl.isNullOrBlank() && (next.archiveBytes ?: 0L) > 0L &&
        (old == null || next.succeeds(old) ||
            (next.version == old.version && next.checksum.equals(old.checksum, ignoreCase = true)))
}

internal fun PackManager.PackState.pendingDepartments(selected: Set<String>) = offers().filter { pack ->
    pack.codeINSEE in selected && activePacks.none { it.id == pack.id && it.version == pack.version }
}

/** Une programmation ne doit ni inscrire un territoire, ni rétrograder une édition, ni retirer une couche. */
internal fun PackManager.PackState.automaticUpdates(): List<GeoPackDescriptor> {
    if (catalogFromCache || catalogRefreshing || catalogIssue != null || catalogError != null) return emptyList()
    return offers().filter { next ->
        val old = activePacks.singleOrNull { it.id == next.id && it.territoryId == next.territoryId } ?: return@filter false
        next.status == PackStatus.UPDATE_PENDING && next.succeeds(old)
    }
}

internal class DepartmentPackOptions(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("pack_territory_selection", Context.MODE_PRIVATE)
    val wifi get() = prefs.getBoolean("wifi_only", true)
    val automatic get() = prefs.getBoolean("automatic", false)
    val checkedAt get() = prefs.getLong("catalog_checked_at", 0L)
    fun checked() = prefs.edit().putLong("catalog_checked_at", System.currentTimeMillis()).apply()
    fun configure(onlyWifi: Boolean, scheduled: Boolean) {
        prefs.edit().putBoolean("wifi_only", onlyWifi).putBoolean("automatic", scheduled).apply()
        val work = WorkManager.getInstance(app)
        if (!scheduled) {
            work.cancelUniqueWork(JOB)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (onlyWifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresStorageNotLow(true).build()
        val job = PeriodicWorkRequestBuilder<DepartmentPackWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(7, TimeUnit.DAYS).setConstraints(constraints).build()
        work.enqueueUniquePeriodicWork(JOB, ExistingPeriodicWorkPolicy.UPDATE, job)
    }

    private val network get() = requireNotNull(app.getSystemService(ConnectivityManager::class.java))
    fun wifiConnected(): Boolean = network.let { cm ->
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    val wifiChanges = callbackFlow {
        val cm = network
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) { trySend(wifiConnected()) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
            }
        }
        cm.registerDefaultNetworkCallback(callback)
        trySend(wifiConnected())
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()

    /** Le réseau par défaut est aussi surveillé pendant la lecture de l'archive. */
    suspend fun transfer(block: suspend () -> Unit) {
        if (!wifi) return block()
        if (!wifiConnected()) throw IOException("Connexion Wi-Fi requise")
        coroutineScope {
            val changed = CompletableDeferred<Unit>()
            val cm = network
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: Network) { changed.complete(Unit) }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) changed.complete(Unit)
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            try {
                if (!wifiConnected()) throw IOException("Connexion Wi-Fi requise")
                val task = async { block() }
                select<Unit> {
                    changed.onAwait { task.cancel(); throw IOException("Wi-Fi interrompu") }
                    task.onAwait { }
                }
            } finally { cm.unregisterNetworkCallback(callback) }
        }
    }

    companion object { const val JOB = "geosylva-cartes-departementales" }
}

class DepartmentPackWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val options = DepartmentPackOptions(applicationContext)
        if (!options.automatic) return@withContext Result.success()
        val manager = PackManager.getInstance(applicationContext)
        try {
            if (options.wifi && !options.wifiConnected()) return@withContext if (runAttemptCount < 3) Result.retry() else Result.failure()
            manager.refreshCatalog()
            var failure = manager.packState.value.catalogIssue != null
            for (file in manager.packState.value.automaticUpdates()) {
                ensureActive()
                if (!options.automatic) break
                val old = manager.packState.value.activePacks.singleOrNull { it.id == file.id } ?: continue
                try {
                    manager.installUpdate(file, old)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failure = true
                }
            }
            if (!failure) Result.success() else if (runAttemptCount < 3) Result.retry() else Result.failure()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
