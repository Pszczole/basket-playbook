package com.basketplaybook.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "plays")
data class PlayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Zagrywka zapisana jako JSON (PlayData). */
    val dataJson: String,
    val stepCount: Int,
    val playerCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface PlayDao {
    @Query("SELECT * FROM plays ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PlayEntity>>

    @Query("SELECT * FROM plays ORDER BY updatedAt DESC")
    suspend fun getAll(): List<PlayEntity>

    @Query("SELECT * FROM plays WHERE id = :id")
    suspend fun getById(id: Long): PlayEntity?

    @Upsert
    suspend fun upsert(entity: PlayEntity): Long

    @Query("DELETE FROM plays WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM plays")
    suspend fun count(): Int
}

@Database(entities = [PlayEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playDao(): PlayDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "basketplaybook.db").build()

        fun inMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }
}
