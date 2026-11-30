package com.filament.sense.data.ble

import com.welie.blessed.GattStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class CmdWriteErrorTest {
    @Test
    fun onlyFullQueueIsBusy() {
        assertEquals("queue_full", cmdWriteError(GattStatus.PREPARE_QUEUE_FULL).code)
        assertEquals(STALE_GATT, cmdWriteError(GattStatus.WRITE_NOT_PERMITTED).code)
        assertEquals(STALE_GATT, cmdWriteError(GattStatus.INVALID_HANDLE).code)
        assertEquals("write_failed", cmdWriteError(GattStatus.INSUFFICIENT_ENCRYPTION).code)
    }
}
