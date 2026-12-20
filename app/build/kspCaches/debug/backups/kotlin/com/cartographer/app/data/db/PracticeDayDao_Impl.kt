package com.cartographer.app.`data`.db

import androidx.room.EntityInsertAdapter
import androidx.room.RoomDatabase
import androidx.room.coroutines.createFlow
import androidx.room.util.getColumnIndexOrThrow
import androidx.room.util.performSuspending
import androidx.sqlite.SQLiteStatement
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
public class PracticeDayDao_Impl(
  __db: RoomDatabase,
) : PracticeDayDao {
  private val __db: RoomDatabase

  private val __insertAdapterOfPracticeDayEntity: EntityInsertAdapter<PracticeDayEntity>
  init {
    this.__db = __db
    this.__insertAdapterOfPracticeDayEntity = object : EntityInsertAdapter<PracticeDayEntity>() {
      protected override fun createQuery(): String =
          "INSERT OR REPLACE INTO `practice_days` (`epochDay`,`drillsCompleted`,`lastPracticedEpochMs`) VALUES (?,?,?)"

      protected override fun bind(statement: SQLiteStatement, entity: PracticeDayEntity) {
        statement.bindLong(1, entity.epochDay)
        statement.bindLong(2, entity.drillsCompleted.toLong())
        statement.bindLong(3, entity.lastPracticedEpochMs)
      }
    }
  }

  public override suspend fun upsert(entity: PracticeDayEntity): Unit = performSuspending(__db,
      false, true) { _connection ->
    __insertAdapterOfPracticeDayEntity.insert(_connection, entity)
  }

  public override suspend fun upsertAll(entities: List<PracticeDayEntity>): Unit =
      performSuspending(__db, false, true) { _connection ->
    __insertAdapterOfPracticeDayEntity.insert(_connection, entities)
  }

  public override fun observeAll(): Flow<List<PracticeDayEntity>> {
    val _sql: String = "SELECT * FROM practice_days ORDER BY epochDay ASC"
    return createFlow(__db, false, arrayOf("practice_days")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfEpochDay: Int = getColumnIndexOrThrow(_stmt, "epochDay")
        val _columnIndexOfDrillsCompleted: Int = getColumnIndexOrThrow(_stmt, "drillsCompleted")
        val _columnIndexOfLastPracticedEpochMs: Int = getColumnIndexOrThrow(_stmt,
            "lastPracticedEpochMs")
        val _result: MutableList<PracticeDayEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PracticeDayEntity
          val _tmpEpochDay: Long
          _tmpEpochDay = _stmt.getLong(_columnIndexOfEpochDay)
          val _tmpDrillsCompleted: Int
          _tmpDrillsCompleted = _stmt.getLong(_columnIndexOfDrillsCompleted).toInt()
          val _tmpLastPracticedEpochMs: Long
          _tmpLastPracticedEpochMs = _stmt.getLong(_columnIndexOfLastPracticedEpochMs)
          _item = PracticeDayEntity(_tmpEpochDay,_tmpDrillsCompleted,_tmpLastPracticedEpochMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getAll(): List<PracticeDayEntity> {
    val _sql: String = "SELECT * FROM practice_days ORDER BY epochDay ASC"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _columnIndexOfEpochDay: Int = getColumnIndexOrThrow(_stmt, "epochDay")
        val _columnIndexOfDrillsCompleted: Int = getColumnIndexOrThrow(_stmt, "drillsCompleted")
        val _columnIndexOfLastPracticedEpochMs: Int = getColumnIndexOrThrow(_stmt,
            "lastPracticedEpochMs")
        val _result: MutableList<PracticeDayEntity> = mutableListOf()
        while (_stmt.step()) {
          val _item: PracticeDayEntity
          val _tmpEpochDay: Long
          _tmpEpochDay = _stmt.getLong(_columnIndexOfEpochDay)
          val _tmpDrillsCompleted: Int
          _tmpDrillsCompleted = _stmt.getLong(_columnIndexOfDrillsCompleted).toInt()
          val _tmpLastPracticedEpochMs: Long
          _tmpLastPracticedEpochMs = _stmt.getLong(_columnIndexOfLastPracticedEpochMs)
          _item = PracticeDayEntity(_tmpEpochDay,_tmpDrillsCompleted,_tmpLastPracticedEpochMs)
          _result.add(_item)
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override fun observeDayCount(): Flow<Int> {
    val _sql: String = "SELECT COUNT(*) FROM practice_days"
    return createFlow(__db, false, arrayOf("practice_days")) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        val _result: Int
        if (_stmt.step()) {
          val _tmp: Int
          _tmp = _stmt.getLong(0).toInt()
          _result = _tmp
        } else {
          _result = 0
        }
        _result
      } finally {
        _stmt.close()
      }
    }
  }

  public override suspend fun getByDay(epochDay: Long): PracticeDayEntity? {
    val _sql: String = "SELECT * FROM practice_days WHERE epochDay = ? LIMIT 1"
    return performSuspending(__db, true, false) { _connection ->
      val _stmt: SQLiteStatement = _connection.prepare(_sql)
      try {
        var _argIndex: Int = 1
        _stmt.bindLong(_argIndex, epochDay)
        val _columnIndexOfEpochDay: Int = getColumnIndexOrThrow(_stmt, "epochDay")
        val _columnIndexOfDrillsCompleted: Int = getColumnIndexOrThrow(_stmt, "drillsCompleted")
        val _columnIndexOfLastPracticedEpochMs: Int = getColumnIndexOrThrow(_stmt,
            "lastPracticedEpochMs")
        val _result: PracticeDayEntity?
        if (_stmt.step()) {
          val _tmpEpochDay: Long
          _tmpEpochDay = _stmt.getLong(_columnIndexOfEpochDay)
          val _tmpDrillsCompleted: Int
          _tmpDrillsCompleted = _stmt.getLong(_columnIndexOfDrillsCompleted).toInt()
          val _tmpLastPracticedEpochMs: Long
          _tmpLastPracticedEpochMs = _stmt.getLong(_columnIndexOfLastPracticedEpochMs)
          _result = PracticeDayEntity(_tmpEpochDay,_tmpDrillsCompleted,_tmpLastPracticedEpochMs)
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
    val _sql: String = "DELETE FROM practice_days"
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
