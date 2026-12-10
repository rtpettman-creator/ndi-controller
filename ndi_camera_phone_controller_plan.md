# NDI Camera Phone Controller — Development Plan

## 1. Project goal

Build a phone app that lets the user view and control an NDI-enabled PTZ camera over the local network.

The app should make the live camera picture the main interface. Directional controls should be touch zones layered over the video rather than a separate button panel.

Primary goals:

- Show a low-latency live view of the selected NDI camera.
- Pan and tilt by touching and holding broad areas over the video.
- Zoom in and out with familiar two-finger pinch gestures.
- Stop camera movement immediately when the user releases the controls or the app loses interaction focus.
- Keep the interface simple enough to operate with one hand where practical.

The exact camera make/model and supported control protocol are not yet known. Do not assume that every NDI camera supports the same PTZ features. Build camera discovery and capability detection so the implementation can adapt.

## 2. Intended user experience

### Main screen

The live video should occupy most or all of the screen. Controls are overlays on top of the video.

Suggested layout:

- Full-screen or near-full-screen video preview.
- Four broad directional touch zones around the central area:
  - Upper zone: tilt up.
  - Lower zone: tilt down.
  - Left zone: pan left.
  - Right zone: pan right.
- Directional arrows may appear faintly while the user is touching the screen, or remain subtly visible at low opacity.
- A small central area can be reserved for no movement / neutral touch.
- A compact overlay for connection status, camera selection, and settings.
- Optional zoom indicator and a temporary on-screen speed indicator.

Do not make the user hit a small arrow icon. The active directional areas should be generous and forgiving.

### Directional touch behavior

- Touch and hold a directional zone to move continuously in that direction.
- Releasing the finger stops movement immediately.
- Moving a finger from one directional zone to another changes direction without requiring a complete lift, if this can be implemented reliably.
- A touch in the neutral center area does not move the camera.
- Never leave movement running after touch cancellation, app backgrounding, screen locking, network loss, or an interrupted gesture.
- Provide a configurable movement speed. Start with a moderate default.
- Consider speed adjustment based on how far the touch is from the center of the video: closer to the edge can mean faster movement. Keep this optional and test whether it feels predictable.
- Provide a visible but unobtrusive indication of the active direction while pressed.

### Pinch-to-zoom behavior

- Two-finger pinch outward zooms in.
- Two-finger pinch inward zooms out.
- Zoom should be proportional to gesture distance and camera zoom capability.
- Do not accidentally pan or tilt while a two-finger pinch is in progress.
- If the camera does not support zoom through the selected control interface, disable the gesture and clearly explain why.
- Include optional on-screen plus/minus zoom controls as an accessibility and testing fallback.

### Other useful controls

- Home position / stop movement.
- Camera selection if more than one NDI source is available.
- Preset positions, if supported by the camera.
- Movement speed setting.
- Reconnect action and clear connection status.
- Full-screen video mode.
- Optional tap-to-show / auto-hide controls.

## 3. Platform and architecture

Use a phone client plus a small service on a computer on the same local network.

### Phone client

Preferred first implementation: an installable, mobile-friendly web app (PWA) unless there is a strong technical reason to choose a native Android app.

Reasons to start with a PWA:

- Can be opened from the phone browser and added to the home screen.
- Avoids requiring a separate app-store release.
- Can provide a full-screen, touch-first interface.
- Can communicate with a local service over the network.

If browser video playback, gesture handling, or background behavior proves inadequate on the target phone, evaluate a native Android client. Keep the backend API independent of the client so a native app can replace the PWA later.

### Local computer service

Run a small service on a computer that can access the NDI camera on the LAN.

Responsibilities:

- Discover available NDI sources.
- Connect to the selected camera's video stream.
- Deliver the live video to the phone.
- Send PTZ commands to the camera.
- Report camera capabilities and connection status.
- Stop motion safely when commands time out or the client disconnects.

The service should be installable and easy to start/stop. Provide a simple configuration file for network settings, selected camera, and service options.

### Video transport

Prefer WebRTC for the live preview because it is designed for low-latency video delivery to browsers and phones.

The backend will receive the NDI stream and make it available as a WebRTC stream. Keep the video pipeline separate from PTZ command handling so either can be debugged independently.

Requirements:

- Low latency is more important than maximum resolution.
- Make resolution and frame rate configurable.
- Start with a practical 720p profile and allow higher quality if performance and network conditions permit.
- Recover cleanly after temporary Wi-Fi interruptions.
- Avoid exposing the video stream or control API to the public internet by default.

Do not assume that a browser can directly consume an NDI stream. Use the local service as the bridge.

## 4. Camera control integration

