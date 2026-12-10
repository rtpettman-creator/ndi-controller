package com.example.ndicontroller.video

import java.io.ByteArrayOutputStream

/**
 * Turns RTP packets carrying H.264 (RFC 6184: single NAL, STAP-A, FU-A) into Annex-B access units
 * (00 00 00 01 + NAL ...), one per video frame, ready for MediaCodec.
 *
 * Assumes in-order delivery (RTSP over TCP).
 */
class H264Depacketizer(
    private val onFrame: (data: ByteArray, rtpTimestamp: Long, isKeyFrame: Boolean) -> Unit,
) {
    private val frame = ByteArrayOutputStream()
    private var fragment: ByteArrayOutputStream? = null
    private var hasKey = false
    private var currentTs = -1L

    fun push(rtp: ByteArray, length: Int) {
        if (length < 12) return
        val b0 = rtp[0].toInt() and 0xff
        val csrc = b0 and 0x0f
        val hasExt = b0 and 0x10 != 0
        val hasPad = b0 and 0x20 != 0
        val marker = rtp[1].toInt() and 0x80 != 0
        val ts = ((rtp[4].toLong() and 0xff) shl 24) or ((rtp[5].toLong() and 0xff) shl 16) or
            ((rtp[6].toLong() and 0xff) shl 8) or (rtp[7].toLong() and 0xff)

        var p = 12 + 4 * csrc
        if (hasExt) {
            if (p + 4 > length) return
            val words = ((rtp[p + 2].toInt() and 0xff) shl 8) or (rtp[p + 3].toInt() and 0xff)
            p += 4 + 4 * words
        }
        var end = length
        if (hasPad) end -= rtp[length - 1].toInt() and 0xff
        if (p >= end) return

        // A new timestamp without a marker bit on the previous packet: close the previous frame.
        if (currentTs != -1L && ts != currentTs && frame.size() > 0) flush()
        currentTs = ts

        when (val type = rtp[p].toInt() and 0x1f) {
            in 1..23 -> addNal(rtp, p, end - p)
            24 -> { // STAP-A
                var q = p + 1
                while (q + 2 <= end) {
                    val size = ((rtp[q].toInt() and 0xff) shl 8) or (rtp[q + 1].toInt() and 0xff)
                    q += 2
                    if (size <= 0 || q + size > end) break
                    addNal(rtp, q, size)
                    q += size
                }
            }
            28 -> { // FU-A
                if (p + 2 > end) return
                val indicator = rtp[p].toInt() and 0xff
                val header = rtp[p + 1].toInt() and 0xff
                val start = header and 0x80 != 0
                val last = header and 0x40 != 0
                val nalType = header and 0x1f
                if (start) {
                    fragment = ByteArrayOutputStream().also {
                        it.write((indicator and 0xe0) or nalType)
                    }
                }
                val f = fragment ?: return // lost the start; ignore until the next one
                f.write(rtp, p + 2, end - p - 2)
                if (last) {
                    val nal = f.toByteArray()
                    fragment = null
                    addNal(nal, 0, nal.size)
                }
            }
            else -> Unit // unsupported type (e.g. 25, 26, 27, 29)
        }
        if (marker) flush()
    }

    private fun addNal(src: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        val type = src[offset].toInt() and 0x1f
        if (type == 5) hasKey = true
        frame.write(START_CODE)
        frame.write(src, offset, length)
    }

    private fun flush() {
        if (frame.size() > 0) onFrame(frame.toByteArray(), currentTs, hasKey)
        frame.reset()
        hasKey = false
        currentTs = -1L
    }

    private companion object {
        val START_CODE = byteArrayOf(0, 0, 0, 1)
    }
}
