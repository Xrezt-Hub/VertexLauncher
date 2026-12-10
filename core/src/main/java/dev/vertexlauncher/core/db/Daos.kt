package dev.vertexlauncher.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface InstanceDao {
    @Query("SELECT * FROM instances ORDER BY lastPlayedEpochMs DESC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<InstanceEntity>>

    @Query("SELECT * FROM instances WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InstanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: InstanceEntity)

    @Query("UPDATE instances SET lastPlayedEpochMs = :timestamp, totalPlayTimeSec = totalPlayTimeSec + :deltaSec WHERE id = :id")
    suspend fun recordPlaySession(id: String, timestamp: Long, deltaSec: Long)

    @Query("DELETE FROM instances WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY name ASC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ServerEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ControlLayoutDao {
    @Query("SELECT * FROM control_layouts ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ControlLayoutEntity>>

    @Query("SELECT * FROM control_layouts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ControlLayoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ControlLayoutEntity)

    @Query("DELETE FROM control_layouts WHERE id = :id")
    suspend fun deleteById(id: String)
}
