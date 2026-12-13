package com.forestry.counter.data.repository

import androidx.room.withTransaction
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.local.dao.ObservationWithMeasures
import com.forestry.counter.data.local.entity.FieldPhotoChunkEntity
import com.forestry.counter.data.local.entity.FieldPhotoEntity
import com.forestry.counter.data.local.entity.MeasurementEntity
import com.forestry.counter.data.local.entity.ProvenanceEmbed
import com.forestry.counter.data.local.entity.TreeObservationEntity
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.diagnostic.Deperis
import com.forestry.counter.domain.diagnostic.CrownPosition
import com.forestry.counter.domain.diagnostic.DeperisSeal
import com.forestry.counter.domain.diagnostic.deperisDigest
import com.forestry.counter.domain.diagnostic.DeperisCriterion
import com.forestry.counter.domain.diagnostic.DeperisRecord
import com.forestry.counter.domain.diagnostic.DeperisTree
import java.util.UUID
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal data class DeperisSpecies(val code: String, val name: String, val criterion: DeperisCriterion)
internal data class DeperisSurvey(
    val scope: String = "",
    val species: List<DeperisSpecies> = emptyList(),
    val records: List<DeperisRecord> = emptyList(),
    val unreadable: Int = 0,
    val access: BusinessReadAccess.AccessSnapshot? = null,
    val shape: String? = null,
    val closed: Map<String, DeperisSeal> = emptyMap(),
)

