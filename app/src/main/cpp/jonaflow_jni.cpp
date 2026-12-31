#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <vector>
#include <mutex>
#include <string>
#include <fstream>
#include <cstdarg>

#include "libretro.h"

#define LOG_TAG "JonaFlowJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct CoreApi {
    void* handle = nullptr;
    void (*retro_init)() = nullptr;
    void (*retro_deinit)() = nullptr;
    void (*retro_set_environment)(retro_environment_t) = nullptr;
    void (*retro_set_video_refresh)(retro_video_refresh_t) = nullptr;
    void (*retro_set_audio_sample)(retro_audio_sample_t) = nullptr;
    void (*retro_set_audio_sample_batch)(retro_audio_sample_batch_t) = nullptr;
    void (*retro_set_input_poll)(retro_input_poll_t) = nullptr;
    void (*retro_set_input_state)(retro_input_state_t) = nullptr;
    void (*retro_get_system_info)(struct retro_system_info*) = nullptr;
    void (*retro_get_system_av_info)(struct retro_system_av_info*) = nullptr;
    bool (*retro_load_game)(const struct retro_game_info*) = nullptr;
    void (*retro_unload_game)() = nullptr;
    void (*retro_run)() = nullptr;
    void (*retro_reset)() = nullptr;
    size_t (*retro_serialize_size)() = nullptr;
    bool (*retro_serialize)(void*, size_t) = nullptr;
    bool (*retro_unserialize)(const void*, size_t) = nullptr;
};

CoreApi g_core;
std::mutex g_mutex;
ANativeWindow* g_window = nullptr;
std::atomic<uint16_t> g_input_masks[2] = {0, 0};
int g_pixel_format = RETRO_PIXEL_FORMAT_RGB565;
double g_fps = 60.0;
double g_sample_rate = 32040.0;
std::string g_save_dir;
std::string g_system_dir;
bool g_game_loaded = false;

std::vector<int16_t> g_audio_frame;
std::vector<uint8_t> g_rom_buffer;

void retro_log_cb(enum retro_log_level level, const char* fmt, ...) {
    (void)level;
    va_list args;
    va_start(args, fmt);
    __android_log_vprint(ANDROID_LOG_DEBUG, LOG_TAG, fmt, args);
    va_end(args);
}

bool retro_env_cb(unsigned cmd, void* data) {
    switch (cmd) {
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE: {
            auto* cb = static_cast<struct retro_log_callback*>(data);
            cb->log = retro_log_cb;
            return true;
        }
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
            auto* fmt = static_cast<enum retro_pixel_format*>(data);
            if (*fmt == RETRO_PIXEL_FORMAT_RGB565 || *fmt == RETRO_PIXEL_FORMAT_0RGB1555 ||
                *fmt == RETRO_PIXEL_FORMAT_XRGB8888) {
                g_pixel_format = *fmt;
                return true;
            }
            return false;
        }
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY: {
            *static_cast<const char**>(data) = g_system_dir.c_str();
            return true;
        }
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY: {
            *static_cast<const char**>(data) = g_save_dir.c_str();
            return true;
        }
        case RETRO_ENVIRONMENT_GET_CAN_DUPE: {
            *static_cast<bool*>(data) = true;
            return true;
        }
        case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS:
            return true;
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
        case RETRO_ENVIRONMENT_SET_VARIABLES:
        case RETRO_ENVIRONMENT_SET_SUPPORT_ACHIEVEMENTS:
            return true;
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            auto* var = static_cast<struct retro_variable*>(data);
            var->value = nullptr;
            return false;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE: {
            *static_cast<bool*>(data) = false;
            return true;
        }
        default:
            return false;
    }
}

static inline uint16_t convert_0rgb1555_to_rgb565(uint16_t p) {
    uint16_t r = (p >> 10) & 0x1F;
    uint16_t g = (p >> 5) & 0x1F;
    uint16_t b = p & 0x1F;
    return static_cast<uint16_t>((r << 11) | (g << 6) | b);
}

