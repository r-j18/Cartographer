package com.cartographer.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.cartographer.app.domain.NodeState

class CartographerConverters {
    @TypeConverter
    fun fromNodeState(state: NodeState): String = state.name

    @TypeConverter
    fun toNodeState(raw: String): NodeState =
        runCatching { NodeState.valueOf(raw) }.getOrDefault(NodeState.UNEXPLORED)
}

@Database(
    entities = [NodeProgressEntity::class, PracticeDayEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(CartographerConverters::class)
abstract class CartographerDatabase : RoomDatabase() {
    abstract fun nodeProgressDao(): NodeProgressDao
    abstract fun practiceDayDao(): PracticeDayDao

    companion object {
        fun create(context: Context): CartographerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CartographerDatabase::class.java,
                "cartographer.db"
            ).build()
        }
    }
}
