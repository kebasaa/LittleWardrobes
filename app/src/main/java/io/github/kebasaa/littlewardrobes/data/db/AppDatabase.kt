package io.github.kebasaa.littlewardrobes.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * The app's Room database. For now it only proves that Room, KSP and the schema export
 * work in the build: WP-1.2 replaces the placeholder table with the v1 schema
 * (work_plan.md B3) and exports that as version 1.
 */
@Database(entities = [PlaceholderEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun placeholderDao(): PlaceholderDao
}

/** Placeholder table, removed by WP-1.2. */
@Entity(tableName = "placeholder")
data class PlaceholderEntity(
    @PrimaryKey val id: String,
    val name: String,
)

/** Placeholder DAO, removed by WP-1.2. */
@Dao
interface PlaceholderDao {
    @Insert
    suspend fun insert(row: PlaceholderEntity)

    @Query("SELECT * FROM placeholder ORDER BY id")
    fun observeAll(): Flow<List<PlaceholderEntity>>
}
