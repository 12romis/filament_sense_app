package com.filament.sense.data.ble.protocol

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EvtAndCommandTest {

    private fun frames(message: String, payload: Int, id: Int): List<ByteArray> {
        val data = message.toByteArray(Charsets.UTF_8)
        val chunk = payload - 2
        val parts = data.toList().chunked(chunk)
        return parts.mapIndexed { i, part ->
            byteArrayOf(if (i + 1 < parts.size) 1 else 0, id.toByte()) + part.toByteArray()
        }
    }

    @Test
    fun reassemblesFragmentsIncludingUtf8() {
        val msg = """{"evt":"print","type":"started","file":"Котушка_plate_1.gcode"}"""
        val r = EvtReassembler()
        val parts = frames(msg, payload = 20, id = 7)
        assertTrue(parts.size > 3)
        parts.dropLast(1).forEach { assertNull(r.push(it)) }
        assertEquals(msg, r.push(parts.last()))
    }

    @Test
    fun newMessageIdDropsUnfinishedOne() {
        val r = EvtReassembler()
        assertNull(r.push(byteArrayOf(1, 1) + "{\"a\"".toByteArray()))
        assertEquals("{}", r.push(byteArrayOf(0, 2) + "{}".toByteArray()))
        assertNull(r.push(byteArrayOf(0)))
    }

    @Test
    fun overflowIsDropped() {
        val r = EvtReassembler(maxMessage = 10)
        assertNull(r.push(byteArrayOf(1, 3) + ByteArray(8)))
        assertNull(r.push(byteArrayOf(0, 3) + ByteArray(8)))
    }

    @Test
    fun parsesResponsesAndEvents() {
        val ok = DeviceMessage.parse("""{"seq":12,"ok":true,"res":{"gross":1243.1}}""") as DeviceMessage.Response
        assertEquals(12, ok.seq)
        assertTrue(ok.ok)
        assertEquals(1243.1, ok.res.getDouble("gross"), 0.01)
        val err = DeviceMessage.parse("""{"seq":13,"ok":false,"err":"not_stable","msg":"x"}""") as DeviceMessage.Response
        assertEquals("not_stable", err.err)
        val ev = DeviceMessage.parse("""{"evt":"spool_removed","gross":3.0}""") as DeviceMessage.Event
        assertEquals("spool_removed", ev.name)
        assertNull(DeviceMessage.parse("not json"))
        assertNull(DeviceMessage.parse("""{"foo":1}"""))
    }

    @Test
    fun commandJsonEscapesUserText() {
        val text = CommandJson.build(5, "new_spool", JSONObject().put("name", "PLA \"Matte\" \\ black"))
        val back = JSONObject(text)
        assertEquals(5, back.getInt("seq"))
        assertEquals("new_spool", back.getString("cmd"))
        assertEquals("PLA \"Matte\" \\ black", back.getString("name"))
    }

    @Test
    fun namesAreCutByUtf8Bytes() {
        val name = "Котушка eSun PLA+ чорна матова"
        val cut = CommandJson.utf8Prefix(name)
        assertTrue(cut.toByteArray(Charsets.UTF_8).size <= 31)
        assertTrue(name.startsWith(cut))
        assertEquals("abc", CommandJson.utf8Prefix("abc"))
        assertEquals("ї", CommandJson.utf8Prefix("їж", 3))  // never splits a 2-byte letter
    }
}
