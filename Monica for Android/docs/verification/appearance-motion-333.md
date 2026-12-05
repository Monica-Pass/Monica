# Appearance transitions · Android 1.0.333

The main window interpolates the Material palette over 360 ms at normal animation speed. A new selection starts from the currently displayed frame. The first composition, reduced motion, and separate credential windows take their target palette directly. During an inversion, foregrounds whose contrast falls below 4.5:1 against their paired fill can switch to black or white. The final colors are the original palette, including the black OLED canvas and its separate card surfaces.

Palette navigation uses opposite forward/back transitions and follows layout direction. Ordinary dock switches animate only the incoming page; they keep its saved state and remove the previous page immediately. The authenticator/passkey pair retains its existing directional transition when motion is enabled.

Reference: [ImageToolbox theme](https://github.com/T8RIN/ImageToolbox/blob/64c6dd7c0534032a91dbaff596735fda399ba557/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/theme/Theme.kt) and [navigation](https://github.com/T8RIN/ImageToolbox/blob/64c6dd7c0534032a91dbaff596735fda399ba557/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/utils/animation/Animations.kt). No new animation dependency.

On MuMu Android 15 / API 35 (x86_64 Debug), three appearance motion tests and two OLED list tests passed. These check a rendered palette frame, interruption, reduced motion, composition identity, contrast throughout a light-to-OLED change, exact final black and card fills, single-page dock composition, and restored tab state. Thirteen related JVM checks passed. A stale source guard was updated to check the current compact passkey detail branch after it failed on the previous variable name; the passkey handler did not change.

On the final ordinary build, two runs initially lost the Compose test hierarchy (one and two of five cases). WindowManager showed the generic instrumentation activity relaunching across landscape/portrait changes when switching from the emulator launcher. Holding the emulator in portrait for the suite allowed the same APKs to pass all five; its previous rotation policy was restored. No assertions were relaxed.

The actual settings page selected Ocean Blue and Sunset Orange. A recording of a manual light-to-dark switch contained 40 decoded frames, with intermediate screen-wide interior brightness values between 244 and 29 (8-bit; includes the settings sheet). With System Default selected, changing Android night mode away and back kept the same app process, activity instance, palette page and selected row. The setting was restored.

A further check recorded a fixed strip of empty palette background with the system animation scale set to 1x. On the final build it went from 244 to 0 with 10 distinct intermediate levels more than six counts from either endpoint. The largest brightness gap between the unobstructed toolbar and page samples fell from 132 to 2 after removing Material’s second toolbar color tween on the two palette pages. No touch ripple crossed either sample. The original system night mode and animation scale were restored.

Verified with synthetic settings on an emulator, not physical-device frame pacing or every OEM configuration. No database or credential-transfer changes.
