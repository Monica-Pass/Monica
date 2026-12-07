# Password detail design review — 2026-12-08

Review-only native Compose implementations authored by Claude Code with `--model default`: 星匣 / Atelier Capsule, 棱镜 / Prism Deck, 折页 / Folio Sheet, and 密匣 / Obsidian Vault. Codex prepared the independent build harness, corrected literal dollar escaping in synthetic passwords, and verified the running previews. The user will choose a direction before production integration.

## Isolation

- This is a standalone Gradle root under `tools/password-detail-preview`; the production Android settings, source, navigation, resources, authentication, storage and synchronization were not changed.
- The package is `design.monica.details.preview20261208`, independent of both Monica editions. All content is fictional. Copy/connect/send/delete feedback and editor changes are local demonstrations. OTP, expiry, strength and provider metadata are fixtures; QR artwork is a non-scannable visual placeholder.
- No production version, release notes, tags, or APK distribution was created. The preview source is shared design material and is not duplicated into F-Droid.

## Verification

- Offline Debug build succeeded in 93.57 seconds using the existing JDK 17 / Gradle / Android SDK caches, Compose BOM 2026.09.00 and Material 3 1.5.0-rc01. Initial compilation failed on ten unescaped dollar signs in synthetic fixture strings; those were escaped without changing the displayed values. No clean build or cache deletion.
- MuMu API 35 / x86_64, existing instance at `127.0.0.1:16448`, user 0. Each of 4 directions × 8 scenarios × 2 themes launched in the foreground with a live application process: 64 captured configurations. Additional captures cover 1.5× multi-account typography, 1.5× RTL login layout, and scrolled KeePass content for all four directions. All eight contact sheets, the two side-by-side comparisons, large-font sheet and bottom-content sheet were visually inspected.
- All four directions passed real ADB taps for password reveal/remask, opening/dismissing more and edit sheets, and switching to the tenant-admin account with both the expected username and OTP displayed. The scrollable review chooser contains all four designs. These are preview interaction checks, not production authentication or provider tests.
- Initial automation assumed identical reveal labels, assumed the edit FAB was present in the MuMu accessibility XML, and expected below-fold OTP / chooser content in the first viewport. The original observations are retained. Selectors were aligned with actual labels, the visible Folio FAB was tapped at a screenshot-verified coordinate, and offscreen content was scrolled into view. Assertions on secret visibility, selected username, OTP and sheet content were retained; application code and APK did not change during these checks.
- MuMu's `uiautomator dump` sometimes exited 139 after writing its XML. Each dump removes the preceding file first; the resulting fresh XML was parsed and required to contain the preview package. This tool-process issue is recorded separately, not counted as an application crash or a fully clean initial automation run.
- The local screenshot gallery was opened in the browser; dark theme and scenario switching changed all four image links correctly, then the gallery was returned to the light login comparison.
- Preview package uninstalled after verification. Device user list, resolution, density, system font scale, rotation and input method were compared to the initial baseline and are unchanged. MuMu remains running.

## Limits and retained evidence

These are exploratory design candidates, not approved production UI. Some compact labels truncate at 1.5× font size; long values wrap and content remains scrollable. No real accounts, cloud providers, physical devices, production security integration, release/R8 build, or full accessibility certification were exercised.

Screenshots remain local under `D:/MonicaEvidence/20261208-password-detail-design/screenshots`; they are not committed. `index.html` in the same evidence folder is a standalone gallery with light/dark, eight scenarios, large text, lower content and sheet comparisons. The local preview server is bound to loopback only. Build logs, CC invocation/results, source hashes, screenshot manifest, interaction receipts and restored-device baseline are in the matching `.codex-tasks/20261208-password-detail-design` directory.

Verified APK SHA256: `e24daa8aea3175e3f1bf09eb73fc23c2b081012dff40699d614831d1ee3f2f82`. One current review APK remains in its original build output; no duplicate delivery package or mapping was created.
