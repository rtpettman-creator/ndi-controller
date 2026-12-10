package com.example.ndicontroller.video

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Minimal RTSP client for this camera: RTP over the RTSP TCP connection (interleaved), H.264 video only.
 *
 * Why custom: the RL500's RTSP description claims JPEG but the packets are H.264 (payload type 96), which
 * makes standard players (Media3, VLC) fail. We ignore the advertised codec and depacketize H.264.
 * Reconnects automatically until [stop] is called.
 */
class RtspH264Client(
    private val host: String,
    private val port: Int,
    private val path: String,
    private val onFrame: (data: ByteArray, rtpTimestamp: Long, isKeyFrame: Boolean) -> Unit,
    private val onState: (String) -> Unit,
) {
    @Volatile private var running = false
    @Volatile private var socket: Socket? = null
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ runLoop() }, "rtsp-h264").also { it.start() }
    }

    fun stop() {
        running = false
        try { socket?.close() } catch (_: IOException) {}
        thread?.join(1500)
        thread = null
    }

    private fun runLoop() {
        var backoff = 500L
        while (running) {
            try {
                onState("connecting")
                session()
            } catch (e: Exception) {
                if (running) onState("error: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                try { socket?.close() } catch (_: IOException) {}
            }
            if (!running) break
            try { Thread.sleep(backoff) } catch (_: InterruptedException) { return }
            backoff = (backoff * 2).coerceAtMost(5000L)
        }
    }

    private fun session() {
        val sock = Socket()
        socket = sock
        sock.tcpNoDelay = true
        sock.connect(InetSocketAddress(host, port), 3000)
        sock.soTimeout = 5000
        val input = BufferedInputStream(sock.getInputStream(), 1 shl 16)
        val output = sock.getOutputStream()
        val base = "rtsp://$host:$port$path"
        var cseq = 0
        var sessionId: String? = null

        fun request(method: String, url: String, extra: String = ""): Response {
            cseq++
            val sessionHeader = sessionId?.let { "Session: $it\r\n" } ?: ""
            val text = "$method $url RTSP/1.0\r\nCSeq: $cseq\r\n${sessionHeader}User-Agent: NdiController\r\n$extra\r\n"
            synchronized(output) { output.write(text.toByteArray()); output.flush() }
            return readResponse(input)
        }

        val describe = request("DESCRIBE", base, "Accept: application/sdp\r\n")
        if (describe.status != 200) throw IOException("DESCRIBE ${describe.status}")
        val control = videoControl(String(describe.body)) ?: "trackID=0"
        val trackUrl = if (control.startsWith("rtsp://")) control else "$base/$control"

        val setup = request("SETUP", trackUrl, "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n")
        if (setup.status != 200) throw IOException("SETUP ${setup.status}")
        sessionId = setup.headers["session"]?.substringBefore(';')?.trim()

        val play = request("PLAY", base, "Range: npt=0.000-\r\n")
        if (play.status != 200) throw IOException("PLAY ${play.status}")
        onState("playing")

        val depacketizer = H264Depacketizer(onFrame)
        val packet = ByteArray(1 shl 16)
        var lastKeepAlive = System.nanoTime()

        while (running) {
            if (System.nanoTime() - lastKeepAlive > 20_000_000_000L) {
                lastKeepAlive = System.nanoTime()
                cseq++
                val text = "GET_PARAMETER $base RTSP/1.0\r\nCSeq: $cseq\r\nSession: $sessionId\r\n\r\n"
                synchronized(output) { output.write(text.toByteArray()); output.flush() }
            }
            val b = input.read()
            if (b < 0) throw IOException("connection closed")
            when (b) {
                '$'.code -> {
                    val channel = input.readByteOrThrow()
                    val len = (input.readByteOrThrow() shl 8) or input.readByteOrThrow()
                    if (len > packet.size) throw IOException("oversized packet $len")
                    input.readFully(packet, len)
                    if (channel == 0) depacketizer.push(packet, len)
                }
                'R'.code -> readResponseRest(input) // reply to our keep-alive; ignore
                else -> throw IOException("unexpected byte $b in stream")
            }
        }
        try { request("TEARDOWN", base) } catch (_: Exception) {}
    }

    private class Response(val status: Int, val headers: Map<String, String>, val body: ByteArray)

    private fun readResponse(input: BufferedInputStream): Response {
        val first = readLine(input)
        val status = first.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("bad reply: $first")
        return readHeadersAndBody(input, status)
    }

    /** Called after the leading 'R' of "RTSP/1.0 ..." was consumed. */
    private fun readResponseRest(input: BufferedInputStream) {
        val rest = readLine(input) // "TSP/1.0 200 OK"
        val status = rest.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
        readHeadersAndBody(input, status)
    }

    private fun readHeadersAndBody(input: BufferedInputStream, status: Int): Response {
        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input)
            if (line.isEmpty()) break
            val i = line.indexOf(':')
            if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) throw IOException("connection closed")
            read += n
        }
        return Response(status, headers, body)
    }

    private fun readLine(input: BufferedInputStream): String {
        val sb = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) throw IOException("connection closed")
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.write(b)
            if (sb.size() > 8192) throw IOException("line too long")
        }
        return sb.toString()
    }

    private fun BufferedInputStream.readByteOrThrow(): Int {
        val b = read()
        if (b < 0) throw IOException("connection closed")
        return b
    }

    private fun BufferedInputStream.readFully(buf: ByteArray, len: Int) {
        var off = 0
        while (off < len) {
            val n = read(buf, off, len - off)
            if (n < 0) throw IOException("connection closed")
            off += n
        }
    }

    companion object {
        /** Control attribute of the first video media section in an SDP, if any. */
        internal fun videoControl(sdp: String): String? {
            var inVideo = false
            for (raw in sdp.lineSequence()) {
                val line = raw.trim()
                if (line.startsWith("m=")) inVideo = line.startsWith("m=video")
                else if (inVideo && line.startsWith("a=control:")) return line.removePrefix("a=control:").trim()
            }
            return null
        }
    }
}
