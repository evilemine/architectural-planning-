package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "floor_plans")
data class FloorPlanEntity(
    @PrimaryKey val id: String,
    val name: String,
    val unitSystem: String,
    val wallHeightMeters: Double,
    val wallThicknessMeters: Double,
    val floorThicknessMeters: Double,
    val gridSpacingMeters: Double,
    val wallsJson: String,
    val openingsJson: String,
    val furnitureJson: String,
    val roomsJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Dao
interface FloorPlanDao {
    @Query("SELECT * FROM floor_plans ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<FloorPlanEntity>>

    @Query("SELECT * FROM floor_plans ORDER BY updatedAtMillis DESC LIMIT 1")
    suspend fun getMostRecent(): FloorPlanEntity?

    @Query("SELECT COUNT(*) FROM floor_plans")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FloorPlanEntity)

    @Query("UPDATE floor_plans SET name = :newName, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, newName: String, updatedAt: Long)

    @Query("DELETE FROM floor_plans WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [FloorPlanEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PlanCraftDatabase : RoomDatabase() {
    abstract fun floorPlanDao(): FloorPlanDao

    companion object {
        @Volatile
        private var INSTANCE: PlanCraftDatabase? = null

        fun getInstance(context: Context): PlanCraftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PlanCraftDatabase::class.java,
                    "plancraft_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
