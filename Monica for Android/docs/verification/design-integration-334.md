# Android 1.0.334: production UI and motion

本次接入保留原版密码详情布局，更新了字段菜单、码图、设置搜索、建库页面、数据库卡片、Tiga 和跨库确认。普通版与 F-Droid 使用各自的真实页面和存储回调。下表仅记录本次专项验证。

The ordinary and F-Droid apps now use the selected Compose designs in their existing screens. The preview Activity, its sample catalog and sample records are not part of the application.

| Production interaction | Verification |
| --- | --- |
| Password details and TOTP | The original page layout remains. Long passwords expand, and hiding removes the plaintext on the first frame of the collapse. Password and TOTP rows share a compact, touch-anchored action menu with their own actions. Checked multiple accounts, vault lock and live code actions. |
| KeePass creation | Selecting local creation opens the rising form; Back removes the editable content immediately, including on reversal. Checked entry, return, lock, real create/open and error paths. |
| Database cards | KeePass and MDBX cards and their neighbours move together during expansion and reversal. A collapsing body cannot accept actions. Tested long-press reorder and persistence. |
| Settings | Inactive users see the Plus card; active users see Security Analysis. The ordinary detail-analysis setting remains searchable. The floating dock queries the real settings registry; it retains the previous page and scroll position. Checked paid entry points, narrow large text, return, a real keyboard and an intermediate expanded width under MainActivity's shared-transition safeguard. |
| Cross-vault copy and move | The pre-write prompt presents item titles and kinds of affected data. Keep, omit and cancel are separate decisions. The verified keep path supports password history on independent local passwords going to writable internal KeePass: it stores protected native history plus exact timestamps, then reopens and compares the destination before a move can retire its source. Unsupported combinations cannot select Keep. Copy retains the original. Checked backing out, locking, revisions, unchanged source bytes and restored history. |
| QR and Code 128 | The bottom edge stays anchored while paper height and format change. Checked a reversal before the first transition completed, unsupported Code 128 input, and inhibition of Save during format changes. An independent ZXing-C++ decoder read the original fixture bytes, including leading and trailing spaces, from both final application screenshots in each edition. |
| Creation options and Tiga | KeePass advanced encryption and MDBX unlock options expand using local springs. Tiga responds to drag, detent changes and release, with shape, colour and track motion; the local reduced-motion preference remains effective. Checked light/dark, large text, selected state, intermediate frames and the original form callbacks. |

All runs below used synthetic data on MuMu, Android 15 (API 35), x86_64. Release variants were actually minified by R8, used isolated application IDs and were signed with a test certificate. Each was installed over its own pre-design Release without clearing data; the app ID and first install time stayed the same. The old master password unlocked the original record, the upgraded app saved a new one, and a previously exported encrypted backup restored a third. All three were read after a new process started.

| Final run | Ordinary | F-Droid |
| --- | ---: | ---: |
| Targeted JVM methods passed | 57 | 57 |
| Instrumentation methods passed | 72 | 72 |
| Instrumentation seconds | 82.15 | 73.47 |
| Actual settings search with a visible test IME | Passed | Passed |
| Reopened settings after cold unlock, 960 × 400 and 1.5× text | Passed | Passed |
| In-place minified upgrade, backup restore and cold read | Passed | Passed |

The change covers 78 implementation/resource/test paths per edition. 72 match across editions after newline normalization; the others preserve variant differences, including the absence of OneDrive in F-Droid. 308 new values across 22 configuration folders were checked per edition. Detailed class counts and build identities accompany this report in `design-integration-334-results.json`.

One additional change updated the adaptive test's post-unlock expectation from the old permanent input to the search button. The updated test source compiled in both variants. The last row of that scenario was exercised separately using ADB against the same app binaries: start searching, stop the isolated app, unlock the new process and reopen Settings in landscape with 1.5× text. Both showed the button and no input until search opens. This separate check is not included in the count of 72, and the entire historical resize suite was not rerun.

Earlier attempts are not counted as passes. They exposed a pre-write copy fixture without an explicit review, an ordinary-only search icon in F-Droid, a lock that could leave confirmation waiting for another UI frame, and a host flag that disabled settings motion. The fixes retain an independent lock observer, a local motion preference and the existing global shared-transition safeguard. Unicode highlight coverage includes Turkish dotted I, compatibility ligatures and decomposed accents. A vendor IME reporting itself visible without reserving space was not counted as a keyboard-position test.

These are UI and affected-transfer checks, not release approval for 1.0.334. Physical vibration, 120 Hz performance, OEM keyboards, real user vaults and live cloud services were not verified in this run.
