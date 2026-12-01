# Password list selection layout · 1.0.333

In the reported recording, two card faces shrank from 116 to 92 px and 155 to 137 px when selecting. They returned to their original heights on exit. The merged-project renderer replaced its normal card with a more compact one; the collapsed stack, independent card and project also used different trailing action geometry.

Both modes now measure the same card content. The selection control shares a logical end slot with the browse action. This also keeps partial-project highlighting separate from the whole-project checkbox. Standalone content resizes over 180 ms when display fields change, respecting reduced motion. The motion reference was ImageToolbox's [selection list](https://github.com/T8RIN/ImageToolbox/blob/64c6dd7c0534032a91dbaff596735fda399ba557/feature/main/src/main/java/com/t8rin/imagetoolbox/feature/main/presentation/components/ScreenPreferenceSelection.kt) and [content-size modifier](https://github.com/T8RIN/ImageToolbox/blob/64c6dd7c0534032a91dbaff596735fda399ba557/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/widget/modifier/AnimateContentSizeNoClip.kt).

Verified on MuMu, Android 15 (API 35), x86_64 Debug, with synthetic local records:

- The previous ordinary app fails the new geometry check on a mode change. With the fix, the three layout tests pass: long press and swipe selection, intermediate and settled bounds, common checkbox column, large right-to-left text, and real field changes with motion on/off. The 11 existing project/selection/preview regression tests pass.
- On the actual password page, a right swipe on a project entered multi-select and Back returned to browse. Measured heights for the collapsed stack, independent entry and project: **126, 180, 180 px** in each state. Their checkbox center X coordinates were **986, 986, 986 px**.
- Independent sampling of the three painted checkbox glyphs in the selection screenshot put their horizontal centers at 985.5, 985.5, 985.5 px. The full row bounds (including position) matched across browse, selection and exit.
- An earlier iteration still missed vertical center by 1.5 physical pixels with large RTL text. The fixed slot now owns the checkbox action and centers the passive Material glyph. The final test keeps the same alignment tolerance.
- No real accounts or user vaults were used. These checks cover layout and interactions; they do not measure frame timing on physical devices.
