# Evidence for issue #21: Android 9 guest frame rate on the Redmi K70 Ultra

Collected 2026-12-27 on a Redmi K70 Ultra (`2407FRK8EC`, Dimensity 9300+, Mali-G720-Immortalis MC12,
Android 16 / HyperOS 3, 64-bit-only) with the APK built from the branch of PR #20
(`Renderer: ask for ANGLE on every guest on Mali, and translate Thumb CRC32 so Android 9 boots`):
all guests render with `rendering with the GPU (ANGLE)` on Vulkan, 1220x2712 @ 520 dpi,
`debug.hwui.renderer=opengl`.

## Files

### `dumpsys gfxinfo <package> framestats` (raw, as printed by the guest)

Each file has the `Graphics info` header (pid, Total frames rendered, Janky frames, percentiles,
Missed Vsync, Slow UI thread, Slow bitmap uploads, Slow issue draw commands, Frame deadline missed)
followed by the `---PROFILEDATA---` table: one row per frame with nanosecond timestamps for
`IntendedVsync, Vsync, ... DrawStart, SyncQueued, SyncStart, IssueDrawCommandsStart, SwapBuffers,
FrameCompleted, DequeueBufferDuration, QueueBufferDuration` (Android 11/13 add FrameTimeline and GPU
columns). Android 9/11 rows are 120 frames, the most recent kept by the framework; the open-drawer
runs are shorter (17/32/26 rows).

| File | Guest / app | What was done (all gestures injected through Nestbox's supervisor `input` channel, not the guest's `input` binary) |
|---|---|---|
| `a9_open_drawer_framestats.txt` | Android 9 `nbox-9-arm64`, Launcher3 | stats reset, then one upward swipe from the bottom of the home screen (610,2500 -> 610,500, 300 ms) to open the app drawer; 17 frames, 100% janky, median 81 ms |
| `a9_drawer_scroll_framestats.txt` | Android 9, Launcher3 (app drawer open) | 18 upward swipes inside the drawer (610,1900 -> 610,900, 400 ms each); 410 frames, 99.76% janky, median 57 ms; `fbinfo` during the run: 88 flips in 4 s = 22.0/s |
| `a9_home_scroll_framestats.txt` | Android 9, Launcher3 (home) | 20 horizontal swipes on the home screen (900,1500 -> 300,1500, 400 ms); 227 frames, median 48 ms; `fbinfo`: 118 flips in 4 s = 29.5/s |
| `a9_settings_scroll_framestats.txt` | Android 9, `com.android.settings` | opened Settings inside the guest, then 18 vertical swipes (610,1900 -> 610,800, 400 ms); 146 frames, 100% janky, median 65 ms; `fbinfo`: 104 flips in 4 s = 26.0/s |
| `a11_home_scroll_framestats.txt` | Android 11 `nbox-11-arm64`, Launcher3 (QuickstepLauncher) | same home swipes; 206 frames, 64.56% janky, median 18 ms; `fbinfo`: 148 flips in 4 s = 37.0/s |
| `a11_open_drawer_framestats.txt` | Android 11, Launcher3 | one upward swipe to open the drawer; 33 frames, median 18 ms, 90th 36 ms |
| `a11_drawer_scroll_framestats.txt` | Android 11, Launcher3 (drawer open) | same drawer swipes; 211 frames, median 18 ms; `fbinfo`: 155 flips in 4 s = 38.8/s |
| `a13_home_scroll_framestats.txt` | Android 13 `1236` (`nbox-13-arm64`), Launcher3 | same home swipes; 168 frames, 7.74% janky, median 25 ms; `fbinfo`: 147 flips in 4 s = 36.8/s |
| `a13_open_drawer_framestats.txt` | Android 13, Launcher3 | one upward swipe to open the drawer; 26 frames, 19.23% janky, median 31 ms |
| `a13_drawer_scroll_framestats.txt` | Android 13, Launcher3 (drawer open) | same drawer swipes; 230 frames, 5.65% janky, median 19 ms; `fbinfo`: 166 flips in 4 s = 41.5/s |

