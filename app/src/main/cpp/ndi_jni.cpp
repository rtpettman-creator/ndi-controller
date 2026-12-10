// Thin JNI bridge over the NDI SDK C API. All handles are opaque jlongs owned by Kotlin.
#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <Processing.NDI.Lib.h>

#include <cstring>
#include <string>

#define LOG_TAG "NdiJni"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Return codes of recvCapture (keep in sync with NdiNative.kt)
enum : jint { CAP_NONE = 0, CAP_VIDEO = 1, CAP_RESIZE = 2, CAP_STATUS = 3, CAP_ERROR = 4, CAP_OTHER = 5 };

static std::string toStd(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string out(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_initialize(JNIEnv*, jobject) {
    return NDIlib_initialize() ? JNI_TRUE : JNI_FALSE;
}

// ---- discovery -------------------------------------------------------------------------------

JNIEXPORT jlong JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_findCreate(JNIEnv* env, jobject, jstring extraIps) {
    std::string extra = toStd(env, extraIps);
    NDIlib_find_create_t settings;
    settings.show_local_sources = true;
    settings.p_groups = nullptr;
    settings.p_extra_ips = extra.empty() ? nullptr : extra.c_str();
    return reinterpret_cast<jlong>(NDIlib_find_create_v2(&settings));
}

// Returns "name\turl" strings for the sources currently known.
JNIEXPORT jobjectArray JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_findSources(JNIEnv* env, jobject, jlong handle, jint waitMs) {
    auto find = reinterpret_cast<NDIlib_find_instance_t>(handle);
    jclass stringClass = env->FindClass("java/lang/String");
    if (!find) return env->NewObjectArray(0, stringClass, nullptr);

    NDIlib_find_wait_for_sources(find, static_cast<uint32_t>(waitMs));
    uint32_t count = 0;
    const NDIlib_source_t* sources = NDIlib_find_get_current_sources(find, &count);
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(count), stringClass, nullptr);
    for (uint32_t i = 0; i < count; i++) {
        std::string entry = std::string(sources[i].p_ndi_name ? sources[i].p_ndi_name : "") + "\t" +
                            (sources[i].p_url_address ? sources[i].p_url_address : "");
        jstring js = env->NewStringUTF(entry.c_str());
        env->SetObjectArrayElement(result, static_cast<jsize>(i), js);
        env->DeleteLocalRef(js);
    }
    return result;
}

JNIEXPORT void JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_findDestroy(JNIEnv*, jobject, jlong handle) {
    if (handle) NDIlib_find_destroy(reinterpret_cast<NDIlib_find_instance_t>(handle));
}

// ---- receive ---------------------------------------------------------------------------------

JNIEXPORT jlong JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_recvCreate(JNIEnv* env, jobject, jstring name, jstring url,
                                                        jint bandwidth) {
    std::string n = toStd(env, name);
    std::string u = toStd(env, url);
    NDIlib_recv_create_v3_t settings;
    settings.source_to_connect_to.p_ndi_name = n.c_str();
    settings.source_to_connect_to.p_url_address = u.empty() ? nullptr : u.c_str();
    settings.color_format = NDIlib_recv_color_format_RGBX_RGBA; // matches Android ARGB_8888 byte order
    settings.bandwidth = static_cast<NDIlib_recv_bandwidth_e>(bandwidth); // see NdiReceiver.Mode
    settings.allow_video_fields = false;
    settings.p_ndi_recv_name = "NDI Controller";
    return reinterpret_cast<jlong>(NDIlib_recv_create_v3(&settings));
}

JNIEXPORT void JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_recvDestroy(JNIEnv*, jobject, jlong handle) {
    if (handle) NDIlib_recv_destroy(reinterpret_cast<NDIlib_recv_instance_t>(handle));
}

// Captures one frame. Video is copied into `bitmap` (ARGB_8888) when sizes match.
// info[0], info[1] receive the frame size when CAP_RESIZE is returned.
JNIEXPORT jint JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_recvCapture(JNIEnv* env, jobject, jlong handle, jobject bitmap,
                                                         jint timeoutMs, jintArray info) {
    auto recv = reinterpret_cast<NDIlib_recv_instance_t>(handle);
    if (!recv) return CAP_ERROR;

    NDIlib_video_frame_v2_t video;
    NDIlib_metadata_frame_t metadata;
    NDIlib_audio_frame_v3_t audio;
    NDIlib_frame_type_e type = NDIlib_recv_capture_v3(recv, &video, &audio, &metadata, static_cast<uint32_t>(timeoutMs));

    switch (type) {
        case NDIlib_frame_type_none:
            return CAP_NONE;
        case NDIlib_frame_type_status_change:
            return CAP_STATUS;
        case NDIlib_frame_type_error:
            return CAP_ERROR;
        case NDIlib_frame_type_audio:
            NDIlib_recv_free_audio_v3(recv, &audio);
            return CAP_OTHER;
        case NDIlib_frame_type_metadata:
            NDIlib_recv_free_metadata(recv, &metadata);
            return CAP_OTHER;
        case NDIlib_frame_type_video:
            break;
        default:
            return CAP_OTHER;
    }

    jint result = CAP_VIDEO;
    if (video.FourCC != NDIlib_FourCC_video_type_RGBX && video.FourCC != NDIlib_FourCC_video_type_RGBA) {
        LOGE("Unexpected video FourCC 0x%x", static_cast<unsigned>(video.FourCC));
        result = CAP_OTHER;
    } else {
        AndroidBitmapInfo bi;
        bool sizeOk = bitmap && AndroidBitmap_getInfo(env, bitmap, &bi) == ANDROID_BITMAP_RESULT_SUCCESS &&
                      bi.format == ANDROID_BITMAP_FORMAT_RGBA_8888 &&
                      bi.width == static_cast<uint32_t>(video.xres) && bi.height == static_cast<uint32_t>(video.yres);
        if (!sizeOk) {
            if (info) {
                jint dims[2] = {video.xres, video.yres};
                env->SetIntArrayRegion(info, 0, 2, dims);
            }
            result = CAP_RESIZE;
        } else {
            void* pixels = nullptr;
            if (AndroidBitmap_lockPixels(env, bitmap, &pixels) == ANDROID_BITMAP_RESULT_SUCCESS && pixels) {
                const int srcStride = video.line_stride_in_bytes ? video.line_stride_in_bytes : video.xres * 4;
                const size_t rowBytes = static_cast<size_t>(video.xres) * 4;
                auto* dst = static_cast<uint8_t*>(pixels);
                for (int y = 0; y < video.yres; y++) {
                    std::memcpy(dst + static_cast<size_t>(y) * bi.stride, video.p_data + static_cast<size_t>(y) * srcStride, rowBytes);
                }
                AndroidBitmap_unlockPixels(env, bitmap);
            } else {
                result = CAP_OTHER;
            }
        }
    }
    NDIlib_recv_free_video_v2(recv, &video);
    return result;
}

// ---- PTZ -------------------------------------------------------------------------------------

JNIEXPORT jboolean JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_ptzIsSupported(JNIEnv*, jobject, jlong handle) {
    auto recv = reinterpret_cast<NDIlib_recv_instance_t>(handle);
    return recv && NDIlib_recv_ptz_is_supported(recv) ? JNI_TRUE : JNI_FALSE;
}

// pan: +1 = left, -1 = right.  tilt: +1 = up, -1 = down.  0,0 = stopped.
JNIEXPORT jboolean JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_ptzPanTiltSpeed(JNIEnv*, jobject, jlong handle, jfloat pan, jfloat tilt) {
    auto recv = reinterpret_cast<NDIlib_recv_instance_t>(handle);
    return recv && NDIlib_recv_ptz_pan_tilt_speed(recv, pan, tilt) ? JNI_TRUE : JNI_FALSE;
}

// zoom: +1 = zoom in, -1 = zoom out, 0 = stopped.
JNIEXPORT jboolean JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_ptzZoomSpeed(JNIEnv*, jobject, jlong handle, jfloat zoom) {
    auto recv = reinterpret_cast<NDIlib_recv_instance_t>(handle);
    return recv && NDIlib_recv_ptz_zoom_speed(recv, zoom) ? JNI_TRUE : JNI_FALSE;
}

// Absolute pan/tilt: -1..1, 0 = centred.
JNIEXPORT jboolean JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_ptzPanTilt(JNIEnv*, jobject, jlong handle, jfloat pan, jfloat tilt) {
    auto recv = reinterpret_cast<NDIlib_recv_instance_t>(handle);
    return recv && NDIlib_recv_ptz_pan_tilt(recv, pan, tilt) ? JNI_TRUE : JNI_FALSE;
}

// Presets live on the camera (0..99). Store saves the current position/focus; recall moves there.
JNIEXPORT jboolean JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_ptzStorePreset(JNIEnv*, jobject, jlong handle, jint preset) {
    auto recv = reinterpret_cast<NDIlib_recv_instance_t>(handle);
    return recv && NDIlib_recv_ptz_store_preset(recv, preset) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_ndicontroller_ndi_NdiNative_ptzRecallPreset(JNIEnv*, jobject, jlong handle, jint preset, jfloat speed) {
    auto recv = reinterpret_cast<NDIlib_recv_instance_t>(handle);
    return recv && NDIlib_recv_ptz_recall_preset(recv, preset, speed) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
