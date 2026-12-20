package com.cartographer.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cartographer.app.domain.NodeState
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "node_progress")
data class NodeProgressEntity(
    @PrimaryKey val nodeId: String,
    val state: NodeState = NodeState.UNEXPLORED,
    val stagesClearedMask: Int = 0, // Bitmask: 1=Ghost, 2=Anchor, 4=Split, 8=Boss
    val lastPracticedEpochMs: Long = 0L,
    val bossSnapshotPath: String? = null
)

@Serializable
@Entity(tableName = "practice_days")
data class PracticeDayEntity(
    @PrimaryKey val epochDay: Long,
    val drillsCompleted: Int = 1,
    val lastPracticedEpochMs: Long = 0L
)
