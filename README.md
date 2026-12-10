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

## Build
```
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:assembleDebug
```
Or open the folder in Android Studio.

Note: Android Studio's bundled JDK is 25, so the project uses Gradle 9.8.2 and AGP 9.4.1.
Set `JAVA_HOME` to Android Studio's `jbr` folder if building from a terminal.
`local.properties` holds the local SDK path and is not committed.
