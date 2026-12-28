package com.lumen.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ExperimentDao {
    @Query("SELECT * FROM experiments ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<ExperimentEntity>>

    @Query("SELECT * FROM experiments WHERE module = :module ORDER BY timestampMs DESC")
    fun observeByModule(module: String): Flow<List<ExperimentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(experiment: ExperimentEntity): Long

    @Delete
    suspend fun delete(experiment: ExperimentEntity)

    @Query("DELETE FROM experiments")
    suspend fun clearAll()
}
