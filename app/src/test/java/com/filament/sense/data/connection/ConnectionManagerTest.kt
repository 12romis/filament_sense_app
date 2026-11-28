package com.filament.sense.data.connection

import com.filament.sense.domain.model.ConnectionPhase
import com.filament.sense.domain.model.DeviceState
import com.filament.sense.fakes.FakeDeviceConnector
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionManagerTest {
    private val connector = FakeDeviceConnector()
    private val foreground = MutableStateFlow(true)

    private fun TestScope.manager(): ConnectionManager =
        ConnectionManager(connector, foreground, backgroundScope).also { it.start(); runCurrent() }

    @Test
    fun connectsWhenVisible() = runTest {
        val m = manager()
        assertEquals(1, connector.connectCalls)
        assertEquals(ConnectionPhase.CONNECTED, m.phase.value)
    }

    @Test
    fun noKnownDeviceStaysIdle() = runTest {
        connector.mac = null
        val m = manager()
        assertEquals(0, connector.connectCalls)
        assertEquals(ConnectionPhase.IDLE, m.phase.value)
    }

    @Test
    fun retriesWithBackoffThenFails() = runTest {
        repeat(3) { connector.outcomes.addLast(DeviceState.DISCONNECTED) }
        val m = manager()
        assertEquals(1, connector.connectCalls)
        assertEquals(ConnectionPhase.RETRY_WAIT, m.phase.value)
        advanceTimeBy(1_001); runCurrent()
        assertEquals(2, connector.connectCalls)
        advanceTimeBy(3_001); runCurrent()
        assertEquals(3, connector.connectCalls)
        assertEquals(ConnectionPhase.FAILED, m.phase.value)

        m.retry(); runCurrent()  // the "Connect" button
        assertEquals(4, connector.connectCalls)
        assertEquals(ConnectionPhase.CONNECTED, m.phase.value)
    }

    @Test
    fun attemptThatNeverAnswersTimesOut() = runTest {
        connector.outcomes.addLast(DeviceState.CONNECTING)
        val m = manager()
        assertEquals(ConnectionPhase.CONNECTING, m.phase.value)
        advanceTimeBy(12_001); runCurrent()
        advanceTimeBy(1_001); runCurrent()
        assertEquals(2, connector.connectCalls)
        assertEquals(ConnectionPhase.CONNECTED, m.phase.value)
    }

    @Test
    fun backgroundPausesOnlyAfterGrace() = runTest {
        val m = manager()
        foreground.value = false; runCurrent()
        advanceTimeBy(29_000); runCurrent()
        assertEquals(DeviceState.CONNECTED, connector.deviceState.value)  // quick app switch keeps the link
        advanceTimeBy(1_001); runCurrent()
        assertEquals(DeviceState.DISCONNECTED, connector.deviceState.value)
        assertEquals(ConnectionPhase.PAUSED, m.phase.value)

        foreground.value = true; runCurrent()
        assertEquals(2, connector.connectCalls)
        assertEquals(ConnectionPhase.CONNECTED, m.phase.value)
    }

    @Test
    fun shortBackgroundKeepsTheLink() = runTest {
        val m = manager()
        foreground.value = false; runCurrent()
        advanceTimeBy(10_000); runCurrent()
        foreground.value = true; runCurrent()
        advanceTimeBy(60_000); runCurrent()
        assertEquals(1, connector.connectCalls)
        assertEquals(ConnectionPhase.CONNECTED, m.phase.value)
    }

    @Test
    fun userDisconnectStopsAutomaticReconnects() = runTest {
        val m = manager()
        m.disconnectByUser(); runCurrent()
        assertEquals(ConnectionPhase.IDLE, m.phase.value)
        foreground.value = false; runCurrent()
        foreground.value = true; runCurrent()
        assertEquals(1, connector.connectCalls)
    }

    @Test
    fun unexpectedDropReconnectsImmediately() = runTest {
        val m = manager()
        connector.deviceState.value = DeviceState.DISCONNECTED; runCurrent()
        assertEquals(2, connector.connectCalls)
        assertEquals(ConnectionPhase.CONNECTED, m.phase.value)
    }

    @Test
    fun rejectedPairingIsNotRetriedAutomatically() = runTest {
        connector.outcomes.addLast(DeviceState.DISCONNECTED)
        connector.linkIssue.value = com.filament.sense.domain.model.LinkIssue.PAIRING_REQUIRED
        val m = manager()
        advanceTimeBy(10_000); runCurrent()
        assertEquals(1, connector.connectCalls)
        assertEquals(ConnectionPhase.FAILED, m.phase.value)
    }
}
