#ifdef ANDROID

#include <jni.h>
#include <android/native_window_jni.h>
#include "storm_gcw_core.h"
#include "storm_postprocess.hpp"
#include "storm_slang_previewer.hpp"
#include "storm_adpf.hpp"
#include "storm_cpu_policy.hpp"
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

namespace storm { std::string vk_last_driver_info(); }

namespace storm {
bool android_audio_start(StormGcwContext* ctx);
void android_audio_stop();
void android_audio_stop_for(StormGcwContext* ctx);
void android_audio_pause(bool paused);
void android_audio_set_latency_ms(int latency_ms);
void android_audio_set_stereo_panorama(int level_0_to_12);
void android_audio_poll_xrun();

bool gles_init(const std::string& shader_source);
void gles_resize(int w, int h);
void gles_set_rotation(int deg);
void gles_render(const uint32_t* rgba, int w, int h, int vp_x, int vp_y, int vp_w, int vp_h,
                 int display_mode, float ghosting, float cc_strength, bool is_grayscale, bool integer_scaling);
void gles_destroy();
std::string gles_get_version_string();
void gles_set_cache_dir(const std::string& cache_dir);

bool librashader_is_available();
std::string librashader_status();
void librashader_set_preset(const std::string& path);

bool vk_probe_info(std::string& out_device_name,
                   std::string& out_device_api_ver,
                   std::string& out_instance_api_ver,
                   const std::string& custom_driver_path = "",
                   const std::string& native_lib_dir = "",
                   const std::string& tmp_dir = "");
bool vk_probe_support(std::string& device_name);
bool vk_init(ANativeWindow* window,
             const std::string& custom_driver_path,
             const std::string& native_lib_dir,
             const std::string& tmp_dir);
void vk_resize(int w, int h);
bool vk_render(const uint32_t* rgba, int w, int h, int vp_x, int vp_y, int vp_w, int vp_h,
               int display_mode, int rotation_deg,
               float ghosting = 0.0f, float cc_strength = 0.0f,
               bool is_grayscale = false, bool integer_scaling = false);
void vk_destroy();
void vk_suspend_surface();
bool vk_has_hw_frame();
std::string vk_device_name();
void vk_set_cache_dir(const std::string& cache_dir);
}

static std::atomic<bool> g_pin_big_cores{true};
static std::atomic<bool> g_adpf_enabled{true};
static std::atomic<uint32_t> g_thread_policy_gen{1};