static inline uint16_t convert_xrgb8888_to_rgb565(uint32_t p) {
    uint16_t r = (p >> 19) & 0x1F;
    uint16_t g = (p >> 10) & 0x3F;
    uint16_t b = (p >> 3) & 0x1F;
    return static_cast<uint16_t>((r << 11) | (g << 5) | b);
}

void retro_video_cb(const void* data, unsigned width, unsigned height, size_t pitch) {
    if (!data || !g_window || width == 0 || height == 0) return;

    ANativeWindow_setBuffersGeometry(g_window, static_cast<int32_t>(width),
                                     static_cast<int32_t>(height), WINDOW_FORMAT_RGB_565);

    ANativeWindow_Buffer buffer;
    if (ANativeWindow_lock(g_window, &buffer, nullptr) != 0) return;

    auto* dst = static_cast<uint16_t*>(buffer.bits);
    const int dstStride = buffer.stride;
    const unsigned copyW = (width < static_cast<unsigned>(buffer.width)) ? width : static_cast<unsigned>(buffer.width);
    const unsigned copyH = (height < static_cast<unsigned>(buffer.height)) ? height : static_cast<unsigned>(buffer.height);

    if (g_pixel_format == RETRO_PIXEL_FORMAT_RGB565) {
        const auto* src = static_cast<const uint8_t*>(data);
        for (unsigned y = 0; y < copyH; ++y) {
            std::memcpy(dst + y * dstStride, src + y * pitch, copyW * sizeof(uint16_t));
        }
    } else if (g_pixel_format == RETRO_PIXEL_FORMAT_0RGB1555) {
        const auto* src = static_cast<const uint8_t*>(data);
        for (unsigned y = 0; y < copyH; ++y) {
            const auto* row = reinterpret_cast<const uint16_t*>(src + y * pitch);
            uint16_t* out = dst + y * dstStride;
            for (unsigned x = 0; x < copyW; ++x) {
                out[x] = convert_0rgb1555_to_rgb565(row[x]);
            }
        }
    } else if (g_pixel_format == RETRO_PIXEL_FORMAT_XRGB8888) {
        const auto* src = static_cast<const uint8_t*>(data);
        for (unsigned y = 0; y < copyH; ++y) {
            const auto* row = reinterpret_cast<const uint32_t*>(src + y * pitch);
            uint16_t* out = dst + y * dstStride;
            for (unsigned x = 0; x < copyW; ++x) {
                out[x] = convert_xrgb8888_to_rgb565(row[x]);
            }
        }
    }

    ANativeWindow_unlockAndPost(g_window);
}

void retro_audio_sample_cb(int16_t left, int16_t right) {
    g_audio_frame.push_back(left);
    g_audio_frame.push_back(right);
}

size_t retro_audio_batch_cb(const int16_t* data, size_t frames) {
    if (data && frames > 0) {
        const size_t count = frames * 2;
        const size_t oldSize = g_audio_frame.size();
        g_audio_frame.resize(oldSize + count);
        std::memcpy(g_audio_frame.data() + oldSize, data, count * sizeof(int16_t));
    }
    return frames;
}

void retro_input_poll_cb() {}

int16_t retro_input_state_cb(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port >= 2 || device != RETRO_DEVICE_JOYPAD || index != 0) return 0;
    uint16_t mask = g_input_masks[port].load(std::memory_order_relaxed);
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) {
        return static_cast<int16_t>(mask);
    }
    if (id < 16) {
        return (mask & (1u << id)) ? 1 : 0;
    }
    return 0;
}

template <typename T>
bool load_sym(void* handle, const char* name, T& out) {
    out = reinterpret_cast<T>(dlsym(handle, name));
    if (!out) {
        LOGE("Missing symbol: %s", name);
        return false;
    }
    return true;
}

