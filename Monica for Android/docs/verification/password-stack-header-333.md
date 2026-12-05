# Password stack header and toggle motion · 1.0.333 (unreleased)

User request: the disclosure button should turn once, shrink and move into the expanded header's corner; the title/count should move smoothly instead of showing overlapping collapsed and expanded labels. Applies to the shared automatic password/vault stack renderer. Database, encryption, authentication and persistence are outside this change.

Claude Code (configured default model) implemented the final header/toggle design in isolated UI source snippets after the user requested CC when the earlier transition remained unsatisfactory. No canvas or full checkout copy was used. Codex reviewed operation callbacks, integrated both editions and owns validation. Authorship receipt and original snippets remain local.

The preceding shared/local animation flag correction is separately committed in ordinary 81cb5af94b6893cfc15eaf6f0657f411dadf92b2 and F-Droid 5a887ae1039d787d8e2fa14ad9ac8379e7fac9fb. That fix is retained.

## Direct reference review

Read upstream ImageToolbox at commit `915ed856631967c4eca4a56d3a271ddaa982c054`, including the video's actual homepage path:

- [ScreenPreferenceSelection](https://github.com/T8RIN/ImageToolbox/blob/915ed856631967c4eca4a56d3a271ddaa982c054/feature/main/src/main/java/com/t8rin/imagetoolbox/feature/main/presentation/components/ScreenPreferenceSelection.kt): keyed tool rows and local icon slide/scale/fade.
- [PreferenceItemOverload](https://github.com/T8RIN/ImageToolbox/blob/915ed856631967c4eca4a56d3a271ddaa982c054/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/widget/preferences/PreferenceItemOverload.kt): title/subtitle content changes inside a retained container.
- [EnhancedNavigationBarItem](https://github.com/T8RIN/ImageToolbox/blob/915ed856631967c4eca4a56d3a271ddaa982c054/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/widget/enhanced/EnhancedNavigationBarItem.kt): separate spatial/effect progress and layout positioning.
- [ExpandableItem](https://github.com/T8RIN/ImageToolbox/blob/915ed856631967c4eca4a56d3a271ddaa982c054/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/widget/other/ExpandableItem.kt): persistent header and separately revealed body.

Also inspected the user video's representative and dense category-transition frames. The video shows homepage category changes, not a stack widget. No third-party code or dependency is copied; reference source and private video frames stay local, outside committed documents.

One persistent header moves its count icon from the compact badge to the expanded count row. The collapsed title/website and count finish fading before the expanded count begins, preventing text overlap. The same 48 dp disclosure hit target translates and shrinks visually, performs a full turn and morphs its chevron down/up; RTL mirrors its direction. Spatial bounds use a critically damped spring, while the turn has a separate expressive spring. Both follow the actual local expansion preference and reverse from their live state.

Header measurement accounts for both endpoint layouts. A single parent layout reveals the body height from the same progress; nested cards receive stable measurement constraints. The expanded body exists only while expanded or actively collapsing, with outgoing semantics cleared and final disposal. Host removal disposes everything immediately. Codex retained normal alpha compositing for overlapping nested card surfaces after rejecting the CC draft's body-level ModulateAlpha; background stack layers keep their existing strategy.

Reviewed the 24 original operation callback bodies and the equivalent moved header/selection delegates. Six shared source/test paths are identical across editions. Existing manual stacks retain their interface and receive the matching spring/fade-through helper.

- main: initial integrated app/test build 233.4 s, final test-only rebuild 73.2 s; 7 JVM and 25 device tests passed. Device runner 83.567 s.
- fd: initial integrated app/test build 300.2 s, final test-only rebuild 63.7 s; 7 JVM and 25 device tests passed. Device runner 80.98 s.

The button-only draft was not accepted: 3/5 tests passed, with selection/clock settling and reverse-click failures. Its raw output and screenshots are retained. Before final validation, the test waits for the previous UI event to settle before freezing its clock and asserts the reverse tap actually increments its callback count. No intermediate-position, final-position, touch, or removal assertion was removed. Final CC header results supersede this draft; exact final batch outcomes are listed above.

The first integrated CC-header main batch passed 24/25. The failing title assertion queried the unmerged internal semantics tree, which exposes descendants under clearAndSetSemantics. It was corrected to query the merged accessibility tree with the same exact single-title assertion; icon geometry still queries the unmerged tree. The unchanged app was then validated with the corrected test package. The original failure remains in the committed text evidence.

The 25 device methods cover continuous button/counter placement, one toggle target, live reverse taps, immediate reduced motion and toggling that preference, RTL with 1.5x text and 48 dp targets, title semantics, host removal, automatic/manual/overview stacks, selection geometry, project-card operations and independent refresh-request release. Local intermediate screenshots were inspected for text/arrow overlap and nested-surface artifacts.

Verification used synthetic Debug components on the already-running public API32/x86_64 AVD with the same provider values as MainActivity. MuMu's same-session system_server/ActivityScenario failures remain unresolved, as documented in password-stack-motion-333.md; existing instances were preserved. No full authenticated MainActivity, physical-device/OEM/R8, actual high-refresh display or FPS speedup claim.

F-Droid metadata and six script tests passed; the first zh-CN entry exceeded the 500-character cap including its newline and was shortened. Both root release notes and the local legacy F-Droid documentation entrance are synchronized. No screenshots, video frames or upstream source are committed.

Restored the original current user, display and animator settings; removed only dedicated test packages and preserved all existing users/apps. Both emulators remain running. Reclaimed 216,295,124 bytes of verified superseded previous-task APKs. Current APKs and all protected logs/source/build/recovery evidence remain local. No tag, Release or APK delivery.
