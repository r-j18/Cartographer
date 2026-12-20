package com.cartographer.app.`data`.db

import androidx.room.InvalidationTracker
import androidx.room.RoomOpenDelegate
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.room.util.TableInfo
import androidx.room.util.TableInfo.Companion.read
import androidx.room.util.dropFtsSyncTriggers
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import javax.`annotation`.processing.Generated
import kotlin.Lazy
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.MutableList
import kotlin.collections.MutableMap
import kotlin.collections.MutableSet
import kotlin.collections.Set
import kotlin.collections.mutableListOf
import kotlin.collections.mutableMapOf
import kotlin.collections.mutableSetOf
import kotlin.reflect.KClass

@Generated(value = ["androidx.room.RoomProcessor"])
@Suppress(names = ["UNCHECKED_CAST", "DEPRECATION", "REDUNDANT_PROJECTION", "REMOVAL"])
public class CartographerDatabase_Impl : CartographerDatabase() {
  private val _nodeProgressDao: Lazy<NodeProgressDao> = lazy {
    NodeProgressDao_Impl(this)
  }

  private val _practiceDayDao: Lazy<PracticeDayDao> = lazy {
    PracticeDayDao_Impl(this)
  }

  protected override fun createOpenDelegate(): RoomOpenDelegate {
    val _openDelegate: RoomOpenDelegate = object : RoomOpenDelegate(1,
        "f68515508800e0d35ce475aae6d5ec26", "c043ce72ef5a725f9f696e37f2b71dcb") {
      public override fun createAllTables(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE IF NOT EXISTS `node_progress` (`nodeId` TEXT NOT NULL, `state` TEXT NOT NULL, `stagesClearedMask` INTEGER NOT NULL, `lastPracticedEpochMs` INTEGER NOT NULL, `bossSnapshotPath` TEXT, PRIMARY KEY(`nodeId`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `practice_days` (`epochDay` INTEGER NOT NULL, `drillsCompleted` INTEGER NOT NULL, `lastPracticedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`epochDay`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        connection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'f68515508800e0d35ce475aae6d5ec26')")
      }

      public override fun dropAllTables(connection: SQLiteConnection) {
        connection.execSQL("DROP TABLE IF EXISTS `node_progress`")
        connection.execSQL("DROP TABLE IF EXISTS `practice_days`")
      }

      public override fun onCreate(connection: SQLiteConnection) {
      }

      public override fun onOpen(connection: SQLiteConnection) {
        internalInitInvalidationTracker(connection)
      }

      public override fun onPreMigrate(connection: SQLiteConnection) {
        dropFtsSyncTriggers(connection)
      }

      public override fun onPostMigrate(connection: SQLiteConnection) {
      }

      public override fun onValidateSchema(connection: SQLiteConnection):
          RoomOpenDelegate.ValidationResult {
        val _columnsNodeProgress: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsNodeProgress.put("nodeId", TableInfo.Column("nodeId", "TEXT", true, 1, null,
            TableInfo.CREATED_FROM_ENTITY))
        _columnsNodeProgress.put("state", TableInfo.Column("state", "TEXT", true, 0, null,
            TableInfo.CREATED_FROM_ENTITY))
        _columnsNodeProgress.put("stagesClearedMask", TableInfo.Column("stagesClearedMask",
            "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsNodeProgress.put("lastPracticedEpochMs", TableInfo.Column("lastPracticedEpochMs",
            "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsNodeProgress.put("bossSnapshotPath", TableInfo.Column("bossSnapshotPath", "TEXT",
            false, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysNodeProgress: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesNodeProgress: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoNodeProgress: TableInfo = TableInfo("node_progress", _columnsNodeProgress,
            _foreignKeysNodeProgress, _indicesNodeProgress)
        val _existingNodeProgress: TableInfo = read(connection, "node_progress")
        if (!_infoNodeProgress.equals(_existingNodeProgress)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |node_progress(com.cartographer.app.data.db.NodeProgressEntity).
              | Expected:
              |""".trimMargin() + _infoNodeProgress + """
              |
              | Found:
              |""".trimMargin() + _existingNodeProgress)
        }
        val _columnsPracticeDays: MutableMap<String, TableInfo.Column> = mutableMapOf()
        _columnsPracticeDays.put("epochDay", TableInfo.Column("epochDay", "INTEGER", true, 1, null,
            TableInfo.CREATED_FROM_ENTITY))
        _columnsPracticeDays.put("drillsCompleted", TableInfo.Column("drillsCompleted", "INTEGER",
            true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        _columnsPracticeDays.put("lastPracticedEpochMs", TableInfo.Column("lastPracticedEpochMs",
            "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY))
        val _foreignKeysPracticeDays: MutableSet<TableInfo.ForeignKey> = mutableSetOf()
        val _indicesPracticeDays: MutableSet<TableInfo.Index> = mutableSetOf()
        val _infoPracticeDays: TableInfo = TableInfo("practice_days", _columnsPracticeDays,
            _foreignKeysPracticeDays, _indicesPracticeDays)
        val _existingPracticeDays: TableInfo = read(connection, "practice_days")
        if (!_infoPracticeDays.equals(_existingPracticeDays)) {
          return RoomOpenDelegate.ValidationResult(false, """
              |practice_days(com.cartographer.app.data.db.PracticeDayEntity).
              | Expected:
              |""".trimMargin() + _infoPracticeDays + """
              |
              | Found:
              |""".trimMargin() + _existingPracticeDays)
        }
        return RoomOpenDelegate.ValidationResult(true, null)
      }
    }
    return _openDelegate
  }

  protected override fun createInvalidationTracker(): InvalidationTracker {
    val _shadowTablesMap: MutableMap<String, String> = mutableMapOf()
    val _viewTables: MutableMap<String, Set<String>> = mutableMapOf()
    return InvalidationTracker(this, _shadowTablesMap, _viewTables, "node_progress",
        "practice_days")
  }

  public override fun clearAllTables() {
    super.performClear(false, "node_progress", "practice_days")
  }

  protected override fun getRequiredTypeConverterClasses(): Map<KClass<*>, List<KClass<*>>> {
    val _typeConvertersMap: MutableMap<KClass<*>, List<KClass<*>>> = mutableMapOf()
    _typeConvertersMap.put(NodeProgressDao::class, NodeProgressDao_Impl.getRequiredConverters())
    _typeConvertersMap.put(PracticeDayDao::class, PracticeDayDao_Impl.getRequiredConverters())
    return _typeConvertersMap
  }

  public override fun getRequiredAutoMigrationSpecClasses(): Set<KClass<out AutoMigrationSpec>> {
    val _autoMigrationSpecsSet: MutableSet<KClass<out AutoMigrationSpec>> = mutableSetOf()
    return _autoMigrationSpecsSet
  }

  public override
      fun createAutoMigrations(autoMigrationSpecs: Map<KClass<out AutoMigrationSpec>, AutoMigrationSpec>):
      List<Migration> {
    val _autoMigrations: MutableList<Migration> = mutableListOf()
    return _autoMigrations
  }

  public override fun nodeProgressDao(): NodeProgressDao = _nodeProgressDao.value

  public override fun practiceDayDao(): PracticeDayDao = _practiceDayDao.value
}
