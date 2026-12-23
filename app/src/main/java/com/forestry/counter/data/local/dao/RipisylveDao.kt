package com.forestry.counter.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.forestry.counter.data.local.entity.RipisylveEntity
import com.forestry.counter.data.local.entity.RipisylveVisitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RipisylveDao {
    @Query("SELECT * FROM ripisylve_observation WHERE parcelleId = :parcelleId AND deletedAt IS NULL ORDER BY observationDate DESC")
    fun getByParcelle(parcelleId: String): Flow<List<RipisylveEntity>>

    @Query("SELECT * FROM ripisylve_observation WHERE deletedAt IS NULL ORDER BY observationDate DESC")
    fun getAll(): Flow<List<RipisylveEntity>>

    @Query("SELECT * FROM ripisylve_observation WHERE id = :id AND deletedAt IS NULL LIMIT 1")
    suspend fun getById(id: String): RipisylveEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RipisylveEntity)

    // --- Soft delete (Vague C) : suppression logique via deletedAt ---

    /** Soft delete d'une observation ripisylve par son identifiant. */
    @Query("UPDATE ripisylve_observation SET deletedAt = :timestamp WHERE id = :id")
    suspend fun deleteById(id: String, timestamp: Long)

    /** Soft delete massif des observations ripisylve non encore supprimées. */
    @Query("UPDATE ripisylve_observation SET deletedAt = :timestamp WHERE deletedAt IS NULL")
    suspend fun deleteAll(timestamp: Long)

    @Query("""SELECT v.* FROM ripisylve_visites v JOIN parcelles p ON v.parcelleId = p.parcelleId
        WHERE v.parcelleId = :parcel AND v.deletedAt IS NULL AND p.deletedAt IS NULL
        ORDER BY v.updatedAt DESC, v.id""")
    fun visits(parcel: String): Flow<List<RipisylveVisitEntity>>

    @Query("SELECT * FROM ripisylve_visites WHERE id = :id LIMIT 1")
    suspend fun readVisit(id: String): RipisylveVisitEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVisit(row: RipisylveVisitEntity)

    @androidx.room.Update
    suspend fun updateVisit(row: RipisylveVisitEntity): Int

    @Query("UPDATE ripisylve_visites SET deletedAt = :timestamp, version = version + 1 WHERE id = :id AND deletedAt IS NULL")
    suspend fun archiveVisit(id: String, timestamp: Long): Int

    @Query("DELETE FROM ripisylve_visites")
    suspend fun hardDeleteVisits()

    @Query("DELETE FROM ripisylve_observation")
    suspend fun hardDeleteLegacy()

    /** Suppression physique des deux générations pour l'effacement des données locales. */
    @androidx.room.Transaction
    suspend fun hardDeleteAll() {
        hardDeleteVisits()
        hardDeleteLegacy()
    }
}
