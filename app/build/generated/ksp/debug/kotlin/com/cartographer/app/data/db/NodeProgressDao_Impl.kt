package com.cartographer.app.`data`.db

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
import com.cartographer.app.domain.NodeState
import javax.`annotation`.processing.Generated
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.Unit
import kotlin.collections.List
import kotlin.collections.MutableList
import kotlin.collections.mutableListOf
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.Flow

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class NodeProgressDao_Impl(
  __db: RoomDatabase,
) : NodeProgressDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfNodeProgressEntity: EntityInsertAdapter<NodeProgressEntity>

  private val __cartographerConverters: CartographerConverters = CartographerConverters()
  init {
    this.__db = __db
    this.__insertAdapterOfNodeProgressEntity = object : EntityInsertAdapter<NodeProgressEntity>() {
      protected override fun createQuery(): String =
          "INSERT OR REPLACE INTO `node_progress` (`nodeId`,`state`,`stagesClearedMask`,`lastPracticedEpochMs`,`bossSnapshotPath`) VALUES (?,?,?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: NodeProgressEntity) {
        statement.bindText(1, entity.nodeId)
        val _tmp: String = __cartographerConverters.fromNodeState(entity.state)
        statement.bindText(2, _tmp)
        statement.bindLong(3, entity.stagesClearedMask.toLong())
        statement.bindLong(4, entity.lastPracticedEpochMs)
        val _tmpBossSnapshotPath: String? = entity.bossSnapshotPath
        if (_tmpBossSnapshotPath == null) {
          statement.bindNull(5)
        } else {
          statement.bindText(5, _tmpBossSnapshotPath)
        }
      }
    }
  }

  public override suspend fun upsert(entity: NodeProgressEntity): Unit = performSuspending(__db,
      false, true) { _connection ->
    __insertAdapterOfNodeProgressEntity.insert(_connection, entity)
  }

  public override suspend fun upsertAll(entities: List<NodeProgressEntity>): Unit =
      performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfNodeProgressEntity.insert(_connection, entities)
  }

  public override fun observeAll(): Flow<List<NodeProgressEntity>> {
    val _sql: String = "SELECT * FROM node_progress"
    return createFlow(__db, false, arrayOf("node_progress")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfNodeId: Int = getColumnIndexOrThrow(_stmt, "nodeId")
        val _columnIndexOfState: Int = getColumnIndexOrThrow(_stmt, "state")
        val _columnIndexOfStagesClearedMask: Int = getColumnIndexOrThrow(_stmt, "stagesClearedMask")
        val _columnIndexOfLastPracticedEpochMs: Int = getColumnIndexOrThrow(_stmt,
            "lastPracticedEpochMs")
        val _columnIndexOfBossSnapshotPath: Int = getColumnIndexOrThrow(_stmt, "bossSnapshotPath")
        val _result: MutableList<NodeProgressEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: NodeProgressEntity
          val _tmpNodeId: String
          _tmpNodeId = _stmt.getText(_columnIndexOfNodeId)
          val _tmpState: NodeState
          val _tmp: String
          _tmp = _stmt.getText(_columnIndexOfState)
          _tmpState = __cartographerConverters.toNodeState(_tmp)
          val _tmpStagesClearedMask: Int
          _tmpStagesClearedMask = _stmt.getLong(_columnIndexOfStagesClearedMask).toInt()
          val _tmpLastPracticedEpochMs: Long
          _tmpLastPracticedEpochMs = _stmt.getLong(_columnIndexOfLastPracticedEpochMs)
          val _tmpBossSnapshotPath: String?
          if (_stmt.isNull(_columnIndexOfBossSnapshotPath)) {
            _tmpBossSnapshotPath = null
          } else {
            _tmpBossSnapshotPath = _stmt.getText(_columnIndexOfBossSnapshotPath)
          }
          _item =
              NodeProgressEntity(_tmpNodeId,_tmpState,_tmpStagesClearedMask,_tmpLastPracticedEpochMs,_tmpBossSnapshotPath)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAll(): List<NodeProgressEntity> {
    val _sql: String = "SELECT * FROM node_progress"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfNodeId: Int = getColumnIndexOrThrow(_stmt, "nodeId")
        val _columnIndexOfState: Int = getColumnIndexOrThrow(_stmt, "state")
        val _columnIndexOfStagesClearedMask: Int = getColumnIndexOrThrow(_stmt, "stagesClearedMask")
        val _columnIndexOfLastPracticedEpochMs: Int = getColumnIndexOrThrow(_stmt,
            "lastPracticedEpochMs")
        val _columnIndexOfBossSnapshotPath: Int = getColumnIndexOrThrow(_stmt, "bossSnapshotPath")
        val _result: MutableList<NodeProgressEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: NodeProgressEntity
          val _tmpNodeId: String
          _tmpNodeId = _stmt.getText(_columnIndexOfNodeId)
          val _tmpState: NodeState
          val _tmp: String
          _tmp = _stmt.getText(_columnIndexOfState)
          _tmpState = __cartographerConverters.toNodeState(_tmp)
          val _tmpStagesClearedMask: Int
          _tmpStagesClearedMask = _stmt.getLong(_columnIndexOfStagesClearedMask).toInt()
          val _tmpLastPracticedEpochMs: Long
          _tmpLastPracticedEpochMs = _stmt.getLong(_columnIndexOfLastPracticedEpochMs)
          val _tmpBossSnapshotPath: String?
          if (_stmt.isNull(_columnIndexOfBossSnapshotPath)) {
            _tmpBossSnapshotPath = null
          } else {
            _tmpBossSnapshotPath = _stmt.getText(_columnIndexOfBossSnapshotPath)
          }
          _item =
              NodeProgressEntity(_tmpNodeId,_tmpState,_tmpStagesClearedMask,_tmpLastPracticedEpochMs,_tmpBossSnapshotPath)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getById(nodeId: String): NodeProgressEntity? {
    val _sql: String = "SELECT * FROM node_progress WHERE nodeId = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindText(_argIndex, nodeId)
        val _columnIndexOfNodeId: Int = getColumnIndexOrThrow(_stmt, "nodeId")
        val _columnIndexOfState: Int = getColumnIndexOrThrow(_stmt, "state")
        val _columnIndexOfStagesClearedMask: Int = getColumnIndexOrThrow(_stmt, "stagesClearedMask")
        val _columnIndexOfLastPracticedEpochMs: Int = getColumnIndexOrThrow(_stmt,
            "lastPracticedEpochMs")
        val _columnIndexOfBossSnapshotPath: Int = getColumnIndexOrThrow(_stmt, "bossSnapshotPath")
        val _result: NodeProgressEntity?
        if (_stmt.step()) {
          val _tmpNodeId: String
          _tmpNodeId = _stmt.getText(_columnIndexOfNodeId)
          val _tmpState: NodeState
          val _tmp: String
          _tmp = _stmt.getText(_columnIndexOfState)
          _tmpState = __cartographerConverters.toNodeState(_tmp)
          val _tmpStagesClearedMask: Int
          _tmpStagesClearedMask = _stmt.getLong(_columnIndexOfStagesClearedMask).toInt()
          val _tmpLastPracticedEpochMs: Long
          _tmpLastPracticedEpochMs = _stmt.getLong(_columnIndexOfLastPracticedEpochMs)
          val _tmpBossSnapshotPath: String?
          if (_stmt.isNull(_columnIndexOfBossSnapshotPath)) {
            _tmpBossSnapshotPath = null
          } else {
            _tmpBossSnapshotPath = _stmt.getText(_columnIndexOfBossSnapshotPath)
          }
          _result =
              NodeProgressEntity(_tmpNodeId,_tmpState,_tmpStagesClearedMask,_tmpLastPracticedEpochMs,_tmpBossSnapshotPath)
        } else {
          _result = null
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun clearAll() {
    val _sql: String = "DELETE FROM node_progress"
    return performSuspending(__db, false, true) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        _stmt.step()
      } finally {
        _stmt.close()
      }
    }
  }

  public companion object {
    public fun getRequiredConverters(): List<KClass<*>> = emptyList()
  }
}
