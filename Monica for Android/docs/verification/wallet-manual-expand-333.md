# Manual stack expansion in wallet selection

Long-pressing a stack selects its visible members and keeps its cover in place. Long-pressing an independent card also leaves stacks closed. The arrow expands or collapses the chosen stack for the current selection session. Checkbox state survives both transitions. When a search result becomes part of a collapsed stack, the list anchors its cover at the pressed row’s offset.

The transition fades between the full cover and the compact header while animating their height over 260 ms. Member rows use the lazy list’s fade and placement animations. The app’s reduced-motion setting skips both effects. The interaction takes its cue from [ImageToolbox’s ExpandableItem](https://github.com/T8RIN/ImageToolbox/blob/70b4980502779c1059088b751b6eb7a0e79f0c01/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/widget/other/ExpandableItem.kt).

## Verification

Both editions passed 75 wallet JVM tests. On MuMu API 35, x86_64, the actual wallet screen covered a long press, manual toggling with partial selection, moving and reopening the mixed list, and preservation of stack membership and cover. A controlled Compose clock measured intermediate header heights in both directions and the immediate change with reduced motion. Scroll tests covered a deep list, a partly visible stack and regrouped search results.

Ordinary passed 15 of 18 device methods in its first batch. One selection test reported a missing Compose hierarchy and two scroll tests timed out waiting for their initial fixture. Running the selection class separately still missed the hierarchy in one method. Each of the three affected methods passed individually on the same package. F-Droid passed 16 of 18 in its first batch and the two affected cover/large-font methods passed individually on the same package. All 18 distinct methods therefore have passing results per edition. These are emulator results. The initial ordinary instrumentation build also surfaced two test compilation errors, corrected before the accepted builds.

- main Debug app SHA-256 `9531319d5a612af6a8154e005db7c8cb708a9a5f3fd3b63e0420315826659559`
- main instrumentation SHA-256 `204f3f1a73846dfa5dbdbb0fccd0b010ea6d0d20e838921b552d9ffa98c15a4c`
- fd Debug app SHA-256 `c89e86c4fbf01fb31d7a4d4ea1d29306d57222fffadc17ded3a4ad924d02a020`
- fd instrumentation SHA-256 `7cf4db43f5d0d3202dfff8eb5767472b6f56698c18e482b11eb1e855473399a1`
