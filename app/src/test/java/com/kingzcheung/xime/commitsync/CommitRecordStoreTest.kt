package com.kingzcheung.xime.commitsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CommitRecordStoreTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clearPrefs() {
        app.getSharedPreferences("commitsync", 0).edit().clear().commit()
        CommitRecordStore.localFile(app).parentFile?.listFiles()?.forEach { it.delete() }
    }

    @Test
    fun appendThenSeal_writesDayFileAndMarksDirty() {
        val day = CommitSyncConfig.dayKey()
        val latch = CountDownLatch(1)
        CommitRecordStore.append(app, "你好", isPaste = false, pkg = "com.tencent.mm")
        // seal flushes coalesce buffer
        CommitRecordStore.seal(app, "ime_action_send")
        // store uses background executor — wait for file
        var ok = false
        repeat(40) {
            if (CommitRecordStore.localFile(app, day).isFile &&
                CommitSyncPrefs.pendingCount(app) > 0
            ) {
                ok = true
                latch.countDown()
                return@repeat
            }
            Thread.sleep(50)
        }
        assertTrue("day file should appear", ok || latch.await(3, TimeUnit.SECONDS))
        assertTrue(CommitSyncPrefs.dirtyDays(app).contains(day))
        val payload = CommitRecordStore.readPayload(app, day)
        assertTrue(payload.records.isNotEmpty())
        assertEquals("你好", payload.records.last().text)
        assertEquals(CommitRecord.SEAL_SEND, payload.records.last().seal)
        assertEquals("com.tencent.mm", payload.records.last().pkg)
    }

    @Test
    fun paste_writesSeparateRecordImmediately() {
        val day = CommitSyncConfig.dayKey()
        CommitRecordStore.append(app, "粘贴内容", isPaste = true, pkg = "com.example")
        var text = ""
        repeat(40) {
            val p = CommitRecordStore.readPayload(app, day)
            if (p.records.any { it.type == CommitRecord.TYPE_PASTE }) {
                text = p.records.first { it.type == CommitRecord.TYPE_PASTE }.text
                break
            }
            Thread.sleep(50)
        }
        assertEquals("粘贴内容", text)
    }
}
