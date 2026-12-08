# Session functional review — 1.0.334

Reviewed the resumed session's non-design changes against current source, prior raw instrumentation status, failing controls and fresh device runs. Accepted Claude designs and the restored original password-detail page were preserved. Both editions remain unreleased.

## Findings fixed in both editions

- Partially annotated card forms lost recognized companion fields because repeated-field grouping ran before final role resolution. Group resolved card fields after classification, retaining holder, expiry and security code while excluding unrelated address/password fields.
- Identity fields under hidden ancestors were still marked visible, and explicit `NO_EXCLUDE_DESCENDANTS` / `YES_EXCLUDE_DESCENDANTS` were not propagated. Visibility and exclusion now follow ancestors. The user's existing respect-autofill-off preference remains authoritative; hidden credential preservation for save flows remains in place.
- Ordinary TOTP URIs whose issuer contained `yandex` were still reinterpreted as Yandex OTP. Removed that remaining name heuristic in the Android parser and JVM fallback. Saved types and explicit `yaotp`, HOTP and Steam encoder markers remain supported. This completes the same class of issue as [#199](https://github.com/Monica-Pass/Monica/issues/199), without guessing the original algorithm of already-converted records.
- Gboard at 1.5 font scale could hide the entire account/password subtitle behind a common project title. Inline suggestions now put distinguishing information first, password numbers precede the account, and accessibility descriptions contain both labels. The real grouped selection test verifies the second account's second password and its own OTP, rather than merely opening the picker.

The changes do not broaden heuristic single-field admission, bypass authentication/origin checks, or alter cryptography, vault formats or database schemas. Identity enhancement stays opt-in/off by default and requires explicit semantics, focus and visibility.

## Stronger verification

The previous website assertion accepted two changed fields and only validated fields that changed. It could miss incomplete filling. The new assertions check every supported, eligible field against its expected value; absent select options must stay unchanged. The Luke year selector has no 2030 option, so that synthetic card year is deliberately not selected.

Both editions passed all 16 remote/local scenarios through Android Autofill in a separate WebView fixture process: twelve [Luke demo](https://luke-chang.github.io/autofill-demo/) forms, card and address flows on [AI Autofill](https://www.ai-autofill.com/form-test), readonly/disabled negatives, and a newly added partially annotated mixed-card form. JavaScript only inspected/located elements; it did not assign values or submit data. Synthetic data only. The name conversion utility was inventoried previously but is not counted as a fill scenario.

Final JVM tests: **704 ordinary / 706 F-Droid**, zero failures, errors or skips. These cover the autofill suite, API 29/34 metadata replay, OTP, authenticated Bitwarden ciphers, browser trust/USB, WebDAV paths, URL-rule compatibility and local labels. Final Debug app and instrumentation builds succeeded using existing D-drive incremental outputs. Exact builds, APK hashes and selected tests are in the adjacent results JSON.

Each edition obtained passes for **169 distinct device methods** across multiple runs, not one all-green batch:

| Area | Methods per edition |
| --- | ---: |
| Autofill opt-in, single fields, dynamic forms, native/web roles, grouping, saves, notifications/accessibility and denial | 56 |
| Website driver (16 scenarios) | 1 |
| Physical security-key functionality | 49 |
| Bitwarden document/integrity and unreadable-field preservation | 28 |
| OTP parser/editor/storage | 5 |
| Backup page actions/adaptive layouts | 22 |
| Local vault remarks and cross-process observation | 5 |
| Duplicate/conflicting URL rules in the real editor | 3 |

MuMu API 35/x86_64 was the primary device. Gboard was temporarily installed from the existing public AVD's APKs, without copying user data, for inline verification at 1.5 font scale. All data and package IDs were isolated. AVD API 32 cold inline attempts remain failed evidence, with system unsupported-inline replies and service timeouts; MuMu success does not resolve every cold/OEM timing issue. No PIN was added to an existing user; the public AVD could not create an isolated user, so device-PIN tests are not counted as passes.

## Issue/PR and remaining-task status

- [PR #200](https://github.com/Monica-Pass/Monica/pull/200): merged, functional source reviewed and 49 device methods per edition passed. Installed-signature binding/re-read, revocation, physical-key-only browser consent, request/lifecycle clearing, USB claim/release, protocol boundaries, target selection and screenshot preference remain intact. No physical USB/NFC key or real website registration was tested here.
- [PR #198](https://github.com/Monica-Pass/Monica/pull/198): merged; MAC/format/UTF-8 validation, authenticated-document preservation, unreadable fields and upload guards reviewed and regression-tested. Prior R8 upgrade/backup evidence was read, not rerun or relabeled as new evidence.
- [PR #197](https://github.com/Monica-Pass/Monica/pull/197): merged; encoded paths, IPv6/case-sensitive directories, configuration defaults and real backup-page behavior rechecked. F-Droid's HTTP opt-in remains distinct. No real cloud account was used.
- [#199](https://github.com/Monica-Pass/Monica/issues/199): existing Steam fix checked and Yandex URI-name gap fixed. GitHub issue was still open when inspected; no external comment or closure was performed.
- Local Bitwarden remarks and identical URL metadata: reviewed identity keys, retention and read/write behavior; real editor/selector and cross-process regressions passed.
- Bitwarden Type 7/COSE and sealed documents remain unsupported. The earlier feature request was not completed and is not included as a release fix.
- Google Authenticator's reported 31-item QR failure remains unresolved for that reporter. The parser has a 256-entry cap, not ten; a synthetic single payload containing 31 distinct entries passes completely. A multi-QR batch is explicitly rejected to avoid partial imports. This does not establish what the reporter's actual QR contains or blame the user.
- The requested separate Claude redesign of Autofill Settings was not completed; it is not claimed here. Password-detail restoration and accepted designs are preserved.

## Failed controls and limitations

Before fixes, three autofill metadata regressions failed on both API 29 and 34, and the new Yandex issuer cases failed. The first card-scoping fix also split a heuristic work-phone alias from the explicit address group: the strengthened website check caught missing given-name data (15/16). The implementation was narrowed to resolved card roles, a regression was added, and both editions then passed 16/16.

Ordinary core/save batches initially passed 24/25 and 7/8. The failures were after grouped-dropdown selection and after tapping the web-registration SaveUI. Later targeted calls passed; the unproven timing cause is not claimed fixed. The grouped selector now activates a clickable ancestor and recognizes system-rendered inline content geometrically inside the IME, rather than requiring a non-null embedded node window. It still checks account/password labels, resulting field values and OTP.

The first ordinary backup batch was 65/66 overall: its wide-layout test ran in a phone-width viewport. Running that method alone then exposed a missing test setup: secure storage had not been prepared. The fixture now explicitly waits for `SecureStorageStartup`; both editions passed the wide case at an actual 1920x1080/160dpi viewport, including resize/typed-value retention. Production readiness gates were not weakened. One attempted FD launch overlapped APK replacement; the host rejected its hash before installation, so it is not a test pass.

Initial Gboard runs also encountered cold AVD delays, missing inline requests, first-run keyboard prompts and collapsed hardware-keyboard UI. Their logs remain. After initializing the temporary MuMu Gboard through its actual UI, both editions passed real inline selection. A screenshot then revealed trailing number truncation, prompting the final number-first presentation. Both final screenshots were inspected at 1.5 font scale: Password 1/2 is visible at the start of the candidates, while long account labels remain subject to IME ellipsis. Both editions then passed the final inline, dropdown and manual selection methods. A successful selection alone was not treated as visual proof.

ARIA-only readonly remains provider-dependent: the tested WebView omits effective protection for that fixture, while real HTML readonly/disabled targets are protected. Unlabeled or misleading fields cannot be guaranteed. No physical/OEM, full Chrome, real vault/server, new R8, or exhaustive hostile-form claim is made. Earlier raw status counts (56 ordinary / 55 FD) were independently checked; assumption skips were excluded.

Two final manual-selector invocations used a mistyped method name and ran zero tests. They are excluded from all pass counts; the host runner now rejects zero-test results, and the correctly named method subsequently passed on both final APKs.

## Delivery and storage

Bilingual 334 release notes and applicable F-Droid code-42 notes retain clickable #197/#198/#199/#200 references and describe actual behavior. F-Droid metadata and six script checks passed. Only this review's files are committed; unrelated changes remain untouched. No release/tag or APK delivery is included.

Original device users, autofill/accessibility/IME/display settings and data are restored. Only task-owned app/test packages and temporary MuMu Firefox/Gboard are removed; both emulators remain running. Temporary keyboard/browser APK copies totaling 265,721,325 bytes were reclaimed after hash verification. An initial restore check caught Android resetting accessibility_enabled during package removal; settings were restored again after removal and verified. One necessary current app/test set per edition remains on D, with hashes; recent sources, failures, build outputs and recovery evidence remain protected. Local task receipts are retained under `20261207-session-functional-review`.