/** Une visite indépendante de toute campagne de martelage, dans les tables chiffrées existantes. */
internal class DeperisRepository(
    private val db: ForestryDatabase,
    private val policy: BusinessReadAccess,
    private val parcelId: String,
    private val plotId: String,
) {
    private val dao = db.treeObservationDao()
    private val source = combine(
        db.parcelleDao().getParcelleByIdFlow(parcelId),
        db.placetteDao().getPlacetteByIdFlow(plotId),
        db.essenceDao().getAllEssences(),
        dao.observeProtocol(parcelId, plotId, Deperis.PROTOCOL),
    ) { parcel, plot, essences, rows ->
        val scope = if (parcel != null && parcel.deletedAt == null && plot != null && plot.deletedAt == null &&
            plot.parcelleOwnerId == parcelId) {
            val label = parcel.foretId?.let { db.foretDao().getById(it)?.nom }
                ?.removePrefix("Forêt domaniale de ")?.removePrefix("Forêt domaniale d’")
            val parcelName = if (parcel.name.all(Char::isDigit)) "Parcelle ${parcel.name}" else parcel.name
            listOfNotNull(label, parcelName, plot.name).joinToString(" · ")
        } else null
        val species = essences.mapNotNull { e ->
            Deperis.criterion(e.categorie)?.let { DeperisSpecies(e.code, e.name, it) }
        }
        val boundary = parcel?.takeIf { it.srid == 4326 }?.let { it.geometrieIgnWkt ?: it.shape }
        DeperisSurvey(scope.orEmpty(), species, shape = boundary) to rows
    }

    val survey = policy.observe(source, DeperisSurvey() to emptyList()) { (state, rows), access ->
        if (state.scope.isBlank() || !policy.canReadParcelle(parcelId, access)) DeperisSurvey() to emptyList()
        else {
            val owned = rows.filter { it.observation.auteur == access.accountId }
            val decoded = owned.filter { it.observation.targetType == "ESSENCE" }.mapNotNull(::decodeDeperis)
            val visits = decoded.groupBy { it.tree.visitId }
            val closed = owned.filter { it.observation.targetType == "VISITE" }.mapNotNull {
                val row = it.observation
                val seal = runCatching { Json.decodeFromString(DeperisSeal.serializer(), row.note.orEmpty()) }.getOrNull()
                seal?.takeIf { s -> s.visitId == row.targetId && row.observationId == sealId(s.visitId) &&
                    s.closedAt == row.observedAt && s.hash == deperisDigest(s.scope, visits[s.visitId].orEmpty()) }
            }.associateBy { it.visitId }
            state.copy(records = decoded, closed = closed,
                unreadable = owned.size - decoded.size - closed.size, access = access) to emptyList()
        }
    }.map { it.first }.flowOn(Dispatchers.Default)

    fun readable(access: BusinessReadAccess.AccessSnapshot) = policy.canReadParcelle(parcelId, access)

    private fun owner(access: BusinessReadAccess.AccessSnapshot) =
        access.accountId?.let { "ACCOUNT:$it" } ?: "LOCAL"

    private fun sealId(visit: String) = UUID.nameUUIDFromBytes("DEPERIS/CLOTURE/$visit".toByteArray()).toString()

    suspend fun verifiedVisit(access: BusinessReadAccess.AccessSnapshot, seal: DeperisSeal, close: Boolean) =
        db.withTransaction {
            check(readable(access) && policy.revalidate(access))
            val plot = checkNotNull(db.placetteDao().getPlacetteById(plotId))
            check(plot.parcelleOwnerId == parcelId && plot.deletedAt == null)
            check(checkNotNull(db.parcelleDao().getParcelleById(parcelId)).deletedAt == null)
            val rows = dao.protocolRows(parcelId, plotId, Deperis.PROTOCOL)
                .filter { it.observation.auteur == access.accountId && it.observation.targetType == "ESSENCE" }
                .mapNotNull(::decodeDeperis).filter { it.tree.visitId == seal.visitId }
            check(rows.isNotEmpty() && seal.hash == deperisDigest(seal.scope, rows))
            val id = sealId(seal.visitId)
            val account = access.accountId
            val now = seal.closedAt
            if (close) {
                check(rows.all { it.observedAt <= now })
                check(dao.getById(id) == null)
                dao.addObservation(TreeObservationEntity(
                    observationId = id, uuid = id, treeId = null, parcelleOwnerId = parcelId, placetteOwnerId = plotId,
                    targetType = "VISITE", targetId = seal.visitId, protocol = Deperis.PROTOCOL,
                    observer = account, observedAt = now, gpsWkt = null, precisionM = null,
                    note = Json.encodeToString(seal), provenance = ProvenanceEmbed("Terrain", now, null, null, "manual"),
                    auteur = account, source = Deperis.PROTOCOL,
                ))
            } else {
                val saved = checkNotNull(dao.protocolRow(id, parcelId, plotId, Deperis.PROTOCOL)).observation
                check(saved.auteur == account && saved.targetType == "VISITE" && saved.targetId == seal.visitId &&
                    saved.note == Json.encodeToString(seal))
            }
            check(policy.revalidate(access) && readable(access))
        }

    private suspend fun validated(access: BusinessReadAccess.AccessSnapshot, row: DeperisRecord) {
        val saved = checkNotNull(dao.protocolRow(row.observationId, parcelId, plotId, Deperis.PROTOCOL))
        check(saved.observation.auteur == access.accountId && decodeDeperis(saved) == row)
    }

    suspend fun photo(access: BusinessReadAccess.AccessSnapshot, row: DeperisRecord): ByteArray = db.withTransaction {
        check(readable(access) && policy.revalidate(access))
        validated(access, row)
        val saved = checkNotNull(db.fieldDao().photo(requireNotNull(row.tree.photoId)))
        check(saved.ownerKey == owner(access) && saved.targetKind == Deperis.PROTOCOL &&
            saved.targetId == row.observationId && saved.bytes in 1..MAX_CROWN_BYTES && saved.mime == "image/jpeg")
        val bytes = ByteArray(saved.bytes)
        var offset = 0
        db.fieldDao().chunks(saved.id).forEachIndexed { index, part ->
            check(part.part == index && part.bytes.size in 1..(saved.bytes - offset))
            part.bytes.copyInto(bytes, offset)
            offset += part.bytes.size
        }
        check(offset == saved.bytes && saved.sha256 == row.tree.photoHash && sha256(bytes) == saved.sha256)
        check(policy.revalidate(access) && readable(access))
        bytes
    }

    suspend fun record(
        access: BusinessReadAccess.AccessSnapshot, visitId: String, tag: String,
        species: DeperisSpecies, branches: Int, loss: Int,
        previous: DeperisRecord? = null, photo: ByteArray? = null,
        position: CrownPosition? = null,
    ) = db.withTransaction {
        check(readable(access) && policy.revalidate(access))
        val parcel = checkNotNull(db.parcelleDao().getParcelleById(parcelId))
        val plot = checkNotNull(db.placetteDao().getPlacetteById(plotId))
        check(parcel.deletedAt == null && plot.deletedAt == null && plot.parcelleOwnerId == parcelId)
        val current = checkNotNull(db.essenceDao().getEssenceByCode(species.code))
        check(current.name == species.name && Deperis.criterion(current.categorie) == species.criterion)
        val grade = requireNotNull(Deperis.grade(branches, loss))
        require(tag.isNotBlank() && tag.length <= 48 && UUID.fromString(visitId).toString() == visitId)
        check(dao.getById(sealId(visitId)) == null)
        val now = System.currentTimeMillis()
        require(position == null || position.fixedAt <= now)
        if (previous != null) {
            validated(access, previous)
            require(previous.tree.visitId != visitId && previous.tree.tag.equals(tag.trim(), true) &&
                previous.speciesCode == current.code && previous.criterion == species.criterion && previous.observedAt < now &&
                previous.tree.grade != com.forestry.counter.domain.diagnostic.DeperisGrade.MORT)
        }
        val track = previous?.let { it.tree.trackId ?: it.observationId } ?: UUID.randomUUID().toString()
        val jpeg = photo?.let {
            require(it.size in 4..MAX_CROWN_BYTES)
            it.copyOf().also { bytes ->
                val info = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
                require(info.outMimeType == "image/jpeg" && info.outWidth in 1..16000 && info.outHeight in 1..16000)
            }
        }
        val header = DeperisTree(visitId, tag.trim(), current.name, grade, track, previous?.observationId,
            jpeg?.let { UUID.randomUUID().toString() }, jpeg?.let(::sha256), position?.fixedAt)
        // Une répétition du même repère dans une visite doit échouer sans écrasement.
        val id = UUID.nameUUIDFromBytes("DEPERIS/$visitId/${tag.trim().uppercase()}".toByteArray()).toString()
        val account = access.accountId
        dao.addObservation(TreeObservationEntity(
            observationId = id, uuid = id, treeId = null, parcelleOwnerId = parcelId, placetteOwnerId = plotId,
            targetType = "ESSENCE", targetId = species.code, protocol = Deperis.PROTOCOL,
            observer = account, observedAt = now, gpsWkt = position?.wkt(), precisionM = position?.accuracyM,
            note = Json.encodeToString(header), provenance = ProvenanceEmbed("Terrain", now, null, null, "manual"),
            auteur = account, source = Deperis.PROTOCOL,
        ))
        fun measure(kind: String, value: Int): MeasurementEntity {
            val uid = UUID.randomUUID().toString()
            return MeasurementEntity(uid, uid, id, kind, value.toDouble(), "score", null, Deperis.PROTOCOL,
                null, null, null, measuredAt = now, auteur = account, source = Deperis.PROTOCOL)
        }
        dao.addMeasures(listOf(measure("MB", branches), measure(species.criterion.name, loss)))
        if (jpeg != null) {
            val photoId = requireNotNull(header.photoId)
            val store = db.fieldDao()
            store.insertPhoto(FieldPhotoEntity(photoId, owner(access), Deperis.PROTOCOL, id,
                "Houppier", "image/jpeg", jpeg.size, requireNotNull(header.photoHash)))
            store.insertChunks((jpeg.indices step CHUNK).mapIndexed { index, start ->
                FieldPhotoChunkEntity(photoId, index, jpeg.copyOfRange(start, minOf(start + CHUNK, jpeg.size)))
            })
        }
        check(policy.revalidate(access) && readable(access))
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    companion object {
        const val MAX_CROWN_BYTES = 12 * 1024 * 1024
        private const val CHUNK = 128 * 1024
    }
}

internal fun decodeDeperis(row: ObservationWithMeasures): DeperisRecord? {
    val record = row.observation
    if (record.protocol != Deperis.PROTOCOL || record.targetType != "ESSENCE" || record.targetId.isNullOrBlank() ||
        record.deletedAt != null || row.measurements.size != 2) return null
    val tree = try {
        Json.decodeFromString(DeperisTree.serializer(), record.note ?: return null)
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (tree.visitId.isBlank() || tree.tag.isBlank() || tree.species.isBlank() ||
        (tree.photoId == null) != (tree.photoHash == null)) return null
    val measures = row.measurements
    if (measures.any { it.deletedAt != null || it.method != record.protocol || it.observationId != record.observationId ||
            it.auteur != record.auteur || it.value !in 0.0..5.0 || it.value % 1.0 != 0.0 || it.unitCode != "score" }) return null
    val branches = measures.singleOrNull { it.type == "MB" }?.value?.toInt() ?: return null
    val other = measures.singleOrNull { it.type != "MB" } ?: return null
    val criterion = DeperisCriterion.entries.singleOrNull { it.name == other.type } ?: return null
    val loss = other.value.toInt()
    if (Deperis.grade(branches, loss) != tree.grade) return null
    val position = if (tree.fixTime == null && record.gpsWkt == null && record.precisionM == null) null else {
        val wkt = record.gpsWkt ?: return null
        val xy = wkt.removePrefix("POINT (").removeSuffix(")").split(" ")
        if (xy.size != 2) return null
        runCatching { CrownPosition(xy[0].toDouble(), xy[1].toDouble(),
            requireNotNull(record.precisionM), requireNotNull(tree.fixTime)) }.getOrNull()
            ?.takeIf { it.wkt() == wkt } ?: return null
    }
    return DeperisRecord(tree, record.observedAt, criterion, branches, loss, record.observationId, record.targetId, position)
}
