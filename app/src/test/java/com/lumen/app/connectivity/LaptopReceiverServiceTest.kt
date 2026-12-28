package com.lumen.app.connectivity

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataOutputStream
import java.net.Socket

class LaptopReceiverServiceTest {

    @Test
    fun receiver_receivesFramedPayloadAndStopsCleanly() = runBlocking {
        val port = 18981
        val receiver = LaptopReceiverService(port = port)
        val received = mutableListOf<ByteArray>()

        val serverJob = async {
            receiver.startListening { bytes ->
                received.add(bytes)
            }
        }

        // Wait until socket starts listening
        repeat(20) {
            if (receiver.telemetry.value.isListening) return@repeat
            delay(25)
        }
        assertTrue("Receiver should be listening", receiver.telemetry.value.isListening)

        val payload = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        Socket("127.0.0.1", port).use { client ->
            val out = DataOutputStream(client.getOutputStream())
            out.writeInt(payload.size)
            out.write(payload)
            out.flush()
            delay(80)
        }

        serverJob.await()

        assertEquals(1, received.size)
        assertArrayEquals(payload, received[0])
        assertEquals(1L, receiver.telemetry.value.receivedFrames)
        assertFalse("Receiver should stop cleanly on client disconnect", receiver.telemetry.value.isListening)
        assertEquals(null, receiver.telemetry.value.error)
    }

    @Test
    fun receiver_canRestartOnSamePortWithoutBindError() = runBlocking {
        val port = 18982
        val receiver = LaptopReceiverService(port = port)

        val firstJob = async { receiver.startListening {} }
        repeat(20) {
            if (receiver.telemetry.value.isListening) return@repeat
            delay(25)
        }
        receiver.stop()
        firstJob.await()
        assertFalse(receiver.telemetry.value.isListening)

        val secondJob = async { receiver.startListening {} }
        repeat(20) {
            if (receiver.telemetry.value.isListening) return@repeat
            delay(25)
        }
        assertTrue("Receiver should rebind cleanly after stop", receiver.telemetry.value.isListening)
        assertEquals(null, receiver.telemetry.value.error)
        receiver.stop()
        secondJob.await()
    }
}
