package com.cartographer.app

import com.cartographer.app.data.ProgressBackupCodec
import com.cartographer.app.data.ProgressBackupPayload
import com.cartographer.app.data.db.NodeProgressEntity
import com.cartographer.app.data.db.PracticeDayEntity
import com.cartographer.app.domain.NodeState
import com.cartographer.app.domain.StageMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressBackupTest {

    @Test
    fun `backup codec round-trips node progress and practice days`() {
        val payload = ProgressBackupPayload(
            exportedAtEpochMs = 1766000000000L,
            nodeProgress = listOf(
                NodeProgressEntity("T1.1", NodeState.COMPLETED, StageMask.ALL_CLEARED, 1766000000000L, "/files/t1_1.png"),
                NodeProgressEntity("T1.2", NodeState.IN_PROGRESS, StageMask.GHOST_TRACE, 1766000001000L, null)
            ),
            practiceDays = listOf(
                PracticeDayEntity(epochDay = 20442L, drillsCompleted = 3, lastPracticedEpochMs = 1766000001000L)
            )
        )

        val encoded = ProgressBackupCodec.encode(payload)
        val decoded = ProgressBackupCodec.decode(encoded)
        assertTrue(decoded.isSuccess)
        assertEquals(payload, decoded.getOrThrow())
    }

    @Test
    fun `backup codec rejects unsupported schema version`() {
        val badJson = """{"schemaVersion":99,"exportedAtEpochMs":0,"nodeProgress":[],"practiceDays":[]}"""
        val decoded = ProgressBackupCodec.decode(badJson)
        assertTrue(decoded.isFailure)
    }
}