`fbinfo` is `libnb_run.so fbinfo containers/<id> 4`: page flips counted from the framebuffer trailer
during the 4 s it samples, while swipes are being injected. Idle FPS reads 0 (no new frames).

### Medians computed from the framestats above (ms)

| File | rows | SyncQueued -> SyncStart | IssueDrawCommandsStart -> SwapBuffers | SwapBuffers -> FrameCompleted | DrawStart -> FrameCompleted | FrameCompleted interval |
|---|---|---|---|---|---|---|
| a9_open_drawer | 17 | 35.12 | 28.99 | 9.39 | 76.19 | 40.35 |
| a9_drawer_scroll | 120 | 30.53 | 24.35 | 9.25 | 68.23 | 34.72 |
| a9_home_scroll | 120 | 28.71 | 23.41 | 7.48 | 61.52 | 32.58 |
| a9_settings_scroll | 120 | 37.90 | 32.21 | 7.81 | 75.93 | 40.12 |
| a11_open_drawer | 32 | 7.64 | 1.81 | 12.27 | 23.72 | 17.55 |
| a11_home_scroll | 120 | 11.88 | 2.59 | 12.17 | 29.34 | 17.23 |
| a11_drawer_scroll | 120 | 9.61 | 2.77 | 11.55 | 25.34 | 17.80 |
| a13_open_drawer | 26 | 14.62 | 0.62 | 17.31 | 35.72 | 18.53 |
| a13_home_scroll | 120 | 12.01 | 0.29 | 16.56 | 29.27 | 17.12 |
| a13_drawer_scroll | 120 | 8.17 | 0.57 | 15.66 | 25.68 | 17.15 |

The Android 9 slowness is in `IssueDrawCommandsStart -> SwapBuffers` (about 23-32 ms, against
0.3-2.8 ms on 11/13) and in the wait for the RenderThread (`SyncQueued -> SyncStart`, about
29-38 ms, against 8-15 ms). Swap -> FrameCompleted is actually shorter on Android 9.

### Logs and other dumps

- `host_logcat_a9.txt`, `host_logcat_a11.txt`, `host_logcat_a13.txt`: the host's `adb logcat -d -v time`
  around each run, **filtered to the renderer lines only** (tags `NestboxGL` and `Nestbox`: driver
  start-up, `starting guest ..., rendering with the GPU (ANGLE)`, GL connections attached, display
  surface, colour-buffer releases). Unrelated system logs and the other Nestbox tags (audio, sensors,
  clipboard) were left out before publishing.
- `a9_logcat_tail.txt`: last 1500 lines of the Android 9 guest's own logcat (`logcat -d -t 1500`),
  including `OpenGLRenderer` lines.
- `host_top_during_a9_home_scroll.txt`: host `top -b -n 2 -d 1 -o PID,%CPU,RES,NAME,ARGS` sampled
  while Android 9 was swiping its home screen; only the second sample block and only the
  Nestbox/renderer/SurfaceFlinger/system_server rows are kept (28 lines).
- `a9_logcat_tail.txt`: last 1500 lines of the Android 9 guest's own logcat (`logcat -d -t 1500`),
  including `OpenGLRenderer` lines.
- `host_top_during_a9_home_scroll.txt`: host `top -b -n 2 -d 1 -o PID,%CPU,RES,NAME,ARGS` sampled
  while Android 9 was swiping its home screen. `..._extract.txt` keeps only the interesting lines
  (the second sample block) of the same file.
- `a9_getprop.txt`, `a11_getprop.txt`, `a13_getprop.txt`: guest `getprop`.
- `a9_cpuinfo.txt`: guest `/proc/cpuinfo`.
- `a9_surfaceflinger.txt`, `a11_surfaceflinger.txt`, `a13_surfaceflinger.txt`: guest `dumpsys SurfaceFlinger`
  (GLES string, composition, layers).

## Not in this directory

- No renderer profiling or changed renderer code: this is only evidence for issue #21.
- Android 5.1 heap/ROM evidence belongs to issue #22 and is not included here.
