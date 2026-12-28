package com.lumen.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer

class CameraFrameAnalyzerTest {

    @Test
    fun sampleYPlaneLuminance_computesMeanAcrossUnsignedBytes() {
        val bytes = ByteArray(32) { i -> if (i < 16) 200.toByte() else 100.toByte() }
        val buffer = ByteBuffer.wrap(bytes)
        val mean = CameraFrameAnalyzer.sampleYPlaneLuminance(buffer, stride = 1)
        assertEquals(150.0, mean!!, 0.001)
    }

    @Test
    fun sampleYPlaneLuminance_returnsNullOnEmptyBuffer() {
        val empty = ByteBuffer.allocate(0)
        assertNull(CameraFrameAnalyzer.sampleYPlaneLuminance(empty))
    }
}
