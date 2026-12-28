package com.example.ndicontroller.ui

import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.example.ndicontroller.video.H264Decoder
import com.example.ndicontroller.video.RtspH264Client

/** Owns the RTSP client + decoder for one URL; lives while the TextureView has a surface. */
private class VideoSession(
    url: String,
    private val onError: (String?) -> Unit,
    private val onState: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val uri = url.toUri()
    private var client: RtspH264Client? = null
    private var decoder: H264Decoder? = null
    private var surface: Surface? = null
    @Volatile private var sawKeyFrame = false

    fun attach(texture: SurfaceTexture) {
        detach()
        val s = Surface(texture)
        surface = s
        val dec = H264Decoder(s) { main.post { onState("playing"); onError(null) } }
        try { dec.start() } catch (e: Exception) {
            Log.e(TAG, "decoder start failed", e)
            main.post { onError("Decoder: ${e.message}") }
            return
        }
        decoder = dec
        sawKeyFrame = false
        client = RtspH264Client(
            host = uri.host ?: "",
            port = if (uri.port > 0) uri.port else 554,
            path = uri.path ?: "/",
            onFrame = { data, ts, key ->
                if (key) sawKeyFrame = true
                // Start decoding at the first keyframe (it carries SPS/PPS); earlier frames are undecodable.
                if (sawKeyFrame) decoder?.queue(data, ts)
            },
            onState = { st ->
                Log.i(TAG, "rtsp: $st")
                main.post {
                    if (st.startsWith("error")) onError(st) else onState(st)
                    if (st == "playing") onError(null) // also clears the error after a reconnect
                }
            },
        ).also { it.start() }
    }

    fun detach() {
        client?.stop(); client = null
        decoder?.stop(); decoder = null
        surface?.release(); surface = null
    }

    private companion object { const val TAG = "RtspVideo" }
}

/**
 * Live preview of the camera's RTSP stream. Touch is left to the parent so the PTZ zones keep working.
 * Uses a TextureView (part of the normal view hierarchy) so overlays draw on top reliably.
 */
@Composable
fun RtspVideo(
    url: String,
    onError: (String?) -> Unit,
    onState: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val session = remember(url) { VideoSession(url, onError, onState) }
    DisposableEffect(session) { onDispose { session.detach() } }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // AndroidView runs its factory only once, so without the key a new URL (camera at another IP) would
        // leave the TextureView driving the old, detached session and the new one would never start.
        key(session) {
            AndroidView(
                modifier = Modifier.aspectRatio(16f / 9f),
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isClickable = false
                        isFocusable = false
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = session.attach(st)
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { session.detach(); return true }
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        }
                    }
                },
            )
        }
    }
}
