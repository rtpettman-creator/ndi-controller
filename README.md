# NDI Controller (Android)

Native Android app to view and control a Clear Touch RL500 NDI PTZ camera. See
`ndi_camera_phone_controller_plan.md` (section 12) for the plan.

## Status: working end to end on the RL500 (camera 192.168.111.248)
- Control: NDI SDK PTZ over a `metadata_only` NDI connection (the camera is NDI|HX2, which the Android NDI library cannot decode)
- Video: custom RTSP client (`video/RtspH264Client`) + MediaCodec. The camera's SDP claims JPEG but the stream is H.264
  (payload type 96), so Media3 and VLC both fail; we ignore the SDP codec. URL: `rtsp://<ip>:554/1`
- Camera IP is remembered between launches

## Earlier skeleton notes
- Touch-zone overlay + pinch zoom over a (placeholder) video surface
- `CameraControl` abstraction with `FakePtzControl` (logs commands on screen)
- `PtzController`: dedupes commands, makes pan/tilt and zoom exclusive, always stops on release / `onStop`
- Not yet: NDI video, RL500 HTTP adapter, settings, discovery

## NDI SDK setup (required, not included)
The NDI SDK is not redistributed here (see its license). Register and download "NDI SDK for Android" from
https://ndi.video/for-developers/ndi-sdk/download/ and extract it so the folder is `NDI 6 SDK (Android)/`
in the project root (it must contain `Include/` and `Lib/<abi>/libndi.so`). The folder is git-ignored.
To keep the SDK elsewhere, add this line to `local.properties` (forward slashes), or set the `NDI_SDK_DIR` environment variable:
`ndi.sdk.dir=C:/Program Files/NDI/NDI 6 SDK (Android)`
Also install the Android NDK (30.0.16248370) and CMake (4.1.2) from Android Studio's SDK Manager.

## Build
```
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:assembleDebug
```
Or open the folder in Android Studio.

Note: Android Studio's bundled JDK is 25, so the project uses Gradle 9.8.2 and AGP 9.4.1.
Set `JAVA_HOME` to Android Studio's `jbr` folder if building from a terminal.
`local.properties` holds the local SDK path and is not committed.

## Testing checklist (do with the camera clear of obstacles)
Core
- [ ] Camera is found by scan, or by entering its IP
- [ ] Live video appears; "Video" status reaches playing
- [x] Hold up / down / left / right: camera moves that way; release stops immediately
- [ ] Slide a finger between zones: direction changes without lifting
- [ ] Touching the centre does not move the camera
- [ ] Pinch out / in zooms in / out; a pinch does not pan or tilt
- [ ] Hold + / - zooms; release stops
- [ ] Long-press a preset button saves; tap recalls that position
- [ ] Hide / Show removes and restores the bottom row
- [ ] Closing and reopening the app reconnects automatically

Safety (the camera must never keep moving)
- [x] Start a move, then press Home / switch apps: camera stops
- [x] Start a move, then lock the screen: camera stops
- [ ] Start a move, then turn Wi-Fi off: camera stops (note how long it takes)
- [ ] Start a move, then unplug the camera's network: app recovers when it returns
- [x] Rotate the phone during a move: camera stops, controls still work

Tested on the RL500 (Dec 2026): items ticked above passed. Not yet tested: Wi-Fi loss during a move, camera network loss, and the remaining core checks.

Known gaps: there is no server-side stop watchdog; the app is the only thing that sends stop.