Implement a camera-control abstraction so the UI does not depend on a particular vendor protocol.

Investigate supported options in this order:

1. NDI PTZ control through the official NDI SDK, if supported by the camera and SDK version.
2. The camera's documented network API, if available.
3. VISCA over IP or another documented PTZ protocol supported by the camera.

Do not invent protocol commands. Confirm the actual camera model, firmware, and supported control methods before implementing the adapter.

The control abstraction should expose operations similar to:

- `panTiltStart(direction, speed)`
- `panTiltStop()`
- `zoomStart(direction, speed)` or `zoomTo(value)`
- `zoomStop()`
- `goHome()`
- `getCapabilities()`
- `getStatus()`

Use the actual SDK/API semantics underneath these methods.

### Safety and reliability

- Send an explicit stop command on touch release.
- Also implement a backend command timeout / watchdog. If motion commands stop arriving, stop the camera.
- Stop movement on WebSocket disconnect, client timeout, service shutdown, and camera disconnect.
- Do not rely only on the phone UI to stop movement.
- Avoid sending redundant commands at an excessive rate.
- Handle unsupported features gracefully (for example, no zoom or no presets).
- Log control errors without logging sensitive network credentials.

## 5. Suggested communication API

Use a persistent WebSocket connection for control messages and status updates. Use WebRTC for video.

Illustrative messages (adapt names and payloads to the selected implementation):

```json
{ "type": "ptz_start", "direction": "up", "speed": 0.45 }
{ "type": "ptz_stop" }
{ "type": "zoom", "direction": "in", "amount": 0.1 }
{ "type": "home" }
{ "type": "select_camera", "source_id": "camera-id" }
```

Server-to-client status examples:

```json
{ "type": "connection", "state": "connected" }
{ "type": "camera_capabilities", "pan_tilt": true, "zoom": true, "presets": false }
{ "type": "error", "message": "Camera control connection lost" }
```

These are design examples, not a finalized protocol. Validate all messages on the server and reject invalid directions, speeds, or camera identifiers.

## 6. Gesture implementation details

The video surface should own the touch interaction layer.

Recommended interaction rules:

- One finger in a directional zone: pan/tilt.
- Two fingers: pinch zoom; cancel any active pan/tilt before starting zoom.
- Touch release or cancellation: send stop.
- Touch begins in the neutral area: no movement.
- Do not use ordinary browser page scrolling or selection while interacting with the video surface.
- Keep controls usable in both portrait and landscape orientation.
- Use pointer/touch event handling that supports pointer cancellation and multi-touch.
- Test on the actual target phone and browser; gesture behavior can differ across browsers.

A practical overlay can divide the preview into a central neutral region and four surrounding directional regions. The zones should be large enough to use without looking, but should not make it difficult to pinch anywhere on the video. Resolve gesture priority carefully: once a two-finger pinch begins, it takes precedence over directional movement.

## 7. Configuration and setup

The initial setup flow should:

1. Confirm the phone and computer are on the same Wi-Fi/LAN.
2. Start the local controller service on the computer.
3. Discover NDI sources.
4. Let the user select the camera.
5. Test video playback.
6. Test pan, tilt, and zoom individually.
7. Save the selected camera and service address for future use.

Provide a simple diagnostic page showing:

- Service address and connection state.
- NDI source discovery results.
- Selected camera.
- Video stream state and approximate latency if measurable.
- PTZ capability detection.
- Last control error.

Do not require the user to manually enter camera protocol details unless automatic detection is not possible.

## 8. Security

- Bind the service to the local network only by default.
- Do not expose camera control ports to the internet.
- Use a pairing code or locally configured access token so other devices on the Wi-Fi cannot automatically control the camera.
- Validate all control requests server-side.
- Document firewall ports required by the service and video transport.
- Do not store credentials in client-side source code.

## 9. Development phases

### Phase 1 — Discover and prove camera compatibility

- Identify the camera make, model, firmware, and NDI version.
- Confirm how the camera exposes video.
- Confirm the supported PTZ control protocol and commands.
- Build a small proof of concept that discovers the camera and performs pan, tilt, zoom, and stop.
- Record any limitations, such as unsupported presets or zoom.

**Exit criteria:** The computer can reliably view the NDI feed and control pan, tilt, and zoom, including reliable stop behavior.

### Phase 2 — Build the video bridge

- Implement the local service.
- Receive the NDI stream.
- Publish it to a phone browser using WebRTC.
- Add reconnect handling and diagnostics.

**Exit criteria:** The phone can display a stable, acceptably low-latency live preview over local Wi-Fi.

### Phase 3 — Build the phone interface