void unload_core_locked() {
    if (g_core.handle) {
        if (g_game_loaded && g_core.retro_unload_game) {
            g_core.retro_unload_game();
        }
        if (g_core.retro_deinit) {
            g_core.retro_deinit();
        }
        dlclose(g_core.handle);
    }
    g_core = CoreApi{};
    g_game_loaded = false;
    g_input_masks[0].store(0, std::memory_order_relaxed);
    g_input_masks[1].store(0, std::memory_order_relaxed);
    std::vector<uint8_t>().swap(g_rom_buffer);
    std::vector<int16_t>().swap(g_audio_frame);
}

} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeLoadCoreAndGame(
        JNIEnv* env, jobject,
        jstring jCoreLibName, jstring jRomPath,
        jbyteArray jRomBytes, jstring jSaveDir) {
    std::lock_guard<std::mutex> lock(g_mutex);
    unload_core_locked();

    const char* coreName = env->GetStringUTFChars(jCoreLibName, nullptr);
    const char* romPath = env->GetStringUTFChars(jRomPath, nullptr);
    const char* saveDir = env->GetStringUTFChars(jSaveDir, nullptr);

    g_save_dir = saveDir ? saveDir : "";
    g_system_dir = g_save_dir;

    void* handle = dlopen(coreName, RTLD_NOW);
    if (!handle) {
        LOGE("dlopen(%s) failed: %s", coreName, dlerror());
        env->ReleaseStringUTFChars(jCoreLibName, coreName);
        env->ReleaseStringUTFChars(jRomPath, romPath);
        env->ReleaseStringUTFChars(jSaveDir, saveDir);
        return JNI_FALSE;
    }

    g_core.handle = handle;
    bool ok = load_sym(handle, "retro_init", g_core.retro_init) &&
              load_sym(handle, "retro_deinit", g_core.retro_deinit) &&
              load_sym(handle, "retro_set_environment", g_core.retro_set_environment) &&
              load_sym(handle, "retro_set_video_refresh", g_core.retro_set_video_refresh) &&
              load_sym(handle, "retro_set_audio_sample", g_core.retro_set_audio_sample) &&
              load_sym(handle, "retro_set_audio_sample_batch", g_core.retro_set_audio_sample_batch) &&
              load_sym(handle, "retro_set_input_poll", g_core.retro_set_input_poll) &&
              load_sym(handle, "retro_set_input_state", g_core.retro_set_input_state) &&
              load_sym(handle, "retro_get_system_info", g_core.retro_get_system_info) &&
              load_sym(handle, "retro_get_system_av_info", g_core.retro_get_system_av_info) &&
              load_sym(handle, "retro_load_game", g_core.retro_load_game) &&
              load_sym(handle, "retro_unload_game", g_core.retro_unload_game) &&
              load_sym(handle, "retro_run", g_core.retro_run) &&
              load_sym(handle, "retro_reset", g_core.retro_reset) &&
              load_sym(handle, "retro_serialize_size", g_core.retro_serialize_size) &&
              load_sym(handle, "retro_serialize", g_core.retro_serialize) &&
              load_sym(handle, "retro_unserialize", g_core.retro_unserialize);

    if (!ok) {
        unload_core_locked();
        env->ReleaseStringUTFChars(jCoreLibName, coreName);
        env->ReleaseStringUTFChars(jRomPath, romPath);
        env->ReleaseStringUTFChars(jSaveDir, saveDir);
        return JNI_FALSE;
    }

    g_pixel_format = RETRO_PIXEL_FORMAT_RGB565;
    g_core.retro_set_environment(retro_env_cb);
    g_core.retro_set_video_refresh(retro_video_cb);
    g_core.retro_set_audio_sample(retro_audio_sample_cb);
    g_core.retro_set_audio_sample_batch(retro_audio_batch_cb);
    g_core.retro_set_input_poll(retro_input_poll_cb);
    g_core.retro_set_input_state(retro_input_state_cb);
    g_core.retro_init();

    struct retro_game_info game{};
    game.path = romPath;
    game.meta = nullptr;

    if (jRomBytes != nullptr) {
        jsize len = env->GetArrayLength(jRomBytes);
        g_rom_buffer.resize(static_cast<size_t>(len));
        env->GetByteArrayRegion(jRomBytes, 0, len, reinterpret_cast<jbyte*>(g_rom_buffer.data()));
        game.data = g_rom_buffer.data();
        game.size = g_rom_buffer.size();
    } else {
        game.data = nullptr;
        game.size = 0;
    }

    g_game_loaded = g_core.retro_load_game(&game);
    if (g_game_loaded) {
        struct retro_system_av_info av{};
        g_core.retro_get_system_av_info(&av);
        g_fps = av.timing.fps > 1.0 ? av.timing.fps : 60.0;
        g_sample_rate = av.timing.sample_rate > 1000.0 ? av.timing.sample_rate : 32040.0;
        LOGI("Loaded %s | fps=%.2f | sample_rate=%.1f", romPath, g_fps, g_sample_rate);
    } else {
        LOGE("retro_load_game failed for %s", romPath);
        unload_core_locked();
    }

    env->ReleaseStringUTFChars(jCoreLibName, coreName);
    env->ReleaseStringUTFChars(jRomPath, romPath);
    env->ReleaseStringUTFChars(jSaveDir, saveDir);
    return g_game_loaded ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeSetSurface(JNIEnv* env, jobject, jobject surface) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_window) {
        ANativeWindow_release(g_window);
        g_window = nullptr;
    }
    if (surface) {
        g_window = ANativeWindow_fromSurface(env, surface);
    }
}

