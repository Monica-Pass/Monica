# Settings search result transitions

Settings now uses one keyed lazy list while the query changes. Rows that still match move to their new positions, additions fade in, and removals fade out after their interactive nodes are gone. The same list fades between matches and the empty hint. The search result panel enters and leaves separately when the query becomes nonblank or is cleared; it does not replay that transition for subsequent keystrokes. A departing panel cannot be selected. Reduced motion uses the latest result layout immediately.

The reference was [Image Toolbox’s keyed tool list and interface transitions](https://github.com/T8RIN/ImageToolbox/blob/6f2f2d6039fe6e22846b14939c0463c8c1890505/feature/main/src/main/java/com/t8rin/imagetoolbox/feature/main/presentation/components/ScreenPreferenceSelection.kt#L204-L287). Monica uses its own Compose list and collection of motion specs. Its matching, ordering, grouping, destination checks, and keyboard positioning are unchanged.

The old production component jumped from 276 px to 147 px in the first sampled update on MuMu API 35. The other two baseline checks passed. Both editions passed four focused component tests: a retained node at a real intermediate position, instant placement with reduced motion, rapid changes through the empty state, and panel entry and reversal with inactive outgoing controls. The ordinary edition also passed a separate capture of 25 intermediate and resting frames on the existing public API 32/x86_64 emulator while MuMu was in use. The F-Droid edition ran on MuMu API 35/x86_64 once it was available.

The test host provides synthetic settings and a fixed viewport. The updated full Settings activity, a release build, and a physical device were not tested.
