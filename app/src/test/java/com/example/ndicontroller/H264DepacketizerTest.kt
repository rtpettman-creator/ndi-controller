package com.example.ndicontroller

import com.example.ndicontroller.video.H264Depacketizer
import com.example.ndicontroller.video.RtspH264Client
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class H264DepacketizerTest {
    private class Out(val data: ByteArray, val ts: Long, val key: Boolean)

    private fun rtp(payload: ByteArray, ts: Long, marker: Boolean): ByteArray {
        val h = ByteArray(12)
        h[0] = 0x80.toByte()
        h[1] = (96 or (if (marker) 0x80 else 0)).toByte()
        h[4] = (ts shr 24).toByte(); h[5] = (ts shr 16).toByte(); h[6] = (ts shr 8).toByte(); h[7] = ts.toByte()
        return h + payload
    }

    private fun run(vararg packets: ByteArray): List<Out> {
        val out = ArrayList<Out>()
        val d = H264Depacketizer { data, ts, key -> out.add(Out(data, ts, key)) }
        packets.forEach { d.push(it, it.size) }
        return out
    }

    private val sc = byteArrayOf(0, 0, 0, 1)

    @Test fun stapAWithSpsPpsThenFragmentedIdr() {
        val sps = byteArrayOf(0x67, 1, 2, 3)
        val pps = byteArrayOf(0x68, 9)
        val stap = byteArrayOf(24, 0, sps.size.toByte()) + sps + byteArrayOf(0, pps.size.toByte()) + pps
        // IDR NAL: header 0x65 + 6 payload bytes, split into two FU-A fragments
        val fu1 = byteArrayOf(0x7c, 0x85.toByte(), 10, 11, 12) // S=1, type 5
        val fu2 = byteArrayOf(0x7c, 0x45, 13, 14, 15)          // E=1, type 5
        val out = run(rtp(stap, 1000, false), rtp(fu1, 1000, false), rtp(fu2, 1000, true))
        assertEquals(1, out.size)
        assertTrue(out[0].key)
        assertEquals(1000L, out[0].ts)
        val expected = sc + sps + sc + pps + sc + byteArrayOf(0x65, 10, 11, 12, 13, 14, 15)
        assertArrayEquals(expected, out[0].data)
    }

    @Test fun singleNalPFrameIsNotKey() {
        val nal = byteArrayOf(0x41, 5, 6, 7)
        val out = run(rtp(nal, 2000, true))
        assertEquals(1, out.size)
        assertFalse(out[0].key)
        assertArrayEquals(sc + nal, out[0].data)
    }

    @Test fun newTimestampWithoutMarkerClosesPreviousFrame() {
        val a = byteArrayOf(0x41, 1)
        val b = byteArrayOf(0x41, 2)
        val out = run(rtp(a, 1, false), rtp(b, 2, true))
        assertEquals(2, out.size)
        assertArrayEquals(sc + a, out[0].data)
        assertArrayEquals(sc + b, out[1].data)
    }

    @Test fun sdpVideoControlIgnoresAudioTrack() {
        val sdp = "v=0\r\nm=video 0 RTP/AVP 26\r\na=control:trackID=0\r\nm=audio 0 RTP/AVP 104\r\na=control:trackID=1\r\n"
        assertEquals("trackID=0", RtspH264Client.videoControl(sdp))
    }
}
