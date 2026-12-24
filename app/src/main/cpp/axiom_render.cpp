#include <android/bitmap.h>
#include <jni.h>
#include <pthread.h>

#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#if defined(__ARM_NEON) || defined(__ARM_NEON__)
#include <arm_neon.h>
#define AXIOM_HAS_NEON 1
#else
#define AXIOM_HAS_NEON 0
#endif

#define AXIOM_EXPORT extern "C" JNIEXPORT

namespace {

pthread_mutex_t g_scratch_lock = PTHREAD_MUTEX_INITIALIZER;
uint32_t* g_scratch_buf = nullptr;
size_t g_scratch_cap = 0;

// Cap retained scratch memory at 4 MiB so wallpapers never bloat RSS.
constexpr size_t kMaxRetainedScratchPixels = 1024u * 1024u;

uint32_t* acquire_scratch(size_t count, bool& owns_heap) noexcept {
    owns_heap = false;
    if (count == 0) return nullptr;
    if (count <= kMaxRetainedScratchPixels && pthread_mutex_trylock(&g_scratch_lock) == 0) {
        if (g_scratch_cap < count) {
            auto* grown = static_cast<uint32_t*>(realloc(g_scratch_buf, count * sizeof(uint32_t)));
            if (!grown) {
                pthread_mutex_unlock(&g_scratch_lock);
                return nullptr;
            }
            g_scratch_buf = grown;
            g_scratch_cap = count;
        }
        return g_scratch_buf;
    }
    owns_heap = true;
    return static_cast<uint32_t*>(malloc(count * sizeof(uint32_t)));
}

void release_scratch(uint32_t* buf, bool owns_heap) noexcept {
    if (!buf) return;
    if (owns_heap) {
        free(buf);
    } else {
        pthread_mutex_unlock(&g_scratch_lock);
    }
}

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
    const int interior_start = radius;
    const int interior_end = w - radius - 1;

