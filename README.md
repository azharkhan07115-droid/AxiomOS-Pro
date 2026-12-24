# AxiomOS Pro (C++20 RenderCore Edition)

**AxiomOS Pro** (`com.axiomos.launcher`) is a fully rebranded, **C++20-accelerated**, **16 KB aligned**, zero-lag fork of the MIT-licensed [Vitreo Launcher](https://github.com/sPROFFEs/vitreo-launcher) — featuring real **iOS 26 Liquid Glass**, **iOS 16 Classic**, and **Cyberpunk HUD** themes for Android 12+.

## What Makes AxiomOS Pro Ultra-Fast

- **C++20 Native RenderCore (`app/src/main/cpp/axiom_render.cpp`)**
  - Zero `libc++_static` bloat (`ANDROID_STL=none`, `-O3 -ffast-math -fno-exceptions -fno-rtti`): **`8.4 KB`** (`arm64-v8a`), **`6.7 KB`** (`armeabi-v7a`), **`8.4 KB`** (`x86_64`) stripped, **all `LOAD` segments `0x4000` (16 KB) ELF aligned**.
  - **Zero-JVM-allocation Gaussian-approximated blur** + **anti-banding micro-dither** + **Rec. 709 relative luminance** directly via `AndroidBitmap_lockPixels` (`nativeBlurAndLuminance`), replacing multi-pass Kotlin `IntArray` heap allocations.
  - **Zero-GC 64-bit FNV-1a + Murmur3 bitmap fingerprinting** (`nativeFastBitmapHash`), eliminating 8–12 MB `ByteBuffer` heap copies during wallpaper sync and Lock Screen depth caching.
  - **Seamless optical quartz grain synthesis** (`nativeGenerateGrain`).
  - Live native engine telemetry shown in **Settings → About AxiomOS**.
- **0-Lag Low-RAM Optimization (`DevicePerformanceTier`)**
  - Auto-detects `≤ 4.5 GiB` RAM / `isLowRamDevice`:
    - Caps bundled artwork icon cache at **`192 px`** vs `256 px` (down from `320 px` = **2.8× less RAM**).
    - Skips heavy per-panel AGSL chromatic dispersion, 3D camera layer tilts, and live modal `BlurEffect` transitions on low-RAM phones while preserving silky C++20 pre-blurred glass & crisp specular rims.
    - Caches touch `RadialGradient` shaders inside `GlassRenderer` (zero per-frame allocations during press).
    - Tightens wallpaper LRU cache (`12 MB`) and immediately recycles temporary scaled bitmaps after C++20 processing.
- **Full Feature Set (Inherited & Rebranded as AxiomOS)**
  - Real iOS 26 Liquid Glass, iOS 16 Classic, & Cyberpunk HUD themes
  - Real Phone, Safari, Messages, Photos, Calendar, live-ticking Clock, Contacts, Files, Settings icons + icon pack support
  - Live drag-to-rearrange Home, drag-to-group folders, App Library, Android widgets on Home & Today
  - Control Center, Notification Center, optional Notification Island, Lock Screen + optional experimental depth
  - Optional built-in multilingual **AxiomOS Keyboard**

## Download APK

Open the **Actions** tab → latest **AxiomOS Pro C++20 CI** run → download **`AxiomOS-Pro-CPP20-apk`**.

## Attribution & License

AxiomOS Pro preserves the upstream **MIT License** (`LICENSE`, `Copyright (c) 2026 Vitreo contributors`) and full third-party artwork/font notices in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). Independent of Apple, GrapheneOS, and CD PROJEKT RED.
