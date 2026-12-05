# Common account and entry generator expressive UI — 1.0.333

The account template page, template/address editors and all entry generator modes were redesigned in Compose by Claude Code using the configured default model. The user explicitly removed the Canvas prerequisite: earlier local sketches are superseded and were not used as acceptance constraints. Codex reviewed behavior, maintained tests, synchronized F-Droid and performed validation.

Password modes are directly selectable. Character selection and each character class's minimum count share compact groups. Decorative card outlines are replaced by tonal fills. M3E shaped badges, press morphs and spring feedback accompany the existing generate/use flow. The account page retains editable template rows, filters, address actions and delete confirmation.

## Data and behavior

- No database/schema, migration, encryption or preference-format changes. CommonAccountPreferences, PasswordDatabase, GeneratorPreferences and AddEditPasswordScreen retain their original hashes.
- Generation effect, validity checks and the apply gate match the baseline after whitespace/trailing-comma normalization; this is a bounded source comparison, supplemented by device checks rather than a proof of all behavior.
- Background generation and drag deferral remain. Applying invalid/stale generated values is still blocked. Character minimums survive disable/re-enable and still contribute only when their class is enabled.
- Email candidates may be matched after trimming; choosing an email source updates the existing input. Saved suggestions continue to apply their full original value.
- Four shared source/test files are identical across the two editions. Existing translations are reused. Version remains unreleased 1.0.333, ordinary code12 / F-Droid41.

## Verification

| Edition | Locale | JVM | MuMu device | Runner | Final incremental build |
| --- | --- | --- | --- | --- | --- |
| Ordinary | English | 18/18 | 23/23 | 34.311s | 97.163s |
| F-Droid | Simplified Chinese | 18/18 | 23/23 | 32.652s | 76.751s |

Both app and instrumentation APKs were packaged with the final source; installed hashes match the build receipts. The four relevant JVM suites cover generator preferences/history/frequent values and interface scale.

Device coverage includes all five modes, refresh/use, invalid character selection and email, slider drag deferral, result autofit, fixed suggestion heights, Back without apply, all four minimum-count rules and excessive-total rejection. Motion checks observe an intermediate spring frame, settle, initial disabled motion and disabling motion during refresh. Account checks exercise actual encrypted preferences for create/edit/cancel/delete, address save/cancel/remove, empty states, RTL, long content and accessible controls. Separate encrypted-preference reuse and unreadable-migration checks also pass.

Native screenshots were inspected for ordinary/large text, dark/light themes, RTL and Chinese/English. Generator tests use 200% font, up to 130% interface scale; account tests use 150% font with 130% scale. Images and abandoned sketches remain ignored local artifacts. They are not committed or linked as missing GitHub images.

## Iterations and limits

The first implementation passed 18 JVM and 21 device checks per edition (ordinary runner27.024s; F-Droid23.500s), but visual review found large-font clipping inside character badges. User review also requested compact combined selection/count controls and removal of decorative outlines. These are recorded as revisions, not as proof that the first visual design was accepted. Failed/aborted Claude provider calls and source snapshots remain local; a missing final Claude response was not represented as successful completion.

The first merged-layout ordinary run passed 22/23 tests. A new badge assertion used TextLayoutResult.hasVisualOverflow; a focused diagnostic also failed (1 test, 2.860s) while recording all four badges. Each actual line was 78.5px wide inside an 80x56px text node, with all 3 characters consumed, no ellipsis and no exceeded lines; the retained paragraph measurement width was 121px. Native screenshots confirmed complete characters. Final tests inspect actual line left/right/top/bottom bounds, full character consumption and no ellipsis/exceeded lines, with one pixel for coordinate rounding. Production sources were not changed for this test correction. The final three-digit count uses the same line checks. Both failed runs and diagnostic sources remain local. Address/dialog captures add a 300ms platform transition settle before screenshots; behavior assertions and timeouts were not relaxed.

A subsequent final ordinary run was aborted after ten generator progress marks when MuMu system_server crashed natively in TaskUtils.shouldIgnoreDesktopHomeOcclusion (null dereference, SIGSEGV); the am instrumentation process then also crashed during shutdown. The runtime restarted automatically and returned to Owner. The existing owned test user was then reported as a managed profile and could not be switched to. Its data was retained until cleanup; a fresh owned secondary user was used for the final run of the same APKs, without changing production code, assertions or timeouts. The temporary fw.show_multiuserui override used during recovery was restored to its original empty value. Neither interrupted run nor progress marks count as a completed suite. Crash evidence is local, with no claim that this change fixes the emulator issue.

This is synthetic MuMu API35/x86_64 Debug validation. It does not establish physical-device/OEM, release/R8, live geocoder or measured FPS results. No user database or personal screenshot values were used as test data.

Both owned test users and the test packages were removed, original users and display settings restored, and MuMu left running. Final APKs remain only in the original evidence build location; no delivery copies, releases or tags were created. Recent source, diagnostics and logs are retained under the seven-day policy.
