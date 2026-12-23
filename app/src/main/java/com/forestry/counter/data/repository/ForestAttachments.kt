package com.forestry.counter.data.repository

import androidx.room.withTransaction
import com.forestry.counter.data.local.ForestryDatabase
import com.forestry.counter.data.local.entity.FieldPhotoChunkEntity
import com.forestry.counter.data.local.entity.FieldPhotoEntity
import com.forestry.counter.data.sync.hierarchy.BusinessReadAccess
import com.forestry.counter.domain.model.Foret
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/** Même coffre que le carnet, espace de noms distinct pour les pièces originales. */
internal class ForestAttachments(
    private val db: ForestryDatabase,
    private val reads: BusinessReadAccess,
    private val access: BusinessReadAccess.AccessSnapshot,
    private val forest: Foret,
) {
    private val epoch = db.woodDataGate.state.value.epoch
    fun available() = db.woodDataGate.isCurrent(epoch) && reads.isCurrent(access)
    private val key = access.accountId?.let { "ACCOUNT:$it" } ?: "LOCAL"
    private val id = forest.foretId
    private val dao = db.fieldDao()

    private suspend fun guard() {
        check(available() && reads.canReadForest(id, access) && reads.revalidate(access))
        val current = checkNotNull(db.foretDao().getById(id))
        check(current.deletedAt == null && current.version == forest.version && available())
    }

    private suspend fun <T> transaction(action: suspend () -> T) = db.woodDataGate.withAccess(epoch) {
        db.withTransaction {
            guard()
            val result = action()
            guard()
            result
        }
    }

    suspend fun contents() = transaction {
        dao.photos(key, KIND, id) to dao.entries(key, "FOREST", id).size
    }

    suspend fun attach(name: String, bytes: ByteArray) {
        val mime = documentType(bytes)
        val hash = checksum(bytes)
        val suffix = when (mime) { "application/pdf" -> ".pdf"; "image/jpeg" -> ".jpg"; else -> ".png" }
        val clean = name.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
            .filter { it.isLetterOrDigit() || it in " _-()" }.take(90).trim().ifEmpty { "Document" }
        val row = FieldPhotoEntity(UUID.randomUUID().toString(), key, KIND, id, clean + suffix, mime, bytes.size, hash)
        transaction {
            if (dao.photos(key, KIND, id).any { it.sha256 == hash }) throw DuplicateDocument()
            dao.insertPhoto(row)
            for (offset in bytes.indices step CHUNK) {
                val part = bytes.copyOfRange(offset, minOf(offset + CHUNK, bytes.size))
                dao.insertChunks(listOf(FieldPhotoChunkEntity(row.id, offset / CHUNK, part)))
            }
        }
    }

    suspend fun read(file: FieldPhotoEntity): ByteArray = transaction {
        check(file.ownerKey == key && file.targetKind == KIND && file.targetId == id)
        check(file.bytes in 1..LIMIT && dao.photo(file.id) == file)
        val result = ByteArrayOutputStream(file.bytes)
        dao.chunks(file.id).forEachIndexed { index, chunk ->
            check(index == chunk.part && result.size() + chunk.bytes.size <= file.bytes)
            result.write(chunk.bytes)
        }
        result.toByteArray().also { check(it.size == file.bytes && checksum(it) == file.sha256) }
    }

    private fun checksum(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    class DuplicateDocument : Exception()
    companion object {
        private const val KIND = "FOREST_DOCUMENT"
        private const val CHUNK = 128 * 1024
        private const val LIMIT = 12 * 1024 * 1024

        fun readStream(input: InputStream): ByteArray {
            val result = ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                require(n > 0 && result.size() + n <= LIMIT)
                result.write(buffer, 0, n)
            }
            return result.toByteArray()
        }

        fun documentType(bytes: ByteArray): String {
            require(bytes.size in 8..LIMIT)
            return when {
                bytes.copyOfRange(0, 5).contentEquals("%PDF-".toByteArray()) -> "application/pdf"
                bytes.copyOfRange(0, 8).contentEquals(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)) -> "image/png"
                bytes[0] == (-1).toByte() && bytes[1] == (-40).toByte() && bytes[2] == (-1).toByte() -> "image/jpeg"
                else -> throw IllegalArgumentException()
            }
        }
    }
}
