# Recent & frequent — 1.0.333 (unreleased)

## Statistics audit

Opening a password through the main-screen handler records one open request while quick access is enabled. It is not a successful-decryption or dwell-time metric. DataStore edits serialize increments; UI recomposition does not increment counts. Recent sorts by last-open time, then ID. Frequent requires two opens and sorts by count, recency and ID. Equal titles are independent entries, not merged. The existing retention remains 400 most recently opened IDs, with up to 80 displayed per mode; this is not permanent lifetime analytics.

Native KeePass UI IDs are stable positive SHA-derived IDs (at least 0x4000000000000000), so positive-ID filtering does not exclude them. The repository supplies active entries, removes archived/deleted rows and keeps its existing native-owner precedence and MDBX availability filtering. No source, credential, decryption, lock or vault-write behavior changed.

Counter increments now saturate at Int.MAX_VALUE instead of overflowing and disappearing on decode. The main-screen callback catches usage-write IOExceptions so optional history persistence cannot fail navigation. The existing preference file, key and serialized record format remain compatible. An internal DataStore constructor enables real persistence tests; the public context constructor continues to use the application singleton store.

## Interface

Connected Material 3 Expressive toggle buttons and a Sunny header glyph replace the outlined segments. Rows use 24dp outer and 6dp inner corners with 3dp spacing. Account text gets the full content width; counts and localized dates wrap below it. Empty identity placeholders are omitted. Date formatting observes the current app locale.

A single bounded LazyColumn scrolls the header, controls and rows, including lists of six or fewer entries. Stable entry keys, separate mode scroll states, icon sources and the top-edge drag handoff guard remain. Mode switches immediately replace outgoing rows; a per-presentation tap guard prevents repeated navigation. One height transition respects reduced motion and the system animator duration scale. Existing translations are reused.

The editable local M3E sketch and device images remain in ignored design directories. Canvas preview used local fallback fonts because remote font loading stalled; Android PixelCopy images provide the visual evidence.

## Verification

- main: final Debug app/test build 120.450s; 7/7 JVM tests; 8/8 device methods at system font scale 1.0 (118.333s), followed by 2/2 targeted repeats at system font scale 2.0 (64.280s). Eight unique device methods, ten final invocations.
- fd: final Debug app/test build 110.922s; 7/7 JVM tests; 8/8 device methods at system font scale 1.0 (117.351s), followed by 2/2 targeted repeats at system font scale 2.0 (41.852s). Eight unique device methods, ten final invocations.

Three device methods exercise legacy JSON with unknown fields, positive native IDs, 24 concurrent opens, disk-store reopen, saturation, invalid IDs, and bounded retention without resetting surviving counts. Five Compose methods exercise live updates and ranking, immediate mode replacement with reduced motion, exactly-once tap dispatch, hidden-content removal, Back without opening, six-item scrolling and final-item click, dark/light/Amoled, RTL and empty-state visibility. Unit tests cover sorting, filtering, limits, same-title/native-ID separation, account identity and drag handoff.

Initial builds and the first ordinary 8-test batch passed. Final builds add content-height motion and use PixelCopy to wait for a drawn surface; the initial raw dark-recent screenshot captured an opening frame and is excluded from visual acceptance. Original logs and build receipts remain local. Initial outer LocalDensity overrides alone were insufficient to prove modal text scaling; final runs set actual system font_scale to 1.0/2.0 and restore the pre-existing 1.5 setting.

The first F-Droid 2.0 batch passed its Amoled method but was terminated by a system ANR during the second method. ApplicationExitInfo identifies an ANR for SystemJobService. The process log shows extreme cold class verification (ComposedModifierKt.composed took 12.971s), main-thread stalls and a delayed WorkManager callback; no Java crash stack was recorded. The DropBox ANR excerpt shows a runnable main thread attaching the Material sheet scrim semantics. Raw failure/process/exit logs and this excerpt are retained. The same isolated app and test APKs were then precompiled using Android's `cmd package compile -m speed -f`; production code, APK bytes, test assertions and timeouts were unchanged. The complete two-method large-font batch was rerun after this explicit preparation. This does not establish or repair general cold-start performance, and the initial large-font batch is not reported as passing.

Existing MuMu instances were already stopped at inspection; launch of instance 0 failed with `-503 mainnx connect failed`. The already-running public API32/x86_64 AVD was reused. Isolated package IDs were confirmed absent for every original user before installation; exact installed APK hashes match the build receipts. Tests use synthetic metadata and no real credentials or vaults. This is Compose-component/real-preference testing, not full authenticated navigation, physical-device/OEM, TalkBack traversal, native-vault round-trip or R8 certification. No new vault schema or cryptographic changes were made.

F-Droid metadata and all six release-validator tests pass. Both editions remain unreleased 1.0.333 (ordinary code12 / F-Droid41); no tag, release or APK delivery. Original users, emulator disks and settings are retained; the emulator remains running. Only this task's isolated packages are removed after testing.

## Tested package hashes

- main / Monica-Android-x86_64-1.0.333-26120112-99.APK: `4fdeb680929e7b9aeeac26a2596daed4fe154eee39694a058c5c9ea1e117e11f`
- main / app-debug-androidTest.apk: `4b8319b262cf07f5d0f8059120562debf754a8a6105b42e7aaf00e36e8233495`
- fd / Monica-Android-x86_64-1.0.333.apk: `99bb6cce7d870d6c701c30d0df0450f83738c86dc60f93e824809f12a35fc29e`
- fd / app-debug-androidTest.apk: `ab36f7e6b617b207a98aa39733e327a51777b564a8eecfd14e0c32035809e73a`

A further ordinary-build run passed the six-item scroll/click method at 720x1440 pixels / 320 dpi (360dp width), system font scale 2.0, using the same APK after precompilation. The original 1080x2100 override and 1.5 font scale were restored. This adds one invocation, not a new distinct method. Only the four large-font-specific images belong to the 2.0 batch; other cached image names were not treated as new 2.0 evidence.
