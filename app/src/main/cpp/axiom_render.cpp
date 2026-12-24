#include <android/bitmap.h>
#include <jni.h>

#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define AXIOM_EXPORT extern "C" JNIEXPORT

namespace {

inline int clamp_int(int v, int lo, int hi) noexcept {
    return v < lo ? lo : (v > hi ? hi : v);
}

inline uint8_t clamp_u8(int v) noexcept {
    return static_cast<uint8_t>(clamp_int(v, 0, 255));
}

inline uint32_t pack_argb(uint8_t a, uint8_t r, uint8_t g, uint8_t b) noexcept {
    return static_cast<uint32_t>(r) |
           (static_cast<uint32_t>(g) << 8) |
           (static_cast<uint32_t>(b) << 16) |
           (static_cast<uint32_t>(a) << 24);
}

inline int fast_hash_step(uint32_t& state) noexcept {
    state = state * 1664525u + 1013904223u;
    return static_cast<int>((state >> 24) & 3u) - 1;
}

void blur_pass_horizontal(
    const uint32_t* __restrict src,
    uint32_t* __restrict dst,
    int w,
    int h,
    int radius
) noexcept {
    const int win = radius * 2 + 1;
    const uint32_t inv_mul = (1u << 16) / static_cast<uint32_t>(win);

    for (int y = 0; y < h; ++y) {
        const uint32_t* row_src = src + y * w;
        uint32_t* row_dst = dst + y * w;

        int r_sum = 0, g_sum = 0, b_sum = 0;
        for (int k = -radius; k <= radius; ++k) {
            const uint32_t px = row_src[clamp_int(k, 0, w - 1)];
            r_sum += static_cast<int>(px & 0xFFu);
            g_sum += static_cast<int>((px >> 8) & 0xFFu);
            b_sum += static_cast<int>((px >> 16) & 0xFFu);
        }

        for (int x = 0; x < w; ++x) {
            const uint8_t r = static_cast<uint8_t>((static_cast<uint32_t>(r_sum) * inv_mul) >> 16);
            const uint8_t g = static_cast<uint8_t>((static_cast<uint32_t>(g_sum) * inv_mul) >> 16);
            const uint8_t b = static_cast<uint8_t>((static_cast<uint32_t>(b_sum) * inv_mul) >> 16);
            row_dst[x] = pack_argb(255u, r, g, b);

            const uint32_t p_out = row_src[clamp_int(x - radius, 0, w - 1)];
            const uint32_t p_in = row_src[clamp_int(x + radius + 1, 0, w - 1)];

            r_sum += static_cast<int>(p_in & 0xFFu) - static_cast<int>(p_out & 0xFFu);
            g_sum += static_cast<int>((p_in >> 8) & 0xFFu) - static_cast<int>((p_out >> 8) & 0xFFu);
            b_sum += static_cast<int>((p_in >> 16) & 0xFFu) - static_cast<int>((p_out >> 16) & 0xFFu);
        }
    }
}

void blur_pass_vertical(
    const uint32_t* __restrict src,
    uint32_t* __restrict dst,
    int w,
    int h,
    int radius
) noexcept {
    const int win = radius * 2 + 1;
    const uint32_t inv_mul = (1u << 16) / static_cast<uint32_t>(win);

    for (int x = 0; x < w; ++x) {
        int r_sum = 0, g_sum = 0, b_sum = 0;
        for (int k = -radius; k <= radius; ++k) {
            const uint32_t px = src[clamp_int(k, 0, h - 1) * w + x];
            r_sum += static_cast<int>(px & 0xFFu);
            g_sum += static_cast<int>((px >> 8) & 0xFFu);
            b_sum += static_cast<int>((px >> 16) & 0xFFu);
        }

        for (int y = 0; y < h; ++y) {
            const uint8_t r = static_cast<uint8_t>((static_cast<uint32_t>(r_sum) * inv_mul) >> 16);
            const uint8_t g = static_cast<uint8_t>((static_cast<uint32_t>(g_sum) * inv_mul) >> 16);
            const uint8_t b = static_cast<uint8_t>((static_cast<uint32_t>(b_sum) * inv_mul) >> 16);
            dst[y * w + x] = pack_argb(255u, r, g, b);

            const uint32_t p_out = src[clamp_int(y - radius, 0, h - 1) * w + x];
            const uint32_t p_in = src[clamp_int(y + radius + 1, 0, h - 1) * w + x];

            r_sum += static_cast<int>(p_in & 0xFFu) - static_cast<int>(p_out & 0xFFu);
            g_sum += static_cast<int>((p_in >> 8) & 0xFFu) - static_cast<int>((p_out >> 8) & 0xFFu);
            b_sum += static_cast<int>((p_in >> 16) & 0xFFu) - static_cast<int>((p_out >> 16) & 0xFFu);
        }
    }
}

inline uint64_t fmix64(uint64_t k) noexcept {
    k ^= k >> 33;
    k *= 0xff51afd7ed558ccdULL;
    k ^= k >> 33;
    k *= 0xc4ceb9fe1a85ec53ULL;
    k ^= k >> 33;
    return k;
}

} // namespace