- Create the full-screen video layout.
- Add the four broad directional touch zones over the video.
- Add press-and-hold movement and release-to-stop.
- Add pinch-to-zoom.
- Add speed settings and a neutral center zone.
- Add connection status and camera selection.

**Exit criteria:** All gestures work reliably on the target phone without accidental movement or zoom.

### Phase 4 — Reliability and usability

- Test Wi-Fi loss and recovery.
- Test screen lock, app switching, browser backgrounding, and orientation changes.
- Verify the backend watchdog stops movement in every disconnect case.
- Tune movement speed and touch-zone size.
- Test pinch gestures at different zoom levels.
- Add optional presets and home-position support if available.

**Exit criteria:** The camera never continues moving unexpectedly, and normal operation is intuitive.

### Phase 5 — Packaging and documentation

- Provide startup instructions for the computer service.
- Provide phone installation / home-screen instructions.
- Document supported camera models and protocols.
- Document required ports and firewall configuration.
- Include troubleshooting steps and diagnostic logs.

## 10. Testing checklist

- [ ] NDI camera is discovered.
- [ ] Correct camera can be selected.
- [ ] Live video appears on the phone.
- [ ] Video reconnects after a temporary network interruption.
- [ ] Holding the upper zone tilts up.
- [ ] Holding the lower zone tilts down.
- [ ] Holding the left zone pans left.
- [ ] Holding the right zone pans right.
- [ ] Releasing any directional touch stops movement immediately.
- [ ] Moving between directional zones changes direction correctly.
- [ ] Pinch outward zooms in.
- [ ] Pinch inward zooms out.
- [ ] Pinch does not trigger pan/tilt.
- [ ] Unsupported camera functions are disabled cleanly.
- [ ] App backgrounding or touch cancellation stops movement.
- [ ] Backend watchdog stops movement if the phone disconnects.
- [ ] Controls work in portrait and landscape.
- [ ] No control endpoint is exposed to the public internet by default.

## 11. Decisions to confirm before implementation

The developer should confirm these before locking in the implementation:

- Camera make and model.
- Phone platform and browser (Android/iPhone; Chrome/Safari).
- Which computer will run the local service and its operating system.
- Whether the camera and phone will always be on the same local Wi-Fi/LAN.
- Whether the camera supports NDI PTZ directly or requires a vendor protocol.

Until those details are known, keep the video bridge and PTZ adapter modular. Do not hard-code a vendor-specific protocol or assume the camera supports every feature.

## 12. Revision 1 — decisions confirmed (supersedes sections 3 and parts of 9/11 where they conflict)

Confirmed:

- Camera: Clear Touch RL500 4K PTZ camera (20x optical zoom, PoE, NDI, auto-tracking). Source: https://www.getcleartouch.com/ptz-camera-rl500/
- Client: **native Android app (Kotlin)**, not a PWA.
- Architecture: **the phone talks to the camera directly. No computer service and no WebRTC bridge.**
  - Video: NDI SDK for Android (discovery + receive).
  - PTZ: the camera's HTTP control API (exact endpoints to be confirmed from the RL500 manual/spec sheet; do not invent them). Keep NDI SDK PTZ as an alternative adapter if the camera supports it.
- The developer has **no physical access to the camera**, so development must not depend on it.

Consequences:

- The `CameraControl` interface (section 4) stays, with implementations: `HttpPtzControl`, optionally `NdiPtzControl`, and `FakePtzControl`/mock for development.
- Section 4 watchdog moves into the app: stop on touch release/cancel, on `onPause`/`onStop`, on network loss, and re-send stop on a short timer while no touch is active. Because there is no server to act as a backstop, check whether the camera's HTTP API supports timed/bounded moves and prefer them.
- Section 8 pairing/token is replaced by the camera's own credentials, stored in Android Keystore-backed encrypted storage, never in source.
- Auto-tracking on the RL500 may conflict with manual control; the app should be able to disable it if the API allows.

Revised Phase 1 (no camera available):

1. Obtain the RL500 manual / HTTP API document and spec sheet (confirm NDI vs NDI|HX).
2. Build the touch-zone UI and gestures against `FakePtzControl` (logs commands, simulates state).
3. Build the HTTP adapter plus a local mock HTTP server that mimics the documented API, with unit tests for command formatting and stop-on-release.
4. Build the NDI receive path using NDI SDK sample/test sources (e.g. NDI Test Patterns from NDI Tools on a PC) for video.
5. Hand the user a test build and a short on-site checklist (section 10) to run once they reach the camera; capture logs for fixes.

Open items: RL500 HTTP API documentation, NDI|HX vs full NDI, NDI Android SDK licensing terms, target Android version/phone.
