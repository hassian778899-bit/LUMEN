package com.lumen.app.data

import com.lumen.app.data.db.ExperimentDao
import com.lumen.app.data.db.ExperimentEntity
import kotlinx.coroutines.flow.Flow

/**
 * Thin repository over Room DAO so UI screens stay independent of persistence details.
 */
class ExperimentRepository(private val dao: ExperimentDao) {
    fun observeAll(): Flow<List<ExperimentEntity>> = dao.observeAll()

    fun observeByModule(module: String): Flow<List<ExperimentEntity>> = dao.observeByModule(module)

    suspend fun insert(experiment: ExperimentEntity): Long = dao.insert(experiment)

    suspend fun delete(experiment: ExperimentEntity) = dao.delete(experiment)

    suspend fun clearAll() = dao.clearAll()
}