AXIOM_EXPORT jstring JNICALL
Java_dev_vitreo_launcher_graphics_AxiomNativeRender_nativeEngineInfo(JNIEnv* env, jclass) {
#if defined(__aarch64__)
    constexpr const char* arch = "arm64-v8a NEON";
#elif defined(__arm__)
    constexpr const char* arch = "armeabi-v7a";
#elif defined(__x86_64__)
    constexpr const char* arch = "x86_64 SSE";
#else
    constexpr const char* arch = "native";
#endif
    char buf[128];
    snprintf(buf, sizeof(buf), "AxiomOS C++20 RenderCore • %s • 16KB", arch);
    return env->NewStringUTF(buf);
}

AXIOM_EXPORT jfloat JNICALL
Java_dev_vitreo_launcher_graphics_AxiomNativeRender_nativeBlurAndLuminance(
    JNIEnv* env,
    jclass,
    jobject src_bitmap,
    jobject dst_bitmap,
    jint radius,
    jint passes
) {
    if (!src_bitmap || !dst_bitmap) return 0.5f;
    AndroidBitmapInfo src_info{}, dst_info{};
    if (AndroidBitmap_getInfo(env, src_bitmap, &src_info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        AndroidBitmap_getInfo(env, dst_bitmap, &dst_info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return 0.5f;
    }
    if (src_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        dst_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        src_info.width != dst_info.width || src_info.height != dst_info.height ||
        src_info.width == 0 || src_info.height == 0) {
        return 0.5f;
    }

    void* src_raw = nullptr;
    void* dst_raw = nullptr;
    if (AndroidBitmap_lockPixels(env, src_bitmap, &src_raw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return 0.5f;
    }
    if (AndroidBitmap_lockPixels(env, dst_bitmap, &dst_raw) != ANDROID_BITMAP_RESULT_SUCCESS) {
        AndroidBitmap_unlockPixels(env, src_bitmap);
        return 0.5f;
    }

    const int w = static_cast<int>(src_info.width);
    const int h = static_cast<int>(src_info.height);
    const size_t count = static_cast<size_t>(w) * static_cast<size_t>(h);
    const auto* src_px = static_cast<const uint32_t*>(src_raw);
    auto* dst_px = static_cast<uint32_t*>(dst_raw);

    float lum_sum = 0.0f;
    for (int r = 0; r < 8; ++r) {
        int sy = static_cast<int>((static_cast<float>(r) + 0.5f) * h / 8.0f);
        if (sy >= h) sy = h - 1;
        for (int c = 0; c < 6; ++c) {
            int sx = static_cast<int>((static_cast<float>(c) + 0.5f) * w / 6.0f);
            if (sx >= w) sx = w - 1;
            const uint32_t px = src_px[sy * w + sx];
            lum_sum += 0.2126f * (static_cast<float>(px & 0xFFu) / 255.0f) +
                       0.7152f * (static_cast<float>((px >> 8) & 0xFFu) / 255.0f) +
                       0.0722f * (static_cast<float>((px >> 16) & 0xFFu) / 255.0f);
        }
    }

    auto* work = static_cast<uint32_t*>(malloc(count * sizeof(uint32_t)));
    if (!work) {
        AndroidBitmap_unlockPixels(env, dst_bitmap);
        AndroidBitmap_unlockPixels(env, src_bitmap);
        return lum_sum / 48.0f;
    }

    memcpy(dst_px, src_px, count * sizeof(uint32_t));
    const int rad = clamp_int(static_cast<int>(radius), 1, 24);
    const int iter = clamp_int(static_cast<int>(passes), 1, 5);
    for (int p = 0; p < iter; ++p) {
        blur_pass_horizontal(dst_px, work, w, h, rad);
        blur_pass_vertical(work, dst_px, w, h, rad);
    }
    free(work);

    uint32_t rng = 0xA105C20u;
    for (size_t i = 0; i < count; ++i) {
        const uint32_t px = dst_px[i];
        const int d = fast_hash_step(rng);
        dst_px[i] = pack_argb(
            255u,
            clamp_u8(static_cast<int>(px & 0xFFu) + d),
            clamp_u8(static_cast<int>((px >> 8) & 0xFFu) + d),
            clamp_u8(static_cast<int>((px >> 16) & 0xFFu) + d)
        );
    }

    AndroidBitmap_unlockPixels(env, dst_bitmap);
    AndroidBitmap_unlockPixels(env, src_bitmap);
    return lum_sum / 48.0f;
}

AXIOM_EXPORT jlong JNICALL
Java_dev_vitreo_launcher_graphics_AxiomNativeRender_nativeFastBitmapHash(
    JNIEnv* env,
    jclass,
    jobject bitmap
) {
    if (!bitmap) return 0L;
    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return 0L;

    void* raw = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &raw) != ANDROID_BITMAP_RESULT_SUCCESS) return 0L;

    const auto* bytes = static_cast<const uint8_t*>(raw);
    const size_t total = static_cast<size_t>(info.stride) * static_cast<size_t>(info.height);
    uint64_t h = 0xcbf29ce484222325ULL;
    h ^= static_cast<uint64_t>(info.width) * 0x9e3779b97f4a7c15ULL;
    h ^= static_cast<uint64_t>(info.height) * 0xbf58476d1ce4e5b9ULL;

    const size_t words = total / 8;
    const auto* wptr = reinterpret_cast<const uint64_t*>(bytes);
    const size_t step = words > 65536 ? (words / 32768) : 1;
    for (size_t i = 0; i < words; i += step) {
        h ^= wptr[i];
        h *= 0x100000001b3ULL;
    }

    AndroidBitmap_unlockPixels(env, bitmap);
    return static_cast<jlong>(fmix64(h));
}

AXIOM_EXPORT void JNICALL
Java_dev_vitreo_launcher_graphics_AxiomNativeRender_nativeGenerateGrain(
    JNIEnv* env,
    jclass,
    jobject dst_bitmap,
    jint alpha_max
) {
    if (!dst_bitmap) return;
    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, dst_bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return;

    void* raw = nullptr;
    if (AndroidBitmap_lockPixels(env, dst_bitmap, &raw) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    const size_t count = static_cast<size_t>(info.width) * static_cast<size_t>(info.height);
    auto* px = static_cast<uint32_t*>(raw);
    uint32_t rng = 0x5A17C9E3u;
    const int amax = clamp_int(static_cast<int>(alpha_max), 2, 48);

    for (size_t i = 0; i < count; ++i) {
        rng = rng * 1664525u + 1013904223u;
        const int v = static_cast<int>((rng >> 24) & 0xFFu);
        const uint8_t a = v > 128 ? static_cast<uint8_t>(((v - 128) * amax) / 127) : 0u;
        px[i] = pack_argb(a, 255u, 255u, 255u);
    }

    AndroidBitmap_unlockPixels(env, dst_bitmap);
}
