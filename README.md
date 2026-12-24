# AxiomOS Pro (Personal Zero-Compression Offline Edition)

An ultra-smooth, **100% offline** Android home launcher engineered from MIT-licensed [Vitreo Launcher](https://github.com/sPROFFEs/vitreo-launcher) with a custom **C++20 ARM NEON native rendering engine (`libaxiom_render.so`)**, **zero visual compression across 2–16 GB RAM devices**, and **zero network, update, or tracking code**.

## Key Guarantees

- **Zero Visual, Icon & Lighting Compression (2 GB – 16 GB RAM):**
  - Identical **320 px** bundled app icons across every device tier.
  - Identical **180 px** C++20 Gaussian-frosted wallpaper textures with anti-banding micro-dither across every device tier.
  - Identical **full AGSL `RuntimeShader` Liquid Glass** refraction, chromatic dispersion, shadows (`3.dp`/`6.dp`), press scale, **3D touch tilt (`±2.5°`)**, and live **9 dp modal `BlurEffect`** across every API 33+ device tier.
- **Systems-Engineering Optimization (Zero Visual Trade-Offs):**
  - **C++20 RenderCore (`libaxiom_render.so`, `ANDROID_STL=none`, 16 KB `0x4000` ELF aligned):** 128-bit **ARM NEON** SIMD 4-column vertical sliding-window blur + vectorized anti-banding dither, branch-free horizontal interior loop, row-stride safety, and mutex-guarded reusable scratch buffer trimmed via `nativeTrimScratch()`.
  - **Shared Immutable GPU `BitmapShader` Pool:** Eliminates 40–80 duplicate native `BitmapShader` allocations across panels by translating canvas space instead of mutating shared shaders.
  - **ALU-Optimized AGSL Shader (`glass.agsl`):** Single SDF/normal evaluation per pixel and polynomial fresnel/specular (`x*x*x`) avoiding GPU `pow()` transcendentals.
  - **Zero-Allocation Frame Rendering:** Pre-computed 192-point G2 continuous `IconShape` superellipse table + LRU `Path` cache; hoisted `Paint`/`Typeface`/`ColorMatrix`/`Path` in `IosAppIcons`, `LockScreenSurface`, and `LauncherTile`; pre-quantized `menuBlurEffects`; background daemon pre-warm of `glass.agsl`.
  - **RAM-Tiered *Off-Screen* Cache & Prefetch Budgets:** Only non-visual cache sizes & `HorizontalPager` prefetch (`beyondViewportPageCount`) scale with RAM:
    - **Smart Compact (≤ 3.5 GB):** 8 MB wallpapers / 6 MB icons / 2 MB thumbnails / `beyondViewportPageCount = 0`
    - **Smart Balanced (3.5–6.5 GB):** 14 MB wallpapers / 10 MB icons / 4 MB thumbnails / `beyondViewportPageCount = 1`
    - **Smart Ultra (≥ 6.5 GB):** 32 MB wallpapers / 20 MB icons / 8 MB thumbnails / `beyondViewportPageCount = 2`
  - **Android 14–17 `onTrimMemory` Fix:** Responds to `TRIM_MEMORY_UI_HIDDEN` and `TRIM_MEMORY_BACKGROUND` (plus legacy API 31–33 constants).
  - **R8 Full Mode** enabled explicitly in `gradle.properties`.
- **100% Offline Personal Edition:**
  - Removed `INTERNET`, `REQUEST_INSTALL_PACKAGES`, and `UPDATE_PACKAGES_WITHOUT_USER_ACTION` permissions (cannot open sockets or transmit any data). Keeps read-only `ACCESS_NETWORK_STATE` solely for the local Status Bar & Control Center Wi-Fi/Cellular icons.
  - Removed self-updater (`update/`), online RSS news feed (`news/`), HTTP client (`net/`), update UI, and news UI.
  - Verified automatically in GitHub Actions CI via `aapt2 dump permissions`.

## License & Attribution

MIT License — see [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Built on top of MIT-licensed `sPROFFEs/vitreo-launcher`.
