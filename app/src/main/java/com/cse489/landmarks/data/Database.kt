package com.cse489.landmarks.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

// Visit lifecycle: queued (saved locally) -> pending (job_id from server) -> done or failed.
const val STATUS_QUEUED = "queued"
const val STATUS_PENDING = "pending"
const val STATUS_DONE = "done"
const val STATUS_FAILED = "failed"

@Entity(tableName = "landmarks")
data class LandmarkEntity(
    @PrimaryKey val id: Int,
    val title: String,
    val lat: Double,
    val lon: Double,
    val image: String?,
    val score: Double,
    val visitCount: Int,
    val avgDistance: Double?
)

@Entity(tableName = "visits")
data class VisitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val landmarkId: Int,
    val landmarkTitle: String,
    val userLat: Double,
    val userLon: Double,
    val visitedAt: Long,
    val status: String,
    val jobId: Int? = null,
    val distance: Double? = null,
    val message: String? = null
)

@Dao
abstract class LandmarkDao {
    @Query("SELECT * FROM landmarks ORDER BY title")
    abstract fun observeAll(): Flow<List<LandmarkEntity>>

    @Query("SELECT * FROM landmarks WHERE id = :id")
    abstract suspend fun get(id: Int): LandmarkEntity?

    @Query("DELETE FROM landmarks")
    abstract suspend fun clear()

    @Query("DELETE FROM landmarks WHERE id = :id")
    abstract suspend fun remove(id: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(items: List<LandmarkEntity>)

    // Server data is the source of truth, so the cache is replaced wholesale (this also drops soft-deleted rows).
    @Transaction
    open suspend fun replaceAll(items: List<LandmarkEntity>) {
        clear()
        insertAll(items)
    }
}

@Dao
abstract class VisitDao {
    @Query("SELECT * FROM visits ORDER BY visitedAt DESC")
    abstract fun observeAll(): Flow<List<VisitEntity>>

    @Query("SELECT * FROM visits WHERE status = :status ORDER BY visitedAt ASC")
    abstract suspend fun byStatus(status: String): List<VisitEntity>

    @Insert
    abstract suspend fun insert(visit: VisitEntity): Long

    @Update
    abstract suspend fun update(visit: VisitEntity)
}

@Database(entities = [LandmarkEntity::class, VisitEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun landmarkDao(): LandmarkDao
    abstract fun visitDao(): VisitDao
}
