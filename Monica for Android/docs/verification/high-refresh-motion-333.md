# Stack and interface-scale motion on high refresh displays

Wallet, password and shared expansion transitions request the highest advertised refresh rate at the current resolution for the duration of motion. Overlapping requests share a window preference. The final owner releases it. An existing window preference, a single 60 Hz mode, reduced motion or battery saver prevents a new request. Android selects the display mode.

A scale change publishes the target density once. During the transition the layout measures against the current visual viewport and scales the drawn layer. Settings cards follow this transition directly and resume their own height animations after it settles. The DPI dialog uses system density for its slider. Slider changes are persisted on release.

## Device checks

The existing MuMu API 35 instance advertised 60 Hz and 15 Hz. Its original 60 Hz limit was restored after a live 120 setting still exposed the same guest modes. Both editions used a second, existing API 32 AVD with a temporary 120 Hz launch override and host GPU rendering. Android reported a single 120.00001 Hz mode there. The display cannot demonstrate physical switching between 60 and 120 Hz. A separate window test covered overlapping requests, restoration, a prior preference and the single-rate fallback.

The frame test rendered a wallet selection header and six settings-style text rows. After warming each path it measured three toggles and three scale changes per edition with Android FrameMetrics. Intervals below use adjacent intended display timestamps. Total frame duration includes rendering work. Each sample covers the first 500 ms after the state change.

| Edition | Motion | Intervals | Median interval | P90 interval | Intervals under 10 ms | Median total frame duration |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| main | stack | 91 | 8.33 ms | 8.63 ms | 82 | 8.45 ms |
| main | dpi | 106 | 8.33 ms | 8.48 ms | 103 | 10.20 ms |
| fd | stack | 93 | 8.33 ms | 8.49 ms | 87 | 5.69 ms |
| fd | dpi | 108 | 8.33 ms | 8.37 ms | 105 | 10.79 ms |

Both editions passed 82 JVM tests, 47 MuMu device methods and two AVD device methods. Coverage included password projects and mixed groups, wallet drag/return/selection, DPI changes through text wrapping, interrupted scaling, reduced motion, RTL, large text, persistence and slider bounds. All tests used synthetic data.

The ordinary MuMu run initially failed seven geometry or gesture cases in landscape. The same APK passed all three affected test classes in portrait. F-Droid ran the portrait suite. The final frame samples were collected after both Gradle builds. Earlier samples under concurrent work had longer gaps. Even in the final samples some frames exceeded 8.33 ms. FrameMetrics describes app-window timing on the emulator. Physical presentation, vendor adaptive refresh and release-build performance were not measured.
