package com.forestry.counter.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Stockage local indépendant des anciens scores consommés par le corrélateur. */
@Entity(
    tableName = "ripisylve_visites",
    foreignKeys = [ForeignKey(entity = ParcelleEntity::class, parentColumns = ["parcelleId"],
        childColumns = ["parcelleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["parcelleId", "updatedAt"])]
)
data class RipisylveVisitEntity(
    @PrimaryKey val id: String, val parcelleId: String, val updatedAt: Long,
    val closed: Boolean, val version: Long, val surveyJson: String, val deletedAt: Long? = null
)
