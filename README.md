# FusionHUD

A lightweight, drop-in **in-game performance HUD** for Android — extracted from
[Bannerlator](https://github.com/The412Banner) so other Winlator-fork developers can add a polished perf
overlay without re-implementing the sysfs/procfs plumbing.

FusionHUD is a **composited overlay**: a single Android `View` (`FusionHudView`) that draws with
`Canvas` on top of your game surface, refreshing itself about once a second **off** the render/present
path. It is **not** the real MangoHud Vulkan layer. MangoHud is a Vulkan layer (`VK_LAYER_MANGOHUD_overlay`)
that interposes on `vkQueuePresentKHR` and draws inside the app's own swapchain; FusionHUD's flagship look
is *MangoHud-inspired* but is drawn by the host app as an ordinary overlay view. That trade is deliberate:

- **Works on any renderer** — GL, Vulkan, `zink`/wrapper, ANGLE — because it never hooks the driver.
- **No layer plumbing** — nothing to inject, no `VK_INSTANCE_LAYERS`, no per-driver enablement.
- The cost: it reads metrics from the OS (procfs/sysfs/`BatteryManager`), not from the graphics API, so a
  few GPU figures depend on what the kernel exposes (see the cross-vendor probing below), and it can't see
  swapchain-internal timings the way an in-swapchain layer can.

Built as classic Android Views (`Canvas` drawing) — **no Jetpack Compose**. Self-refreshing on a
coroutine (`kotlinx-coroutines-android`); you just tick FPS once per presented frame.

> Deep technical dive (architecture, every metric's read path, the diagnostics format, threading, API):
> **[docs/FUSION_HUD.md](docs/FUSION_HUD.md)**.

## One style, six sizes

FusionHUD ships a **single** overlay — the **Fusion** style (`widget.fusionhud.FusionHudView`) — in
**six sizes**, all drawn as a cut-corner neon panel: a glowing frame in your accent colour fading into a
second shade of it, slanted stripes on the edges, dividers and bold sans text. Tap the HUD to cycle sizes,
or set `hudSize=<token>` in the config string. (Enum: `FusionSize`; the switch set each size renders is the
single source of truth in `FusionSize.supportedChips()`.)

| Size | Token | What it shows |
|------|-------|---------------|
| **Full** | `full` | GPU name · watts header; GPU / CPU / RAM / BAT in aligned columns; display server · resolution; big FPS with AVG and the 1% / 0.1% / 0.01% lows; frame-time graph; clock. |
| **Tiles** | `tiles` | GPU name header, then one small neon box per reading (FPS, frame time, GPU, CPU, VRAM, RAM, BAT, API, display). |
| **Pill** | `pill` | API caption, big FPS and clock on the left; GPU name · watts, GPU / CPU / BAT with temperatures and display server · frame time on the right. A GPU name much wider than the stats gets its own line across the top. |
| **Minimal** | `minimal` | API caption, big FPS, the lows, optional graph, then display server · frame time and the clock. |
| **Mega** | `mega` | GPU / CPU and every core with a usage bar on the left; RAM, swap, network, battery and the FPS block on the right; resolution, display, Proton, graph, DX version and wrapper along the bottom. |
| **Bar** | `bar` | One thin strip, sections split by dividers: API · display, FPS · ms, graph, GPU, CPU, RAM, BAT, clock. It uses the same switches as the other sizes: short with Engine and RAM off, the full strip with everything on. |

The frame follows `AppThemeState.getCurrentAccentArgb()` (set it with `setCurrentAccentArgb`); with
`hudOutlineAccent=0` it is grey, and `hudOutline=0` drops the frame. Every size keeps its text clear of the
cut corners. The frame-time graph uses a fixed 0-50 ms scale like MangoHud. The tap-to-cycle /
drag-to-move / long-press-to-lock gestures work in every size.

## Features

- FPS (optional decimal), session avg/min/max, and **percentile lows** (1% / 0.1% / 0.01%) from a
  per-present frametime ring buffer.
- CPU / GPU load, CPU / GPU clock, CPU / GPU temperature with green/amber/red **danger bands** driven by
  the device's own kernel thermal trip points when it declares them.
- RAM, VRAM, swap, per-core CPU load + clock, network up/down (Mega).
- Battery %, power (W), temperature, and a smoothed runtime-left estimate.
- Engine / GPU-model / Wine(Proton) / wrapper / DXVK / VKD3D labels you feed from your emulator.
- Optional readouts your app sets itself (nothing is drawn until you set them): the frame rate reaching the
  screen next to the game's own rate when something adds or drops frames after the game (`60→120`), the
  display server (X11 / Wayland), an HDR state line, and a GPU name reported to games in place of the real
  one. See step 7 of the integration guide.
- Configurable accent colour (the two-tone neon frame), background opacity, outline, scale, and clock.
- **Cross-vendor metric probing** (below) so the same build lights up on Adreno, Mali, PowerVR, Xclipse/
  amdgpu, panfrost, MediaTek and Exynos parts.
- **One-tap diagnostics export** — writes a plain-text report of exactly which sysfs path each metric
  resolved to (or MISS + the candidates it tried + an "exists on this device" dump), so device owners can
  send back the right node for anything that missed. See `exportHudDiagnostics(...)`.

## How metrics are read

All readings come from `widget.HudMetrics`, a single hardened collector (no part of the view touches
sysfs itself). `HudMetrics.snapshot()` reads **everything once per refresh** into an immutable `Snapshot`,
so `onDraw` never touches sysfs/`BatteryManager`. Discovery of the right node per device is done once and
cached. Highlights (full detail in [docs/FUSION_HUD.md](docs/FUSION_HUD.md)):

- **CPU** — `/proc/stat` aggregate delta, with a `scaling_cur_freq / cpuinfo_max_freq` fallback where
  `/proc/stat` is restricted; per-core % and clock from `cpufreq`.
- **GPU load / clock — cross-vendor** — an ordered static candidate list (Adreno KGSL `gpubusy`; Mali
  `misc/mali0` + Exynos `gpusysfs`; PowerVR `pvr`; amdgpu/Xclipse `drm/card0/.../gpu_busy_percent`;
  MediaTek GED `/sys/kernel/ged/hal/gpu_utilization` + `/sys/module/ged/parameters/gpu_loading`; GED clock
  nodes) **plus** a dynamic scan of `/sys/devices/platform/*` and `/sys/class/devfreq` for any node whose name contains a
  GPU token (`gpu`, `mali`, `g3d`, `kgsl`, `panfrost`, `pvr`, `powervr`, `xclipse`, `sgpu`). Each filename
  shape (Adreno `gpubusy` busy/total, Mali `gpuinfo` delta-over-wall-clock, plain percent) is parsed
  correctly. Discovery cached.
- **Temperature** — prioritized CPU and GPU thermal-zone discovery (incl. Qualcomm `gpuss`/`tsens`,
  MediaTek `mtktsgpu`, Exynos `g3d`/`s5p-tmu`, Xclipse/`sgpu`), milli-°C normalization + a 1..150 °C sanity
  clamp. Danger bands prefer the kernel's declared `passive`/`critical` trip points.
- **VRAM** — Adreno KGSL (bytes mapped/allocated) and amdgpu-style `drm/card0` (`mem_info_vram_used`) in
  pure Java. Mali/PowerVR expose no byte counter in sysfs → they read `null` today and the row hides.
  A vendor-agnostic `VK_EXT_memory_budget` fallback is a documented **TODO(native)** (needs an NDK rebuild).
- **Battery** — `BatteryManager` for %, current, charge-counter, temperature; power is the current×voltage
  magnitude (the `current_now` sign convention is OEM-dependent, so charge *direction* comes from
  `EXTRA_PLUGGED`). When the framework reports no charge state, `/sys/class/power_supply/*` is checked
  instead.

Reads are all standard app-sandbox reads — **no runtime permission and no root required**. Nodes a device
doesn't expose simply return `null` and that row hides itself.

## Install

FusionHUD ships as a Gradle **`:fusionhud` library module** (an `.aar`). Add the module to your build
(or publish the AAR), then depend on it:

```gradle
dependencies {
    implementation project(':fusionhud')
    // transitively pulls kotlinx-coroutines-android + androidx.appcompat/core-ktx
}
```

> **Namespace note:** the library module's `namespace` is `com.winlator.star` (not `.hud`) purely for
> package consistency — every shipped file declares a `com.winlator.star.*` package, so matching the
> namespace keeps the HUD **byte-identical to upstream Bannerlator** and lets the owner sync fixes with a
> plain file copy. (There are no resources in this module anymore, so there's no `R`-resolution constraint.)

Requires: `compileSdk 34`, `minSdk 26`, AGP 8.8.0, Kotlin 2.0.21, Java 17. Build everything standalone with:

```
./gradlew :fusionhud:assembleRelease :demo:assembleDebug
```

## Integration guide

```kotlin
// 1. Add the overlay on top of your game surface (a plain View; add it to your overlay container).
val hud = FusionHudView(context)
gameOverlayContainer.addView(hud)

// 2. Give it the single authoritative FPS source and tick it once per PRESENTED frame.
val fpsCounter = FpsCounter()
hud.setFpsCounter(fpsCounter)
// From your render/present thread (e.g. the X-server epoll thread, or a Choreographer callback):
fpsCounter.tick()            // counter math only, thread-safe, no view access

// 3. Configure it with a KeyValueSet config string (what to show, size, scale, lock, temp units…).
hud.applyConfig(Container.DEFAULT_FPS_COUNTER_CONFIG)   // or your own "hudSize=pill,showGPU=1,..."

// 4. Feed the descriptive labels your emulator already knows.
hud.setEngineLabel("DXVK 2.4")
hud.setGpuModel("Adreno 750")
hud.setWineVersion("Proton 10.0-4")
hud.setGraphicsWrapper("GameNative")

// 5. Set your brand accent colour (packed ARGB). The HUD reads this.
AppThemeState.setCurrentAccentArgb(0xFF00E5FF.toInt())

// 6. Wire the interaction listeners (tap cycles size; drag moves; long-press toggles lock).
hud.setOnSizeCycledListener { token -> saveHudSize(token) }
hud.setOnMovedListener { x, y -> saveHudPosition(x, y) }
hud.setOnLockChangedListener { locked -> saveHudLocked(locked) }

// 7. Optional readouts (all off by default; set them only if your app knows the value).
hud.setPresentedFps(shownFps)            // frames reaching the screen; the FPS reads "60→120" when it differs
                                         // from the game's rate by more than 10 %; 0 = off
hud.setDisplayServer("Wayland")         // or "X11"; null / "" = off
hud.setHdrState(FusionHdr.ON)            // FusionHdr.NONE (default) draws no HDR line
hud.setGpuSpoofName("AMD Radeon RX 6800") // the name games are told; marked as such on the GPU row
```

`FusionHudView` **self-refreshes** — a coroutine on the main dispatcher, started in `onAttachedToWindow`
and cancelled in `onDetachedFromWindow`, calls `HudMetrics.snapshot()` about once a second. You do **not**
poll it; you only tick the `FpsCounter` per presented frame. If you have no `FpsCounter`, `FusionHudView`
also accepts a `(context, fpsProvider: () -> Float)` constructor.

If you don't run a native GPU probe, call `GPUInformation.setRenderer("<renderer>")` (and optionally
`GPUInformation.setVulkanVersion("<ver>")`) once so the labels/diagnostics show real values; otherwise
FusionHUD falls back to a throwaway-EGL `GL_RENDERER` probe.

### Diagnostics export

```kotlin
// Standalone default: writes to the app-specific external dir (no runtime permission), no share sheet.
exportHudDiagnostics(context)

// With sharing (host app supplies a FileProvider): writes to your dir + opens an ACTION_SEND chooser.
exportHudDiagnostics(context, myDownloadsDir, "${applicationId}.tileprovider")
```

`exportHudDiagnostics(context, targetDir = context.getExternalFilesDir(null), fileProviderAuthority = null)`
runs `HudMetrics.buildDiagnosticsReport` off the main thread, writes the report, runs the MediaScanner and
toasts the path; the share sheet is only built when `fileProviderAuthority != null`.

See the **`:demo`** module (`DemoActivity`) for a complete, runnable example — a fake animated "game" with
the HUD overlaid, FPS ticked via `Choreographer`, and buttons to cycle size / accent / lock and export
diagnostics. A second row of buttons turns on the optional readouts: frame generation (×2, ×3, or frames
lost), the display server (X11 / Wayland), each HDR state, and a spoofed GPU name.

## Credits / Required Attribution

FusionHUD is © **The412Banner** and licensed under **GPL-3.0** with an **additional GPL-3.0 §7(b)
attribution requirement**. Any use, fork, or distribution **must credit "The412Banner"
(https://github.com/The412Banner) in your project documentation AND in your app's in-app credits/about
screen**, with a link to **https://github.com/The412Banner/FusionHUD**.

**Please read [`ATTRIBUTION.md`](ATTRIBUTION.md) — the attribution is mandatory, not optional.** The
per-file copyright headers must also be preserved.