static jstring safe_new_string_utf(JNIEnv* env, const char* src) {
    if (!src) return env->NewStringUTF("");
    std::string clean;
    const unsigned char* s = reinterpret_cast<const unsigned char*>(src);
    clean.reserve(std::strlen(src));
    while (*s) {
        unsigned char c = *s;
        if (c < 0x80u) {
            clean.push_back(static_cast<char>(c));
            ++s;
        } else if ((c & 0xE0u) == 0xC0u) {
            if (c >= 0xC2u && c <= 0xDFu && (s[1] & 0xC0u) == 0x80u) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                s += 2;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else if ((c & 0xF0u) == 0xE0u) {
            bool ok = (s[1] & 0xC0u) == 0x80u && (s[2] & 0xC0u) == 0x80u;
            if (ok && c == 0xE0u && s[1] < 0xA0u) ok = false;
            if (ok && c == 0xEDu && s[1] > 0x9Fu) ok = false;
            if (ok) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                clean.push_back(static_cast<char>(s[2]));
                s += 3;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else if ((c & 0xF8u) == 0xF0u) {
            bool ok = (c <= 0xF4u) &&
                      (s[1] & 0xC0u) == 0x80u &&
                      (s[2] & 0xC0u) == 0x80u &&
                      (s[3] & 0xC0u) == 0x80u;
            if (ok && c == 0xF0u && s[1] < 0x90u) ok = false;
            if (ok && c == 0xF4u && s[1] > 0x8Fu) ok = false;
            if (ok) {
                clean.push_back(static_cast<char>(s[0]));
                clean.push_back(static_cast<char>(s[1]));
                clean.push_back(static_cast<char>(s[2]));
                clean.push_back(static_cast<char>(s[3]));
                s += 4;
            } else {
                clean.push_back('?');
                ++s;
            }
        } else {
            clean.push_back('?');
            ++s;
        }
    }
    return env->NewStringUTF(clean.c_str());
}

static std::string sanitize_field(const char* src) {
    if (!src) return {};
    std::string out(src);
    for (char& c : out) {
        if (c == '\t' || c == '\n' || c == '\r') c = ' ';
    }
    return out;
}

static std::string jstring_to_std(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return {};
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

static jstring format_rom_info(JNIEnv* env, const StormGcwRomInfo& info) {
    char buf[512];
    std::string title = sanitize_field(info.title);
    std::string code = sanitize_field(info.game_code);
    std::string maker = sanitize_field(info.maker);
    std::string region = sanitize_field(info.region);
    std::string md5 = sanitize_field(info.md5);
    std::string core = sanitize_field(info.active_core);
    std::snprintf(
        buf, sizeof(buf),
        "%d\t%s\t%s\t%s\t%s\t%u\t%s\t%llu\t%u\t%s\t%d\t%d",
        info.platform,
        title.c_str(),
        code.c_str(),
        maker.c_str(),
        region.c_str(),
        info.crc32,
        md5.c_str(),
        static_cast<unsigned long long>(info.rom_size),
        info.hw_flags,
        core.c_str(),
        info.disc_number,
        info.rom_format
    );
    return safe_new_string_utf(env, buf);
}

extern "C" {

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF(storm_gcw_version());
}

JNIEXPORT jlong JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeCreate(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(storm_gcw_create());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeDestroy(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    storm::android_audio_stop_for(ctx);
    storm_gcw_destroy(ctx);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeReset(JNIEnv*, jclass, jlong handle) {
    storm_gcw_reset(reinterpret_cast<StormGcwContext*>(handle));
    storm::pp_bump_frame_seq();
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeLoadRomFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !path) return -1;
    std::string cpath = jstring_to_std(env, path);
    int rc = storm_gcw_load_rom_file(ctx, cpath.c_str());
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeLoadRomBuffer(JNIEnv* env, jclass, jlong handle, jbyteArray data, jstring virtualName) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !data) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return -1;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return -1;
    std::string vname = jstring_to_std(env, virtualName);
    int rc = storm_gcw_load_rom_buffer(ctx, bytes, static_cast<size_t>(len), vname.c_str());
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeUnloadRom(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    storm::android_audio_stop_for(ctx);
    storm_gcw_unload_rom(ctx);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeInspectRomFile(JNIEnv* env, jclass, jstring path) {
    if (!path) return nullptr;
    std::string cpath = jstring_to_std(env, path);
    StormGcwRomInfo info{};
    if (storm_gcw_inspect_rom_file(cpath.c_str(), &info) != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeInspectRomBuffer(JNIEnv* env, jclass, jbyteArray data, jstring virtualName) {
    if (!data) return nullptr;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return nullptr;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return nullptr;
    std::string vname = jstring_to_std(env, virtualName);
    StormGcwRomInfo info{};
    int rc = storm_gcw_inspect_rom_buffer(bytes, static_cast<size_t>(len), vname.c_str(), &info);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    if (rc != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetRomInfo(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return nullptr;
    StormGcwRomInfo info{};
    if (storm_gcw_get_rom_info(ctx, &info) != 0) return nullptr;
    return format_rom_info(env, info);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeApplyPatchFile(JNIEnv* env, jclass, jlong handle, jstring patchPath) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !patchPath) return -1;
    std::string cpath = jstring_to_std(env, patchPath);
    return storm_gcw_apply_patch_file(ctx, cpath.c_str());
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetConfig(
    JNIEnv* env, jclass, jlong handle,
    jint compilerMode, jint regionMode, jint cpuCore,
    jint resolutionScale, jboolean dualCore, jboolean fastDiscSpeed, jboolean skipGcBios,
    jboolean widescreen169, jboolean progressiveScan, jint wiiLanguage, jboolean sensorBarTop,
    jint ctrl1, jint ctrl2, jint ctrl3, jint ctrl4,
    jint fsrMode, jint fsrQuality,
    jstring biosDir, jstring saveDir,
    jint colorCorrectionMode, jint videoFilter,
    jint audioHighpassMode, jint audioInterpMode,
    jfloatArray channelVolumes, jfloat masterVolume,
    jint runAheadFrames, jboolean rewindEnabled, jint rewindBufferMb, jint rewindInterval,
    jboolean dynamicRateControl, jfloat drcMaxSkew, jint optimizationProfile
) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return -1;
    StormGcwConfig cfg{};
    storm_gcw_get_default_config(&cfg);
    cfg.compiler_mode = compilerMode;
    cfg.region_mode = regionMode;
    cfg.cpu_core = cpuCore;
    cfg.resolution_scale = resolutionScale;
    cfg.dual_core = dualCore == JNI_TRUE ? 1 : 0;
    cfg.fast_disc_speed = fastDiscSpeed == JNI_TRUE ? 1 : 0;
    cfg.skip_gc_bios = skipGcBios == JNI_TRUE ? 1 : 0;
    cfg.widescreen_16_9 = widescreen169 == JNI_TRUE ? 1 : 0;
    cfg.progressive_scan = progressiveScan == JNI_TRUE ? 1 : 0;
    cfg.wii_language = wiiLanguage;
    cfg.sensor_bar_top = sensorBarTop == JNI_TRUE ? 1 : 0;
    cfg.controller_mode[0] = ctrl1;
    cfg.controller_mode[1] = ctrl2;
    cfg.controller_mode[2] = ctrl3;
    cfg.controller_mode[3] = ctrl4;
    cfg.fsr_mode = fsrMode;
    cfg.fsr_quality = fsrQuality;
    std::string bdir = jstring_to_std(env, biosDir);
    std::snprintf(cfg.bios_dir, sizeof(cfg.bios_dir), "%s", bdir.c_str());
    std::string sdir = jstring_to_std(env, saveDir);
    std::snprintf(cfg.save_dir, sizeof(cfg.save_dir), "%s", sdir.c_str());
    cfg.color_correction_mode = colorCorrectionMode;
    cfg.video_filter = videoFilter;
    cfg.audio_highpass_mode = audioHighpassMode;
    cfg.audio_interp_mode = audioInterpMode;
    if (channelVolumes) {
        jsize n = std::min<jsize>(6, env->GetArrayLength(channelVolumes));
        jfloat* cv = env->GetFloatArrayElements(channelVolumes, nullptr);
        if (cv) {
            for (jsize i = 0; i < n; ++i) cfg.channel_volumes[i] = cv[i];
            env->ReleaseFloatArrayElements(channelVolumes, cv, JNI_ABORT);
        }
    }
    cfg.master_volume = masterVolume;
    cfg.run_ahead_frames = runAheadFrames;
    cfg.rewind_enabled = rewindEnabled == JNI_TRUE ? 1 : 0;
    cfg.rewind_buffer_mb = rewindBufferMb;
    cfg.rewind_interval = rewindInterval;
    cfg.dynamic_rate_control = dynamicRateControl == JNI_TRUE ? 1 : 0;
    cfg.drc_max_skew = drcMaxSkew;
    cfg.optimization_profile = optimizationProfile;
    return storm_gcw_set_config(ctx, &cfg);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetKeys(JNIEnv*, jclass, jlong handle, jint mask) {
    storm_gcw_set_keys(reinterpret_cast<StormGcwContext*>(handle), static_cast<uint32_t>(mask));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetPlayerKeys(JNIEnv*, jclass, jlong handle, jint player, jint mask) {
    storm_gcw_set_player_keys(reinterpret_cast<StormGcwContext*>(handle), player, static_cast<uint32_t>(mask));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetPlayerAnalog(
    JNIEnv*, jclass, jlong handle, jint player,
    jint stickX, jint stickY, jint cStickX, jint cStickY, jint trigL, jint trigR
) {
    storm_gcw_set_player_analog(
        reinterpret_cast<StormGcwContext*>(handle), player,
        static_cast<int16_t>(stickX), static_cast<int16_t>(stickY),
        static_cast<int16_t>(cStickX), static_cast<int16_t>(cStickY),
        static_cast<uint8_t>(std::clamp<int>(trigL, 0, 255)),
        static_cast<uint8_t>(std::clamp<int>(trigR, 0, 255))
    );
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetWiimoteIr(
    JNIEnv*, jclass, jlong handle, jint player, jfloat normX, jfloat normY, jboolean offscreen
) {
    storm_gcw_set_wiimote_ir(reinterpret_cast<StormGcwContext*>(handle), player, normX, normY, offscreen == JNI_TRUE ? 1 : 0);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetWiimoteMotion(
    JNIEnv*, jclass, jlong handle, jint player,
    jfloat accelX, jfloat accelY, jfloat accelZ,
    jfloat gyroX, jfloat gyroY, jfloat gyroZ
) {
    storm_gcw_set_wiimote_motion(reinterpret_cast<StormGcwContext*>(handle), player, accelX, accelY, accelZ, gyroX, gyroY, gyroZ);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetControllerMode(JNIEnv*, jclass, jlong handle, jint player, jint ctrlMode) {
    storm_gcw_set_controller_mode(reinterpret_cast<StormGcwContext*>(handle), player, ctrlMode);
}

JNIEXPORT jfloat JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetRumbleStrength(JNIEnv*, jclass, jlong handle, jint player) {
    return storm_gcw_get_rumble_strength(reinterpret_cast<StormGcwContext*>(handle), player);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeInsertCoin(JNIEnv*, jclass, jlong handle, jint slot) {
    storm_gcw_insert_coin(reinterpret_cast<StormGcwContext*>(handle), slot);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativePressService(JNIEnv*, jclass, jlong handle) {
    storm_gcw_press_service(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativePressTest(JNIEnv*, jclass, jlong handle) {
    storm_gcw_press_test(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeDiscSwapNext(JNIEnv*, jclass, jlong handle) {
    return storm_gcw_disc_swap_next(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeRunFrame(JNIEnv*, jclass, jlong handle) {
    storm::android_audio_poll_xrun();
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    static thread_local uint32_t applied_gen = 0;
    static thread_local storm::AdpfHintSession adpf;
    static thread_local int64_t adpf_last_target_ns = 0;

    uint32_t cur_gen = g_thread_policy_gen.load(std::memory_order_relaxed);
    if (applied_gen != cur_gen) {
        storm::pin_current_thread_to_big_cores(g_pin_big_cores.load(std::memory_order_relaxed));
        applied_gen = cur_gen;
    }

    const bool adpf_on = g_adpf_enabled.load(std::memory_order_relaxed);
    if (adpf_on) {
        float fps = 59.94f;
        if (ctx) storm_gcw_get_video_info(ctx, nullptr, nullptr, &fps);
        const int64_t target_ns = (fps < 55.0f) ? 19997200LL : 16666667LL;
        adpf.begin_session(0, target_ns);
        if (adpf_last_target_ns != 0 && adpf_last_target_ns != target_ns) {
            adpf.update_target_duration(target_ns);
        }
        adpf_last_target_ns = target_ns;
    } else if (adpf_last_target_ns != 0) {
        adpf.close_session();
        adpf_last_target_ns = 0;
    }

    const auto t0 = std::chrono::steady_clock::now();
    int rc = storm_gcw_run_frame(ctx);
    const auto t1 = std::chrono::steady_clock::now();
    if (adpf_on && rc == 0) {
        const int64_t elapsed_ns = std::chrono::duration_cast<std::chrono::nanoseconds>(t1 - t0).count();
        adpf.report_actual_duration(elapsed_ns);
    }
    if (rc == 0) {
        storm::pp_bump_frame_seq();
    }
    return rc;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetFastForward(JNIEnv*, jclass, jlong handle, jfloat mult) {
    storm_gcw_set_fast_forward(reinterpret_cast<StormGcwContext*>(handle), mult);
}

JNIEXPORT jfloat JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetVideoInfo(JNIEnv* env, jclass, jlong handle, jintArray outWH) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return 0.0f;
    int w = 256, h = 240;
    float fps = 60.0988f;
    if (storm_gcw_get_video_info(ctx, &w, &h, &fps) != 0) return 0.0f;
    if (outWH && env->GetArrayLength(outWH) >= 2) {
        jint buf[2] = {w, h};
        env->SetIntArrayRegion(outWH, 0, 2, buf);
    }
    return fps;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeCopyFrame(JNIEnv* env, jclass, jlong handle, jintArray dstPixels, jint dstStridePx, jint pixelFormat) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !dstPixels) return -1;
    jint* ptr = env->GetIntArrayElements(dstPixels, nullptr);
    if (!ptr) return -1;
    int rc = storm_gcw_copy_frame(ctx, reinterpret_cast<uint32_t*>(ptr), dstStridePx, pixelFormat);
    env->ReleaseIntArrayElements(dstPixels, ptr, 0);
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeRewindStep(JNIEnv*, jclass, jlong handle) {
    int rc = storm_gcw_rewind_step(reinterpret_cast<StormGcwContext*>(handle));
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeRewindStepSpeed(JNIEnv*, jclass, jlong handle, jfloat speedMult) {
    int rc = storm_gcw_rewind_step_speed(reinterpret_cast<StormGcwContext*>(handle), speedMult);
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeRewindAvailableFrames(JNIEnv*, jclass, jlong handle) {
    return storm_gcw_rewind_available_frames(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSaveStateFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !path) return -1;
    return storm_gcw_save_state_file(ctx, jstring_to_std(env, path).c_str());
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeLoadStateFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !path) return -1;
    int rc = storm_gcw_load_state_file(ctx, jstring_to_std(env, path).c_str());
    if (rc == 0) storm::pp_bump_frame_seq();
    return rc;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSaveSramFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !path) return -1;
    return storm_gcw_save_sram_file(ctx, jstring_to_std(env, path).c_str());
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeLoadSramFile(JNIEnv* env, jclass, jlong handle, jstring path) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !path) return -1;
    return storm_gcw_load_sram_file(ctx, jstring_to_std(env, path).c_str());
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeIsSramDirty(JNIEnv*, jclass, jlong handle) {
    return storm_gcw_is_sram_dirty(reinterpret_cast<StormGcwContext*>(handle)) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeCheatsClear(JNIEnv*, jclass, jlong handle) {
    storm_gcw_cheats_clear(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeCheatAdd(JNIEnv* env, jclass, jlong handle, jstring name, jstring code, jboolean enabled) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !code) return -1;
    return storm_gcw_cheat_add(ctx, jstring_to_std(env, name).c_str(), jstring_to_std(env, code).c_str(), enabled == JNI_TRUE ? 1 : 0);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeReadMemory(JNIEnv* env, jclass, jlong handle, jint region, jint addr, jbyteArray dst) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !dst) return 0;
    jsize len = env->GetArrayLength(dst);
    if (len <= 0) return 0;
    jbyte* buf = env->GetByteArrayElements(dst, nullptr);
    if (!buf) return 0;
    size_t got = storm_gcw_read_memory(ctx, region, static_cast<uint32_t>(addr),
                                       reinterpret_cast<uint8_t*>(buf), static_cast<size_t>(len));
    env->ReleaseByteArrayElements(dst, buf, 0);
    return static_cast<jint>(got);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeComputeRaHash(JNIEnv* env, jclass, jstring path, jint platform) {
    if (!path) return nullptr;
    char hash[33] = {};
    int rc = storm_gcw_compute_ra_hash(jstring_to_std(env, path).c_str(), platform, hash);
    return (rc == 0) ? safe_new_string_utf(env, hash) : nullptr;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeComputeRaHashBuffer(JNIEnv* env, jclass, jbyteArray data, jint platform) {
    if (!data) return nullptr;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return nullptr;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return nullptr;
    char hash[33] = {};
    int rc = storm_gcw_compute_ra_hash_buffer(bytes, static_cast<size_t>(len), platform, hash);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return (rc == 0) ? safe_new_string_utf(env, hash) : nullptr;
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeAudioStart(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return JNI_FALSE;
    return storm::android_audio_start(ctx) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeAudioStop(JNIEnv*, jclass) {
    storm::android_audio_stop();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeAudioPause(JNIEnv*, jclass, jboolean paused) {
    storm::android_audio_pause(paused == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetRewindActive(JNIEnv*, jclass, jlong handle, jboolean active) {
    storm_gcw_set_rewind_active(reinterpret_cast<StormGcwContext*>(handle), active == JNI_TRUE ? 1 : 0);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeFlushRewindAudio(JNIEnv*, jclass, jlong handle) {
    storm_gcw_flush_rewind_audio(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetAudioLatencyMs(JNIEnv*, jclass, jlong handle, jint latencyMs) {
    storm::android_audio_set_latency_ms(static_cast<int>(latencyMs));
    if (handle != 0) {
        storm_gcw_set_audio_latency_ms(reinterpret_cast<StormGcwContext*>(handle), static_cast<int>(latencyMs));
    }
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetAudioStereoPanorama(JNIEnv*, jclass, jlong handle, jint level) {
    storm::android_audio_set_stereo_panorama(static_cast<int>(level));
    if (handle != 0) {
        storm_gcw_set_audio_stereo_panorama(reinterpret_cast<StormGcwContext*>(handle), static_cast<int>(level));
    }
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGlesInit(JNIEnv* env, jclass, jstring shaderSource) {
    return storm::gles_init(jstring_to_std(env, shaderSource)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGlesResize(JNIEnv*, jclass, jint width, jint height) {
    storm::gles_resize(width, height);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGlesRender(
    JNIEnv*, jclass, jlong handle,
    jint vpX, jint vpY, jint vpW, jint vpH,
    jint displayMode, jfloat ghosting, jfloat ccStrength,
    jboolean isGrayscale, jboolean integerScaling
) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) {
        storm::gles_render(nullptr, 0, 0, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
        return;
    }
    const bool bypass_cpu_upscale = (storm::pp_get_fsr_mode() != 0) || storm::pp_get_frame_gen() ||
                                    (displayMode == STORM_VIDEO_FILTER_FSR1) || (displayMode == STORM_VIDEO_FILTER_FSR3);
    if (!bypass_cpu_upscale) {
        int uw = 0, uh = 0;
        if (storm_gcw_get_upscaled_size(ctx, &uw, &uh) == 0 && uw > 0 && uh > 0) {
            int raw_w = 0, raw_h = 0;
            storm_gcw_get_video_info(ctx, &raw_w, &raw_h, nullptr);
            if (uw > raw_w || uh > raw_h) {
                static thread_local std::vector<uint32_t> up_buf;
                up_buf.resize(static_cast<size_t>(uw) * static_cast<size_t>(uh));
                int out_w = uw, out_h = uh;
                if (storm_gcw_copy_upscaled_frame(ctx, up_buf.data(), uw, STORM_PIXEL_FORMAT_RGBA8888) == 0) {
                    storm::gles_render(up_buf.data(), out_w, out_h, vpX, vpY, vpW, vpH,
                                       displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
                    return;
                }
            }
        }
    }
    const uint32_t* raw = nullptr;
    int w = 0, h = 0;
    if (storm_gcw_get_raw_frame_rgba(ctx, &raw, &w, &h) != 0 || !raw) {
        storm::gles_render(nullptr, 0, 0, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
        return;
    }
    storm::gles_render(raw, w, h, vpX, vpY, vpW, vpH, displayMode, ghosting, ccStrength, isGrayscale == JNI_TRUE, integerScaling == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGlesSetRotation(JNIEnv*, jclass, jint rotDeg) {
    storm::gles_set_rotation(rotDeg);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGlesDestroy(JNIEnv*, jclass) {
    storm::gles_destroy();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetUpscale(JNIEnv*, jclass, jlong handle, jint scale, jint mode) {
    storm_gcw_set_upscale(reinterpret_cast<StormGcwContext*>(handle), scale, mode);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetPerformance(JNIEnv*, jclass, jlong handle, jint cpuOverclockPct, jint frameSkip) {
    storm_gcw_set_performance(reinterpret_cast<StormGcwContext*>(handle), cpuOverclockPct, frameSkip);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeWriteMemory(JNIEnv*, jclass, jlong handle, jint region, jint addr, jint value, jint sizeBytes) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return -1;
    uint8_t bytes[4] = {
        static_cast<uint8_t>(value & 0xFF),
        static_cast<uint8_t>((value >> 8) & 0xFF),
        static_cast<uint8_t>((value >> 16) & 0xFF),
        static_cast<uint8_t>((value >> 24) & 0xFF),
    };
    size_t n = (sizeBytes == 2 || sizeBytes == 4) ? static_cast<size_t>(sizeBytes) : 1;
    return storm_gcw_write_memory(ctx, region, static_cast<uint32_t>(addr), bytes, n);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeMemSearchReset(JNIEnv*, jclass, jlong handle, jint region, jint valueSize) {
    return storm_gcw_mem_search_reset(reinterpret_cast<StormGcwContext*>(handle), region, valueSize);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeMemSearchFilter(JNIEnv*, jclass, jlong handle, jint cmpOp, jint targetValue) {
    return storm_gcw_mem_search_filter(reinterpret_cast<StormGcwContext*>(handle), cmpOp, static_cast<uint32_t>(targetValue));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeMemSearchGetResults(JNIEnv* env, jclass, jlong handle, jintArray outAddrs, jintArray outVals) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !outAddrs || !outVals) return 0;
    jsize maxN = std::min(env->GetArrayLength(outAddrs), env->GetArrayLength(outVals));
    if (maxN <= 0) return 0;
    std::vector<uint32_t> addrs(static_cast<size_t>(maxN));
    std::vector<uint32_t> vals(static_cast<size_t>(maxN));
    int got = storm_gcw_mem_search_get_results(ctx, addrs.data(), vals.data(), static_cast<int>(maxN));
    if (got > 0) {
        env->SetIntArrayRegion(outAddrs, 0, got, reinterpret_cast<const jint*>(addrs.data()));
        env->SetIntArrayRegion(outVals, 0, got, reinterpret_cast<const jint*>(vals.data()));
    }
    return got;
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeIsLibrashaderAvailable(JNIEnv*, jclass) {
    return storm::librashader_is_available() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetLibrashaderStatus(JNIEnv* env, jclass) {
    return safe_new_string_utf(env, storm::librashader_status().c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetRetroArchShader(JNIEnv* env, jclass, jstring presetPath) {
    storm::librashader_set_preset(jstring_to_std(env, presetPath));
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeRenderSlangPresetPreview(
    JNIEnv* env, jclass,
    jintArray srcPixels, jint srcW, jint srcH,
    jstring presetPath,
    jintArray dstPixels, jint dstW, jint dstH,
    jint colorCorrectionMode
) {
    if (!srcPixels || !dstPixels || !presetPath || srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) {
        return JNI_FALSE;
    }
    const int64_t srcNeed = static_cast<int64_t>(srcW) * static_cast<int64_t>(srcH);
    const int64_t dstNeed = static_cast<int64_t>(dstW) * static_cast<int64_t>(dstH);
    if (srcNeed <= 0 || dstNeed <= 0 ||
        static_cast<int64_t>(env->GetArrayLength(srcPixels)) < srcNeed ||
        static_cast<int64_t>(env->GetArrayLength(dstPixels)) < dstNeed) {
        return JNI_FALSE;
    }
    std::string path = jstring_to_std(env, presetPath);
    if (path.empty()) return JNI_FALSE;

    jint* srcPtr = env->GetIntArrayElements(srcPixels, nullptr);
    jint* dstPtr = env->GetIntArrayElements(dstPixels, nullptr);
    bool ok = false;
    if (srcPtr && dstPtr) {
        ok = storm::StormOffscreenSlangPreviewer::instance().render(
            reinterpret_cast<const int32_t*>(srcPtr), static_cast<int>(srcW), static_cast<int>(srcH),
            path,
            reinterpret_cast<int32_t*>(dstPtr), static_cast<int>(dstW), static_cast<int>(dstH),
            static_cast<int>(colorCorrectionMode));
    }
    if (srcPtr) env->ReleaseIntArrayElements(srcPixels, srcPtr, JNI_ABORT);
    if (dstPtr) env->ReleaseIntArrayElements(dstPixels, dstPtr, ok ? 0 : JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeReleaseSlangPreviewer(JNIEnv*, jclass) {
    storm::StormOffscreenSlangPreviewer::instance().release();
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeIsVulkanSupported(JNIEnv*, jclass) {
    std::string dev;
    return storm::vk_probe_support(dev) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetVulkanDeviceName(JNIEnv* env, jclass) {
    std::string dev;
    storm::vk_probe_support(dev);
    return safe_new_string_utf(env, dev.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetVulkanInfo(JNIEnv* env, jclass) {
    std::string dev, dev_ver, inst_ver;
    if (!storm::vk_probe_info(dev, dev_ver, inst_ver)) return safe_new_string_utf(env, "|||");
    std::string out = dev + "|" + dev_ver + "|" + inst_ver + "|" + storm::vk_last_driver_info();
    return safe_new_string_utf(env, out.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetVulkanInfoWithDriver(
    JNIEnv* env, jclass, jstring customDriverPath, jstring nativeLibDir, jstring tmpDir
) {
    std::string dev, dev_ver, inst_ver;
    if (!storm::vk_probe_info(dev, dev_ver, inst_ver,
                              jstring_to_std(env, customDriverPath),
                              jstring_to_std(env, nativeLibDir),
                              jstring_to_std(env, tmpDir))) {
        return safe_new_string_utf(env, "|||");
    }
    std::string out = dev + "|" + dev_ver + "|" + inst_ver + "|" + storm::vk_last_driver_info();
    return safe_new_string_utf(env, out.c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetGlesVersion(JNIEnv* env, jclass) {
    return safe_new_string_utf(env, storm::gles_get_version_string().c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetPostProcess(
    JNIEnv*, jclass, jint fsrMode, jfloat rcasSharpness, jint fsrQuality, jboolean frameGenEnabled
) {
    auto& st = storm::post_process_state();
    st.fsr_mode.store(std::clamp(static_cast<int>(fsrMode), 0, 2), std::memory_order_relaxed);
    st.rcas_sharpness.store(std::clamp(static_cast<float>(rcasSharpness), 0.0f, 1.0f), std::memory_order_relaxed);
    st.fsr_quality.store(std::clamp(static_cast<int>(fsrQuality), 0, 3), std::memory_order_relaxed);
    st.frame_gen_enabled.store(frameGenEnabled == JNI_TRUE, std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetFrameGenAlpha(JNIEnv*, jclass, jfloat alpha) {
    storm::post_process_state().frame_gen_alpha.store(std::clamp(static_cast<float>(alpha), 0.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetDepth3d(JNIEnv*, jclass, jint mode, jfloat strength) {
    auto& st = storm::post_process_state();
    st.depth_3d_mode.store(std::clamp(static_cast<int>(mode), 0, 3), std::memory_order_relaxed);
    st.depth_3d_strength.store(std::clamp(static_cast<float>(strength), 0.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetDepth3dTilt(JNIEnv*, jclass, jfloat tiltX, jfloat tiltY) {
    auto& st = storm::post_process_state();
    st.depth_tilt_x.store(std::clamp(static_cast<float>(tiltX), -1.0f, 1.0f), std::memory_order_relaxed);
    st.depth_tilt_y.store(std::clamp(static_cast<float>(tiltY), -1.0f, 1.0f), std::memory_order_relaxed);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetCacheDir(JNIEnv* env, jclass, jstring cacheDir) {
    std::string dir = jstring_to_std(env, cacheDir);
    storm::vk_set_cache_dir(dir);
    storm::gles_set_cache_dir(dir);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetEmulationThreadTuning(JNIEnv*, jclass, jboolean pinBigCores, jboolean adpfEnabled) {
    g_pin_big_cores.store(pinBigCores == JNI_TRUE, std::memory_order_relaxed);
    g_adpf_enabled.store(adpfEnabled == JNI_TRUE, std::memory_order_relaxed);
    g_thread_policy_gen.fetch_add(1, std::memory_order_relaxed);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeVkInit(
    JNIEnv* env, jclass, jobject surface,
    jstring customDriverPath, jstring nativeLibDir, jstring tmpDir
) {
    if (!surface) return JNI_FALSE;
    ANativeWindow* win = ANativeWindow_fromSurface(env, surface);
    if (!win) return JNI_FALSE;
    std::string drv = jstring_to_std(env, customDriverPath);
    std::string natDir = jstring_to_std(env, nativeLibDir);
    std::string tDir = jstring_to_std(env, tmpDir);
    if (!tDir.empty()) {
        storm::vk_set_cache_dir(tDir);
        storm::gles_set_cache_dir(tDir);
    }
    bool ok = storm::vk_init(win, drv, natDir, tDir);
    ANativeWindow_release(win);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeVkResize(JNIEnv*, jclass, jint width, jint height) {
    storm::vk_resize(width, height);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeVkRender(
    JNIEnv*, jclass, jlong handle,
    jint vpX, jint vpY, jint vpW, jint vpH,
    jint displayMode, jint rotDeg,
    jfloat ghosting, jfloat ccStrength,
    jboolean isGrayscale, jboolean integerScaling
) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return JNI_FALSE;
    const bool g_gray = (isGrayscale == JNI_TRUE);
    const bool g_int = (integerScaling == JNI_TRUE);
    if (storm::vk_has_hw_frame()) {
        return storm::vk_render(nullptr, 0, 0, vpX, vpY, vpW, vpH,
                                displayMode, rotDeg, ghosting, ccStrength, g_gray, g_int)
            ? JNI_TRUE : JNI_FALSE;
    }
    const bool bypass_cpu_upscale = (storm::pp_get_fsr_mode() != 0) || storm::pp_get_frame_gen() ||
                                    (displayMode == STORM_VIDEO_FILTER_FSR1) || (displayMode == STORM_VIDEO_FILTER_FSR3);
    if (!bypass_cpu_upscale) {
        int uw = 0, uh = 0;
        if (storm_gcw_get_upscaled_size(ctx, &uw, &uh) == 0 && uw > 0 && uh > 0) {
            int raw_w = 0, raw_h = 0;
            storm_gcw_get_video_info(ctx, &raw_w, &raw_h, nullptr);
            if (uw > raw_w || uh > raw_h) {
                static thread_local std::vector<uint32_t> vk_buf;
                vk_buf.resize(static_cast<size_t>(uw) * static_cast<size_t>(uh));
                int out_w = uw, out_h = uh;
                if (storm_gcw_copy_upscaled_frame(ctx, vk_buf.data(), uw, STORM_PIXEL_FORMAT_RGBA8888) == 0) {
                    return storm::vk_render(vk_buf.data(), out_w, out_h, vpX, vpY, vpW, vpH,
                                            displayMode, rotDeg, ghosting, ccStrength, g_gray, g_int)
                        ? JNI_TRUE : JNI_FALSE;
                }
            }
        }
    }
    const uint32_t* raw = nullptr;
    int w = 0, h = 0;
    if (storm_gcw_get_raw_frame_rgba(ctx, &raw, &w, &h) == 0 && raw) {
        return storm::vk_render(raw, w, h, vpX, vpY, vpW, vpH,
                                displayMode, rotDeg, ghosting, ccStrength, g_gray, g_int)
            ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeVkDestroy(JNIEnv*, jclass) {
    storm::vk_destroy();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeVkSuspendSurface(JNIEnv*, jclass) {
    storm::vk_suspend_surface();
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetOptimizationProfile(JNIEnv*, jclass, jlong handle, jint profile) {
    storm_gcw_set_optimization_profile(reinterpret_cast<StormGcwContext*>(handle), profile);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeSetCompilerConfig(JNIEnv*, jclass, jlong handle, jboolean enabled, jint mode) {
    storm_gcw_set_compiler_config(reinterpret_cast<StormGcwContext*>(handle), enabled == JNI_TRUE ? 1 : 0, mode);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeGetCompilerStats(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    StormGcwCompilerStats st{};
    storm_gcw_get_compiler_stats(ctx, &st);
    char buf[512];
    std::snprintf(buf, sizeof(buf), "%d|%d|%d|%d|%llu|%llu|%llu|%llu|%.2f|%s|%s|%s",
                  st.enabled, st.mode, st.idle_opt_active, st.simd_enabled,
                  static_cast<unsigned long long>(st.fastmem_hits),
                  static_cast<unsigned long long>(st.fastmem_misses),
                  static_cast<unsigned long long>(st.simd_frames_processed),
                  static_cast<unsigned long long>(st.zero_copy_frames),
                  st.avg_frame_time_us,
                  sanitize_field(st.simd_backend).c_str(),
                  sanitize_field(st.core_name).c_str(),
                  sanitize_field(st.compiler_name).c_str());
    return safe_new_string_utf(env, buf);
}

// RetroAchievements Runtime & Hardcore Gatekeeper
JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_setHardcoreMode(JNIEnv*, jclass, jlong handle, jboolean enabled) {
    return storm_gcw_set_hardcore_mode(reinterpret_cast<StormGcwContext*>(handle), enabled == JNI_TRUE ? 1 : 0);
}

JNIEXPORT jboolean JNICALL
Java_ru_stormgames_gcw_NativeCore_isHardcoreMode(JNIEnv*, jclass, jlong handle) {
    return storm_gcw_get_hardcore_mode(reinterpret_cast<StormGcwContext*>(handle)) != 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_raGetLoadedRomHash(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return nullptr;
    char hash[33] = {};
    if (storm_gcw_get_loaded_ra_hash(ctx, hash) != 0) return nullptr;
    return safe_new_string_utf(env, hash);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_raReset(JNIEnv*, jclass, jlong handle) {
    storm_gcw_ra_reset(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_raClearAll(JNIEnv*, jclass, jlong handle) {
    storm_gcw_ra_clear_all(reinterpret_cast<StormGcwContext*>(handle));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_raActivateAchievement(JNIEnv* env, jclass, jlong handle, jint id, jstring memaddr) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !memaddr) return -1;
    return storm_gcw_ra_activate_achievement(ctx, static_cast<uint32_t>(id), jstring_to_std(env, memaddr).c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_raDeactivateAchievement(JNIEnv*, jclass, jlong handle, jint id) {
    storm_gcw_ra_deactivate_achievement(reinterpret_cast<StormGcwContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_raActivateLeaderboard(JNIEnv* env, jclass, jlong handle, jint id, jstring memaddr, jstring format) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !memaddr) return -1;
    return storm_gcw_ra_activate_leaderboard(ctx, static_cast<uint32_t>(id),
                                             jstring_to_std(env, memaddr).c_str(),
                                             jstring_to_std(env, format).c_str());
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_raDeactivateLeaderboard(JNIEnv*, jclass, jlong handle, jint id) {
    storm_gcw_ra_deactivate_leaderboard(reinterpret_cast<StormGcwContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_raActivateRichPresence(JNIEnv* env, jclass, jlong handle, jstring script) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return -1;
    return storm_gcw_ra_activate_rich_presence(ctx, jstring_to_std(env, script).c_str());
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_raPollEvent(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return nullptr;
    StormGcwRaEvent ev{};
    if (storm_gcw_ra_poll_event(ctx, &ev) == 0) return nullptr;
    char buf[256];
    std::snprintf(buf, sizeof(buf), "%d|%u|%d|%d|%s",
                  ev.type, ev.id, ev.value, ev.target, sanitize_field(ev.formatted).c_str());
    return safe_new_string_utf(env, buf);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_raGetRichPresence(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return nullptr;
    char buf[512] = {};
    int len = storm_gcw_ra_get_rich_presence(ctx, buf, sizeof(buf));
    if (len < 0) return nullptr;
    return safe_new_string_utf(env, buf);
}

JNIEXPORT jlong JNICALL
Java_ru_stormgames_gcw_NativeCore_raGetAchievementMeasured(JNIEnv*, jclass, jlong handle, jint id) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return -1L;
    uint32_t val = 0, target = 0;
    if (storm_gcw_ra_get_achievement_measured(ctx, static_cast<uint32_t>(id), &val, &target) != 0) return -1L;
    return (static_cast<jlong>(val) << 32) | static_cast<jlong>(target);
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_raGetAchievementState(JNIEnv*, jclass, jlong handle, jint id) {
    return storm_gcw_ra_get_achievement_state(reinterpret_cast<StormGcwContext*>(handle), static_cast<uint32_t>(id));
}

JNIEXPORT jbyteArray JNICALL
Java_ru_stormgames_gcw_NativeCore_raSerializeProgress(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx) return nullptr;
    int needed = storm_gcw_ra_serialize_progress(ctx, nullptr, 0);
    if (needed <= 0) return nullptr;
    std::vector<uint8_t> buf(static_cast<size_t>(needed));
    int wrote = storm_gcw_ra_serialize_progress(ctx, buf.data(), needed);
    if (wrote <= 0) return nullptr;
    jbyteArray arr = env->NewByteArray(wrote);
    if (arr) env->SetByteArrayRegion(arr, 0, wrote, reinterpret_cast<const jbyte*>(buf.data()));
    return arr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_raDeserializeProgress(JNIEnv* env, jclass, jlong handle, jbyteArray data) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    if (!ctx || !data) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return -1;
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (!bytes) return -1;
    int rc = storm_gcw_ra_deserialize_progress(ctx, reinterpret_cast<const uint8_t*>(bytes), static_cast<int>(len));
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return rc;
}

static jobjectArray make_url_post_pair(JNIEnv* env, int rc, const char* url, const char* post) {
    if (rc != 0) return nullptr;
    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jobjectArray arr = env->NewObjectArray(2, strCls, nullptr);
    if (!arr || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jstring jurl = safe_new_string_utf(env, url);
    jstring jpost = safe_new_string_utf(env, post);
    if (jurl) { env->SetObjectArrayElement(arr, 0, jurl); env->DeleteLocalRef(jurl); }
    if (jpost) { env->SetObjectArrayElement(arr, 1, jpost); env->DeleteLocalRef(jpost); }
    return arr;
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_gcw_NativeCore_raBuildLoginRequest(JNIEnv* env, jclass, jstring username, jstring password, jstring apiToken) {
    char url[512] = {}, post[2048] = {};
    int rc = storm_gcw_ra_build_login_request(
        jstring_to_std(env, username).c_str(),
        jstring_to_std(env, password).c_str(),
        jstring_to_std(env, apiToken).c_str(),
        url, sizeof(url), post, sizeof(post));
    return make_url_post_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_gcw_NativeCore_raBuildStartSessionRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint gameId, jstring gameHash, jboolean hardcore) {
    char url[512] = {}, post[2048] = {};
    int rc = storm_gcw_ra_build_start_session_request(
        jstring_to_std(env, username).c_str(),
        jstring_to_std(env, apiToken).c_str(),
        static_cast<uint32_t>(gameId),
        jstring_to_std(env, gameHash).c_str(),
        hardcore == JNI_TRUE ? 1 : 0,
        url, sizeof(url), post, sizeof(post));
    return make_url_post_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_gcw_NativeCore_raBuildAwardRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint achievementId, jboolean hardcore, jstring gameHash) {
    char url[512] = {}, post[2048] = {};
    int rc = storm_gcw_ra_build_award_request(
        jstring_to_std(env, username).c_str(),
        jstring_to_std(env, apiToken).c_str(),
        static_cast<uint32_t>(achievementId),
        hardcore == JNI_TRUE ? 1 : 0,
        jstring_to_std(env, gameHash).c_str(),
        url, sizeof(url), post, sizeof(post));
    return make_url_post_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_gcw_NativeCore_raBuildLboardRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint lboardId, jint score, jstring gameHash) {
    char url[512] = {}, post[2048] = {};
    int rc = storm_gcw_ra_build_lboard_request(
        jstring_to_std(env, username).c_str(),
        jstring_to_std(env, apiToken).c_str(),
        static_cast<uint32_t>(lboardId),
        score,
        jstring_to_std(env, gameHash).c_str(),
        url, sizeof(url), post, sizeof(post));
    return make_url_post_pair(env, rc, url, post);
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_gcw_NativeCore_raBuildPingRequest(JNIEnv* env, jclass, jstring username, jstring apiToken, jint gameId, jstring richPresence, jstring gameHash, jboolean hardcore) {
    char url[512] = {}, post[2048] = {};
    int rc = storm_gcw_ra_build_ping_request(
        jstring_to_std(env, username).c_str(),
        jstring_to_std(env, apiToken).c_str(),
        static_cast<uint32_t>(gameId),
        jstring_to_std(env, richPresence).c_str(),
        jstring_to_std(env, gameHash).c_str(),
        hardcore == JNI_TRUE ? 1 : 0,
        url, sizeof(url), post, sizeof(post));
    return make_url_post_pair(env, rc, url, post);
}


static std::string b2_netplay_jstr(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return "";
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayStartLocal(JNIEnv* env, jclass, jlong handle, jstring gameTitle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    std::string gt = b2_netplay_jstr(env, gameTitle);
    return static_cast<jint>(storm_gcw_netplay_start_local(ctx, gt.c_str()));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayStartLanHost(JNIEnv* env, jclass, jlong handle, jstring gameTitle, jstring roomName, jint tcpPort) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    std::string gt = b2_netplay_jstr(env, gameTitle);
    std::string rn = b2_netplay_jstr(env, roomName);
    return static_cast<jint>(storm_gcw_netplay_start_lan_host(ctx, gt.c_str(), rn.c_str(), static_cast<uint16_t>(tcpPort)));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayStartLanClient(JNIEnv* env, jclass, jlong handle, jstring hostIp, jint tcpPort) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    std::string ip = b2_netplay_jstr(env, hostIp);
    return static_cast<jint>(storm_gcw_netplay_start_lan_client(ctx, ip.c_str(), static_cast<uint16_t>(tcpPort)));
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayStartInternet(JNIEnv* env, jclass, jlong handle, jint mode, jstring roomCode, jint playerSlot, jstring gameTitle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    std::string rc = b2_netplay_jstr(env, roomCode);
    std::string gt = b2_netplay_jstr(env, gameTitle);
    return static_cast<jint>(storm_gcw_netplay_start_internet(ctx, static_cast<int>(mode), rc.c_str(),
                                                            static_cast<int>(playerSlot), gt.c_str(), nullptr, nullptr));
}

JNIEXPORT jobjectArray JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayDiscoverLan(JNIEnv* env, jclass, jint timeoutMs) {
    StormNetplayLanRoom rooms[16]{};
    int n = storm_gcw_netplay_discover_lan(rooms, 16, static_cast<int>(timeoutMs));
    if (n < 0) n = 0;
    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jobjectArray arr = env->NewObjectArray(n, strCls, nullptr);
    if (!arr || env->ExceptionCheck()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    for (int i = 0; i < n; ++i) {
        char line[512]{};
        std::snprintf(line, sizeof(line), "%s|%u|%s|%s|%s|%d",
                      rooms[i].host_ip, static_cast<unsigned>(rooms[i].port),
                      rooms[i].room_name, rooms[i].emulator, rooms[i].game_title, rooms[i].player_count);
        jstring js = safe_new_string_utf(env, line);
        if (js) {
            env->SetObjectArrayElement(arr, i, js);
            env->DeleteLocalRef(js);
        }
    }
    return arr;
}

JNIEXPORT jint JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayPushRelayPacket(JNIEnv* env, jclass, jlong handle, jint frame, jint channel,
                               jint playerSlot, jint flags, jbyteArray payload) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    jbyte* ptr = nullptr;
    jsize len = 0;
    if (payload) {
        len = env->GetArrayLength(payload);
        if (len > 0) {
            ptr = env->GetByteArrayElements(payload, nullptr);
            if (!ptr) return -1;
        }
    }
    int rc = storm_gcw_netplay_push_relay_packet(ctx, static_cast<uint32_t>(frame), static_cast<uint16_t>(channel),
                                             static_cast<uint8_t>(playerSlot), static_cast<uint8_t>(flags),
                                             reinterpret_cast<const uint8_t*>(ptr),
                                             static_cast<uint16_t>(len > 0 ? len : 0));
    if (ptr) env->ReleaseByteArrayElements(payload, ptr, JNI_ABORT);
    return static_cast<jint>(rc);
}

JNIEXPORT jstring JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayGetStatus(JNIEnv* env, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    StormNetplayStatus st{};
    if (storm_gcw_netplay_get_status(ctx, &st) != 0) return safe_new_string_utf(env, "");
    char buf[384]{};
    std::snprintf(buf, sizeof(buf), "%d|%d|%d|%d|%d|%d|%llu|%llu|%s|%s",
                  st.mode, st.active, st.connected, st.player_slot, st.player_count, st.ping_ms,
                  static_cast<unsigned long long>(st.tx_packets),
                  static_cast<unsigned long long>(st.rx_packets),
                  st.room_code, st.status_text);
    return safe_new_string_utf(env, buf);
}

JNIEXPORT void JNICALL
Java_ru_stormgames_gcw_NativeCore_nativeNetplayStop(JNIEnv*, jclass, jlong handle) {
    auto* ctx = reinterpret_cast<StormGcwContext*>(handle);
    storm_gcw_netplay_stop(ctx);
}

} // extern "C"

#endif // ANDROID