    for (int y = 0; y < h; ++y) {
        const uint32_t* row_src = src + y * w;
        uint32_t* row_dst = dst + y * w;

        uint32_t r_sum = 0, g_sum = 0, b_sum = 0;
        for (int k = -radius; k <= radius; ++k) {
            const uint32_t px = row_src[clamp_int(k, 0, w - 1)];
            r_sum += (px & 0xFFu);
            g_sum += ((px >> 8) & 0xFFu);
            b_sum += ((px >> 16) & 0xFFu);
        }

        if (interior_start < interior_end) {
            for (int x = 0; x < interior_start; ++x) {
                const uint8_t r = static_cast<uint8_t>((r_sum * inv_mul) >> 16);
                const uint8_t g = static_cast<uint8_t>((g_sum * inv_mul) >> 16);
                const uint8_t b = static_cast<uint8_t>((b_sum * inv_mul) >> 16);
                row_dst[x] = pack_argb(255u, r, g, b);

                const uint32_t p_out = row_src[0];
                const uint32_t p_in = row_src[x + radius + 1];
                r_sum += (p_in & 0xFFu) - (p_out & 0xFFu);
                g_sum += ((p_in >> 8) & 0xFFu) - ((p_out >> 8) & 0xFFu);
                b_sum += ((p_in >> 16) & 0xFFu) - ((p_out >> 16) & 0xFFu);
            }
            // Branch-free interior loop (no clamps).
            for (int x = interior_start; x < interior_end; ++x) {
                const uint8_t r = static_cast<uint8_t>((r_sum * inv_mul) >> 16);
                const uint8_t g = static_cast<uint8_t>((g_sum * inv_mul) >> 16);
                const uint8_t b = static_cast<uint8_t>((b_sum * inv_mul) >> 16);
                row_dst[x] = pack_argb(255u, r, g, b);

                const uint32_t p_out = row_src[x - radius];
                const uint32_t p_in = row_src[x + radius + 1];
                r_sum += (p_in & 0xFFu) - (p_out & 0xFFu);
                g_sum += ((p_in >> 8) & 0xFFu) - ((p_out >> 8) & 0xFFu);
                b_sum += ((p_in >> 16) & 0xFFu) - ((p_out >> 16) & 0xFFu);
            }
            for (int x = interior_end; x < w; ++x) {
                const uint8_t r = static_cast<uint8_t>((r_sum * inv_mul) >> 16);
                const uint8_t g = static_cast<uint8_t>((g_sum * inv_mul) >> 16);
                const uint8_t b = static_cast<uint8_t>((b_sum * inv_mul) >> 16);
                row_dst[x] = pack_argb(255u, r, g, b);

                const uint32_t p_out = row_src[clamp_int(x - radius, 0, w - 1)];
                const uint32_t p_in = row_src[w - 1];
                r_sum += (p_in & 0xFFu) - (p_out & 0xFFu);
                g_sum += ((p_in >> 8) & 0xFFu) - ((p_out >> 8) & 0xFFu);
                b_sum += ((p_in >> 16) & 0xFFu) - ((p_out >> 16) & 0xFFu);
            }
        } else {
            for (int x = 0; x < w; ++x) {
                const uint8_t r = static_cast<uint8_t>((r_sum * inv_mul) >> 16);
                const uint8_t g = static_cast<uint8_t>((g_sum * inv_mul) >> 16);
                const uint8_t b = static_cast<uint8_t>((b_sum * inv_mul) >> 16);
                row_dst[x] = pack_argb(255u, r, g, b);

                const uint32_t p_out = row_src[clamp_int(x - radius, 0, w - 1)];
                const uint32_t p_in = row_src[clamp_int(x + radius + 1, 0, w - 1)];
                r_sum += (p_in & 0xFFu) - (p_out & 0xFFu);
                g_sum += ((p_in >> 8) & 0xFFu) - ((p_out >> 8) & 0xFFu);
                b_sum += ((p_in >> 16) & 0xFFu) - ((p_out >> 16) & 0xFFu);
            }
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
    int x = 0;

#if AXIOM_HAS_NEON
    // Process 4 adjacent columns simultaneously via 128-bit NEON SIMD lanes.
    const uint32x4_t v_mask = vdupq_n_u32(0xFFu);
    const uint32x4_t v_alpha = vdupq_n_u32(0xFF000000u);
    const uint32_t inv_mul_u32 = inv_mul;
    const int interior_start = radius;
    const int interior_end = h - radius - 1;

    for (; x + 3 < w; x += 4) {
        uint32x4_t r_sum = vdupq_n_u32(0);
        uint32x4_t g_sum = vdupq_n_u32(0);
        uint32x4_t b_sum = vdupq_n_u32(0);

        for (int k = -radius; k <= radius; ++k) {
            const uint32x4_t px = vld1q_u32(src + clamp_int(k, 0, h - 1) * w + x);
            r_sum = vaddq_u32(r_sum, vandq_u32(px, v_mask));
            g_sum = vaddq_u32(g_sum, vandq_u32(vshrq_n_u32(px, 8), v_mask));
            b_sum = vaddq_u32(b_sum, vandq_u32(vshrq_n_u32(px, 16), v_mask));
        }

        auto store_row = [&](int y) noexcept {
            const uint32x4_t r = vshrq_n_u32(vmulq_n_u32(r_sum, inv_mul_u32), 16);
            const uint32x4_t g = vshrq_n_u32(vmulq_n_u32(g_sum, inv_mul_u32), 16);
            const uint32x4_t b = vshrq_n_u32(vmulq_n_u32(b_sum, inv_mul_u32), 16);
            const uint32x4_t packed = vorrq_u32(
                v_alpha,
                vorrq_u32(r, vorrq_u32(vshlq_n_u32(g, 8), vshlq_n_u32(b, 16)))
            );
            vst1q_u32(dst + y * w + x, packed);
        };

        auto slide_row = [&](int y_out, int y_in) noexcept {
            const uint32x4_t p_out = vld1q_u32(src + y_out * w + x);
            const uint32x4_t p_in = vld1q_u32(src + y_in * w + x);
            r_sum = vsubq_u32(vaddq_u32(r_sum, vandq_u32(p_in, v_mask)), vandq_u32(p_out, v_mask));
            g_sum = vsubq_u32(vaddq_u32(g_sum, vandq_u32(vshrq_n_u32(p_in, 8), v_mask)), vandq_u32(vshrq_n_u32(p_out, 8), v_mask));
            b_sum = vsubq_u32(vaddq_u32(b_sum, vandq_u32(vshrq_n_u32(p_in, 16), v_mask)), vandq_u32(vshrq_n_u32(p_out, 16), v_mask));
        };

        if (interior_start < interior_end) {
            for (int y = 0; y < interior_start; ++y) {
                store_row(y);
                slide_row(0, y + radius + 1);
            }
            for (int y = interior_start; y < interior_end; ++y) {
                store_row(y);
                slide_row(y - radius, y + radius + 1);
            }
            for (int y = interior_end; y < h; ++y) {
                store_row(y);
                slide_row(clamp_int(y - radius, 0, h - 1), h - 1);
            }
        } else {
            for (int y = 0; y < h; ++y) {
                store_row(y);
                slide_row(clamp_int(y - radius, 0, h - 1), clamp_int(y + radius + 1, 0, h - 1));
            }
        }
    }
#endif

    // Scalar tail for remaining 0..3 columns (or non-NEON architectures).
    for (; x < w; ++x) {
        uint32_t r_sum = 0, g_sum = 0, b_sum = 0;
        for (int k = -radius; k <= radius; ++k) {
            const uint32_t px = src[clamp_int(k, 0, h - 1) * w + x];
            r_sum += (px & 0xFFu);
            g_sum += ((px >> 8) & 0xFFu);
            b_sum += ((px >> 16) & 0xFFu);
        }

        for (int y = 0; y < h; ++y) {
            const uint8_t r = static_cast<uint8_t>((r_sum * inv_mul) >> 16);
            const uint8_t g = static_cast<uint8_t>((g_sum * inv_mul) >> 16);
            const uint8_t b = static_cast<uint8_t>((b_sum * inv_mul) >> 16);
            dst[y * w + x] = pack_argb(255u, r, g, b);

            const uint32_t p_out = src[clamp_int(y - radius, 0, h - 1) * w + x];
            const uint32_t p_in = src[clamp_int(y + radius + 1, 0, h - 1) * w + x];

            r_sum += (p_in & 0xFFu) - (p_out & 0xFFu);
            g_sum += ((p_in >> 8) & 0xFFu) - ((p_out >> 8) & 0xFFu);
            b_sum += ((p_in >> 16) & 0xFFu) - ((p_out >> 16) & 0xFFu);
        }
    }
}

void apply_dither(uint32_t* px, size_t count) noexcept {
    size_t i = 0;
    uint32_t rng = 0xA105C20u;

#if AXIOM_HAS_NEON
    const uint32x4_t v_mask = vdupq_n_u32(0xFFu);
    const uint32x4_t v_alpha = vdupq_n_u32(0xFF000000u);
    const int32x4_t v_zero = vdupq_n_s32(0);
    const int32x4_t v_max = vdupq_n_s32(255);

    for (; i + 3 < count; i += 4) {
        int32_t d[4];
        d[0] = fast_hash_step(rng);
        d[1] = fast_hash_step(rng);
        d[2] = fast_hash_step(rng);
        d[3] = fast_hash_step(rng);
        const int32x4_t vd = vld1q_s32(d);
        const uint32x4_t vpx = vld1q_u32(px + i);

        const int32x4_t r = vminq_s32(v_max, vmaxq_s32(v_zero, vaddq_s32(vreinterpretq_s32_u32(vandq_u32(vpx, v_mask)), vd)));
        const int32x4_t g = vminq_s32(v_max, vmaxq_s32(v_zero, vaddq_s32(vreinterpretq_s32_u32(vandq_u32(vshrq_n_u32(vpx, 8), v_mask)), vd)));
        const int32x4_t b = vminq_s32(v_max, vmaxq_s32(v_zero, vaddq_s32(vreinterpretq_s32_u32(vandq_u32(vshrq_n_u32(vpx, 16), v_mask)), vd)));

        const uint32x4_t out = vorrq_u32(
            v_alpha,
            vorrq_u32(
                vreinterpretq_u32_s32(r),
                vorrq_u32(vshlq_n_u32(vreinterpretq_u32_s32(g), 8), vshlq_n_u32(vreinterpretq_u32_s32(b), 16))
            )
        );
        vst1q_u32(px + i, out);
    }
#endif

    for (; i < count; ++i) {
        const uint32_t p = px[i];
        const int d = fast_hash_step(rng);
        px[i] = pack_argb(
            255u,
            clamp_u8(static_cast<int>(p & 0xFFu) + d),
            clamp_u8(static_cast<int>((p >> 8) & 0xFFu) + d),
            clamp_u8(static_cast<int>((p >> 16) & 0xFFu) + d)
        );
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
#elif defined(__arm__) && AXIOM_HAS_NEON
    constexpr const char* arch = "armeabi-v7a NEON";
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

AXIOM_EXPORT void JNICALL
Java_dev_vitreo_launcher_graphics_AxiomNativeRender_nativeTrimScratch(JNIEnv*, jclass) {
    if (pthread_mutex_trylock(&g_scratch_lock) == 0) {
        free(g_scratch_buf);
        g_scratch_buf = nullptr;
        g_scratch_cap = 0;
        pthread_mutex_unlock(&g_scratch_lock);
    }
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
    const size_t row_bytes = static_cast<size_t>(w) * sizeof(uint32_t);
    const size_t count = static_cast<size_t>(w) * static_cast<size_t>(h);
    const bool tight_src = src_info.stride == row_bytes;
    const bool tight_dst = dst_info.stride == row_bytes;

    // Luminance sampling honors actual source stride.
    const auto* src_bytes = static_cast<const uint8_t*>(src_raw);
    float lum_sum = 0.0f;
    for (int r = 0; r < 8; ++r) {
        int sy = static_cast<int>((static_cast<float>(r) + 0.5f) * h / 8.0f);
        if (sy >= h) sy = h - 1;
        const auto* row = reinterpret_cast<const uint32_t*>(src_bytes + static_cast<size_t>(sy) * src_info.stride);
        for (int c = 0; c < 6; ++c) {
            int sx = static_cast<int>((static_cast<float>(c) + 0.5f) * w / 6.0f);
            if (sx >= w) sx = w - 1;
            const uint32_t px = row[sx];
            lum_sum += 0.2126f * (static_cast<float>(px & 0xFFu) / 255.0f) +
                       0.7152f * (static_cast<float>((px >> 8) & 0xFFu) / 255.0f) +
                       0.0722f * (static_cast<float>((px >> 16) & 0xFFu) / 255.0f);
        }
    }

    bool owns_heap = false;
    uint32_t* work = acquire_scratch(count, owns_heap);
    if (!work) {
        AndroidBitmap_unlockPixels(env, dst_bitmap);
        AndroidBitmap_unlockPixels(env, src_bitmap);
        return lum_sum / 48.0f;
    }

    auto* dst_bytes = static_cast<uint8_t*>(dst_raw);
    auto* dst_px = static_cast<uint32_t*>(dst_raw);
    uint32_t* tight_buf = nullptr;
    bool owns_tight = false;

    if (tight_dst) {
        tight_buf = dst_px;
        if (tight_src) {
            memcpy(tight_buf, src_raw, count * sizeof(uint32_t));
        } else {
            for (int y = 0; y < h; ++y) {
                memcpy(tight_buf + y * w, src_bytes + static_cast<size_t>(y) * src_info.stride, row_bytes);
            }
        }
    } else {
        tight_buf = static_cast<uint32_t*>(malloc(count * sizeof(uint32_t)));
        if (!tight_buf) {
            release_scratch(work, owns_heap);
            AndroidBitmap_unlockPixels(env, dst_bitmap);
            AndroidBitmap_unlockPixels(env, src_bitmap);
            return lum_sum / 48.0f;
        }
        owns_tight = true;
        for (int y = 0; y < h; ++y) {
            memcpy(tight_buf + y * w, src_bytes + static_cast<size_t>(y) * src_info.stride, row_bytes);
        }
    }

    const int rad = clamp_int(static_cast<int>(radius), 1, 24);
    const int iter = clamp_int(static_cast<int>(passes), 1, 5);
    for (int p = 0; p < iter; ++p) {
        blur_pass_horizontal(tight_buf, work, w, h, rad);
        blur_pass_vertical(work, tight_buf, w, h, rad);
    }
    release_scratch(work, owns_heap);

    apply_dither(tight_buf, count);

    if (owns_tight) {
        for (int y = 0; y < h; ++y) {
            memcpy(dst_bytes + static_cast<size_t>(y) * dst_info.stride, tight_buf + y * w, row_bytes);
        }
        free(tight_buf);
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

    const int w = static_cast<int>(info.width);
    const int h = static_cast<int>(info.height);
    auto* bytes = static_cast<uint8_t*>(raw);
    uint32_t rng = 0x5A17C9E3u;
    const int amax = clamp_int(static_cast<int>(alpha_max), 2, 48);

    for (int y = 0; y < h; ++y) {
        auto* row = reinterpret_cast<uint32_t*>(bytes + static_cast<size_t>(y) * info.stride);
        for (int x = 0; x < w; ++x) {
            rng = rng * 1664525u + 1013904223u;
            const int v = static_cast<int>((rng >> 24) & 0xFFu);
            const uint8_t a = v > 128 ? static_cast<uint8_t>(((v - 128) * amax) / 127) : 0u;
            row[x] = pack_argb(a, 255u, 255u, 255u);
        }
    }

    AndroidBitmap_unlockPixels(env, dst_bitmap);
}