JNIEXPORT void JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeSetInputMasks(JNIEnv*, jobject, jint p1Mask, jint p2Mask) {
    g_input_masks[0].store(static_cast<uint16_t>(p1Mask & 0xFFFF), std::memory_order_relaxed);
    g_input_masks[1].store(static_cast<uint16_t>(p2Mask & 0xFFFF), std::memory_order_relaxed);
}

JNIEXPORT jshortArray JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeStepFrame(JNIEnv* env, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_game_loaded || !g_core.retro_run) return nullptr;

    g_audio_frame.clear();
    g_core.retro_run();

    if (g_audio_frame.empty()) return nullptr;
    jsize count = static_cast<jsize>(g_audio_frame.size());
    jshortArray arr = env->NewShortArray(count);
    if (arr) {
        env->SetShortArrayRegion(arr, 0, count, g_audio_frame.data());
    }
    return arr;
}

JNIEXPORT jdouble JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeGetSampleRate(JNIEnv*, jobject) {
    return g_sample_rate;
}

JNIEXPORT jdouble JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeGetFps(JNIEnv*, jobject) {
    return g_fps;
}

JNIEXPORT void JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeReset(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_game_loaded && g_core.retro_reset) {
        g_core.retro_reset();
    }
}

JNIEXPORT jboolean JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeSaveState(JNIEnv* env, jobject, jstring jPath) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_game_loaded || !g_core.retro_serialize_size || !g_core.retro_serialize) return JNI_FALSE;
    size_t size = g_core.retro_serialize_size();
    if (size == 0) return JNI_FALSE;
    std::vector<uint8_t> buf(size);
    if (!g_core.retro_serialize(buf.data(), size)) return JNI_FALSE;

    const char* path = env->GetStringUTFChars(jPath, nullptr);
    std::ofstream out(path, std::ios::binary | std::ios::trunc);
    bool ok = false;
    if (out.is_open()) {
        out.write(reinterpret_cast<const char*>(buf.data()), static_cast<std::streamsize>(size));
        ok = out.good();
    }
    env->ReleaseStringUTFChars(jPath, path);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeLoadState(JNIEnv* env, jobject, jstring jPath) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_game_loaded || !g_core.retro_unserialize) return JNI_FALSE;
    const char* path = env->GetStringUTFChars(jPath, nullptr);
    std::ifstream in(path, std::ios::binary | std::ios::ate);
    bool ok = false;
    if (in.is_open()) {
        std::streamsize size = in.tellg();
        if (size > 0) {
            in.seekg(0, std::ios::beg);
            std::vector<uint8_t> buf(static_cast<size_t>(size));
            if (in.read(reinterpret_cast<char*>(buf.data()), size)) {
                ok = g_core.retro_unserialize(buf.data(), buf.size());
            }
        }
    }
    env->ReleaseStringUTFChars(jPath, path);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_jonaflow_tv_emu_NativeLibretro_nativeUnload(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_window) {
        ANativeWindow_release(g_window);
        g_window = nullptr;
    }
    unload_core_locked();
}

} // extern "C"
