package com.example.ndicontroller

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.example.ndicontroller.camera.DelegatingCameraControl
import com.example.ndicontroller.camera.FakePtzControl
import com.example.ndicontroller.camera.PtzController
import com.example.ndicontroller.http.CameraHttp
import com.example.ndicontroller.http.CredentialStore
import com.example.ndicontroller.ndi.NdiFinder
import com.example.ndicontroller.ndi.NdiPtzControl
import com.example.ndicontroller.ndi.NdiReceiver
import com.example.ndicontroller.ndi.NdiSource
import com.example.ndicontroller.camera.ZoomDirection
import com.example.ndicontroller.ui.AboutDialog
import com.example.ndicontroller.ui.HoldButton
import com.example.ndicontroller.ui.PresetBar
import com.example.ndicontroller.ui.RtspVideo
import com.example.ndicontroller.ui.TermsDialog
import com.example.ndicontroller.ui.VideoTouchSurface
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val fake = FakePtzControl()
    private val camera = DelegatingCameraControl(fake)
    private val receiver = NdiReceiver()
    private lateinit var controller: PtzController
    private var multicastLock: WifiManager.MulticastLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = PtzController(camera, lifecycleScope)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())

        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val creds = CredentialStore(this)

        setContent {
            // Neutral dark buttons instead of Material's default purple.
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF2E3440),
                    onPrimary = Color.White,
                    surface = Color(0xFF1B1F27),
                ),
            ) {
            ControllerScreen(
                initialIp = prefs.getString("camera_ip", "") ?: "",
                onIpChanged = { prefs.edit().putString("camera_ip", it.trim()).apply() },
                initialUser = creds.username,
                onUserChanged = { creds.username = it.trim() },
                onPasswordChanged = { creds.password = it },
                initialPresetNumbers = prefs.getString("preset_numbers", "") ?: "",
                onPresetNumbersChanged = { prefs.edit().putString("preset_numbers", it).apply() },
                initialControlsVisible = prefs.getBoolean("controls_visible", true),
                onControlsVisibleChanged = { prefs.edit().putBoolean("controls_visible", it).apply() },
                initialTermsAccepted = prefs.getBoolean("terms_accepted_v1", false),
                onTermsAccepted = { prefs.edit().putBoolean("terms_accepted_v1", true).apply() },
                onExit = { finish() },
                initialShowDebug = prefs.getBoolean("show_debug", false),
                onShowDebugChanged = { prefs.edit().putBoolean("show_debug", it).apply() },
                fake = fake,
                receiver = receiver,
                controller = controller,
                initialSource = prefs.getString("source_name", null)?.takeIf { it.isNotBlank() }?.let {
                    NdiSource(it, prefs.getString("source_url", "") ?: "")
                },
                onSelectSource = { source ->
                    prefs.edit().putString("source_name", source.name).putString("source_url", source.url).apply()
                    receiver.connect(source)
                    val host = hostOf(source.url).ifBlank { hostOf((prefs.getString("camera_ip", "") ?: "").substringBefore(',')) }
                    val http = if (host.isNotBlank()) CameraHttp(host) { creds.username to creds.password } else null
                    camera.target = NdiPtzControl(receiver, http)
                },
                onDisconnect = {
                    // An explicit disconnect also turns off auto-connect until a camera is picked again.
                    prefs.edit().remove("source_name").remove("source_url").apply()
                    receiver.disconnect()
                    camera.target = fake
                },
            )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // mDNS discovery needs the multicast lock on most Android devices.
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("ndi-discovery").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    /** Never leave the camera moving when we lose the foreground. */
    override fun onStop() {
        controller.stopAll()
        multicastLock?.release()
        multicastLock = null
        super.onStop()
    }

    override fun onDestroy() {
        receiver.disconnect()
        super.onDestroy()
    }
}

