package com.kingzcheung.xime.commitsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommitSyncConfigTest {
    @Test
    fun dayFromFileName_parsesDayFiles() {
        assertEquals(
            "2026-12-26",
            CommitSyncConfig.dayFromFileName("records_Xiaomi_24129_abcd_2026-12-26.json.enc"),
        )
        assertNull(CommitSyncConfig.dayFromFileName("records_abcd.json.enc"))
        assertNull(CommitSyncConfig.dayFromFileName("other.txt"))
    }

    @Test
    fun uploadInterval_growsWithFileSize() {
        assertEquals(CommitSyncConfig.UPLOAD_INTERVAL_MS, CommitSyncConfig.uploadIntervalMs(1024))
        assertEquals(60L * 60_000L, CommitSyncConfig.uploadIntervalMs(64L * 1024))
        assertEquals(2L * 60 * 60_000L, CommitSyncConfig.uploadIntervalMs(200L * 1024))
        assertEquals(3L * 60 * 60_000L, CommitSyncConfig.uploadIntervalMs(600L * 1024))
    }

    @Test
    fun remoteFileName_sanitizesModel() {
        val name = CommitSyncConfig.remoteFileName("Xiaomi/14 Pro", "abcd1234", "2026-12-26")
        assertEquals("records_Xiaomi_14_Pro_abcd1234_2026-12-26.json.enc", name)
    }

    @Test
    fun mapSealReason_sendVariants() {
        assertEquals(CommitRecord.SEAL_SEND, CommitRecord.mapSealReason("ime_action_send"))
        assertEquals(CommitRecord.SEAL_SEND, CommitRecord.mapSealReason("ctrl_enter_send"))
        assertEquals(CommitRecord.SEAL_EMPTY, CommitRecord.mapSealReason("host_cleared"))
        assertEquals(CommitRecord.SEAL_FINISH, CommitRecord.mapSealReason("finish_input"))
    }
}
