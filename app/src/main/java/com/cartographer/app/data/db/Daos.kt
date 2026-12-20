package com.cartographer.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NodeProgressDao {

    @Query("SELECT * FROM node_progress")
    fun observeAll(): Flow<List<NodeProgressEntity>>

    @Query("SELECT * FROM node_progress")
    suspend fun getAll(): List<NodeProgressEntity>

    @Query("SELECT * FROM node_progress WHERE nodeId = :nodeId LIMIT 1")
    suspend fun getById(nodeId: String): NodeProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NodeProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<NodeProgressEntity>)

    @Query("DELETE FROM node_progress")
    suspend fun clearAll()
}

@Dao
interface PracticeDayDao {

    @Query("SELECT * FROM practice_days ORDER BY epochDay ASC")
    fun observeAll(): Flow<List<PracticeDayEntity>>

    @Query("SELECT * FROM practice_days ORDER BY epochDay ASC")
    suspend fun getAll(): List<PracticeDayEntity>

    @Query("SELECT COUNT(*) FROM practice_days")
    fun observeDayCount(): Flow<Int>

    @Query("SELECT * FROM practice_days WHERE epochDay = :epochDay LIMIT 1")
    suspend fun getByDay(epochDay: Long): PracticeDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PracticeDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PracticeDayEntity>)

    @Query("DELETE FROM practice_days")
    suspend fun clearAll()
}