@Composable
private fun ControllerScreen(
    initialIp: String,
    onIpChanged: (String) -> Unit,
    initialUser: String,
    onUserChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    initialPresetNumbers: String,
    onPresetNumbersChanged: (String) -> Unit,
    initialControlsVisible: Boolean,
    onControlsVisibleChanged: (Boolean) -> Unit,
    initialTermsAccepted: Boolean,
    onTermsAccepted: () -> Unit,
    onExit: () -> Unit,
    initialShowDebug: Boolean,
    onShowDebugChanged: (Boolean) -> Unit,
    initialSource: NdiSource?,
    fake: FakePtzControl,
    receiver: NdiReceiver,
    controller: PtzController,
    onSelectSource: (NdiSource) -> Unit,
    onDisconnect: () -> Unit,
) {
    val connected by receiver.connected.collectAsState()
    val ptzSupported by receiver.ptzSupported.collectAsState()
    val log by fake.log.collectAsState()
    val scope = rememberCoroutineScope()

    var panelOpen by remember { mutableStateOf(true) }
    var sources by remember { mutableStateOf<List<NdiSource>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var extraIp by remember { mutableStateOf(initialIp) }
    var status by remember { mutableStateOf("Not connected") }
    var showDebug by remember { mutableStateOf(initialShowDebug) }
    var termsAccepted by remember { mutableStateOf(initialTermsAccepted) }
    var showAbout by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(initialControlsVisible) }
    var user by remember { mutableStateOf(initialUser) }
    var password by remember { mutableStateOf("") } // never shown or read back; stored encrypted
    var presetNumbers by remember { mutableStateOf(initialPresetNumbers) }
    // Camera preset numbers behind buttons 1..6 (default 1..6).
    val presetList = presetNumbers.split(',').mapNotNull { it.trim().toIntOrNull() }
        .let { if (it.size >= 6) it.take(6) else (1..6).toList() }
    var rtspUrl by remember { mutableStateOf<String?>(null) }
    var videoError by remember { mutableStateOf<String?>(null) }
    var videoState by remember { mutableStateOf("-") }
    var lastSourceUrl by remember { mutableStateOf("") }

    fun connectTo(s: NdiSource) {
        onSelectSource(s)
        // NDI address looks like "192.168.111.248:5961"; video comes from the camera's RTSP port.
        val host = hostOf(s.url).ifBlank { hostOf(extraIp.substringBefore(',')) }
        android.util.Log.i("NdiController", "source name='${s.name}' url='${s.url}' -> host='$host'")
        lastSourceUrl = s.url
        videoError = null
        rtspUrl = if (host.isNotBlank()) "rtsp://$host:554/1" else null
        status = "Connecting to ${s.name}…"
        panelOpen = false
    }

    // Reconnect to the last camera automatically when the app opens.
    // (Not before the terms have been accepted.)
    LaunchedEffect(termsAccepted) { if (termsAccepted) initialSource?.let { connectTo(it) } }

    // No opaque background here: the video surface sits behind the window and would be hidden.
    Box(Modifier.fillMaxSize()) {
        VideoTouchSurface(controller = controller, zoomEnabled = !connected || ptzSupported) {
            val url = rtspUrl
            if (url != null) {
                RtspVideo(url = url, onError = { videoError = it }, onState = { videoState = it })
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No video", color = Color.Gray, fontSize = 18.sp)
                }
            }
        }

        // Status + connection panel (dev UI; will become a proper settings sheet).
        Column(
            Modifier.align(Alignment.TopStart).padding(12.dp).width(260.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Button(onClick = { panelOpen = !panelOpen }) { Text(if (panelOpen) "Hide" else "Camera") }
            // Healthy state is debug-only; any problem (not connected, or no PTZ) is always shown in red.
            if (connected && ptzSupported) {
                if (showDebug) Text("NDI connected · PTZ available", color = Color.Green, fontSize = 12.sp)
            } else if (connected) {
                Text("NDI connected · PTZ not reported", color = Color.Red, fontSize = 12.sp)
            } else {
                Text(status, color = Color.Red, fontSize = 12.sp)
            }
            if (panelOpen) {
                OutlinedTextField(
                    value = extraIp,
                    onValueChange = { extraIp = it; onIpChanged(it) },
                    label = { Text("Camera IP (optional)") },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color.White,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                        cursorColor = Color.White,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                    ),
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it; onUserChanged(it) },
                    label = { Text("Camera username (presets)") },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color.White,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                        cursorColor = Color.White,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                    ),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; onPasswordChanged(it) },
                    label = { Text("Camera password (blank = unchanged)") },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color.White,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                        cursorColor = Color.White,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                    ),
                )
                OutlinedTextField(
                    value = presetNumbers,
                    onValueChange = { presetNumbers = it; onPresetNumbersChanged(it) },
                    label = { Text("Preset numbers, e.g. 1,2,3,4,5,6") },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color.White,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                        cursorColor = Color.White,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                    ),
                )
                Button(
                    enabled = !scanning,
                    onClick = {
                        scanning = true
                        status = "Scanning…"
                        scope.launch {
                            sources = NdiFinder.discover(extraIp)
                            status = if (sources.isEmpty()) "No NDI sources found" else "Pick a source"
                            scanning = false
                        }
                    },
                ) { Text(if (scanning) "Scanning…" else "Scan for cameras") }
                sources.forEach { s ->
                    Button(onClick = { connectTo(s) }) {
                        Text(s.name, fontSize = 12.sp)
                    }
                }
                if (connected) Button(onClick = onDisconnect) { Text("Disconnect") }
                Button(onClick = { showAbout = true }) { Text("About & licenses") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = showDebug,
                        onCheckedChange = { showDebug = it; onShowDebugChanged(it) },
                    )
                    Text("  Show debug info", color = Color.White, fontSize = 12.sp)
                }
            }
            if (showDebug) {
                Text("Video: ${rtspUrl ?: "no url (src=$lastSourceUrl)"} [$videoState]", color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp)
            }
            // Errors stay visible even with debug off so a failure is never silent.
            videoError?.let { Text("Video: $it", color = Color.Red, fontSize = 11.sp) }
            if (showDebug && !connected) {
                Text("FAKE CAMERA (no NDI)", color = Color.Yellow, fontSize = 10.sp)
                log.takeLast(4).forEach { Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp) }
            }
        }

        // Zoom and preset buttons sit at the bottom and can be hidden so they never get in the way of the
        // touch zones. Presets are stored on the camera.
        val context = androidx.compose.ui.platform.LocalContext.current
        Column(
            Modifier.align(Alignment.TopEnd).padding(12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Button(onClick = { controller.home() }) { Text("Home") }
            Button(onClick = { controlsVisible = !controlsVisible; onControlsVisibleChanged(controlsVisible) }) {
                Text(if (controlsVisible) "Hide" else "Show")
            }
        }
        if (controlsVisible) {
            // One row: [-] 1 2 3 4 5 6 [+]. Hold - or + to zoom; tap a number to recall, long-press to save.
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HoldButton("\u2212", size = 40.dp,
                    onPress = { controller.setZoom(ZoomDirection.OUT, 0.7f) }, onRelease = { controller.setZoom(null) })
                PresetBar(
                    count = 6, size = 40.dp, spacing = 6.dp,
                    onRecall = { controller.recallPreset(presetList[it - 1]) },
                    onStore = {
                        controller.storePreset(presetList[it - 1])
                        android.widget.Toast.makeText(context, "Saved position $it", android.widget.Toast.LENGTH_SHORT).show()
                    },
                )
                HoldButton("+", size = 40.dp,
                    onPress = { controller.setZoom(ZoomDirection.IN, 0.7f) }, onRelease = { controller.setZoom(null) })
            }
        }

        if (!termsAccepted) TermsDialog(onAccept = { termsAccepted = true; onTermsAccepted() }, onDecline = onExit)
        if (showAbout) AboutDialog(onDismiss = { showAbout = false })
    }
}

/** Extracts the host from "1.2.3.4:5961", "ndi://1.2.3.4:5961", or a bare IP/hostname. */
private fun hostOf(address: String): String =
    address.trim().substringAfter("://").substringBefore('/').substringBefore(':')
