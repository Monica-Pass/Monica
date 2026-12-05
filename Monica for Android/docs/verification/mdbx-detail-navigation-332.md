# MDBX detail navigation and cache reuse — 1.0.332

Scope: ordinary Android and canonical F-Droid. No KMP, file-format, crypto/KDF, policy, synchronization protocol or unknown-field storage changes.

The real MainActivity type-routing preflight called getRawPasswordEntryById → native editor preparation → withVault, invalidating the native read cache before every detail open. Earlier component-only timings bypassed this route and explicitly warmed handles, so they were insufficient full-path acceptance. Routing now reads the authorized detail snapshot once and passes it to the ordinary detail composition. It is never saved in saved state or a global payload cache. The detail component validates the entry identity and current authorization before use. Its source observer captures both database-list and detail inputs from one composition, so a newly emitted loaded flag cannot be paired with the previous empty list and spuriously dismiss valid detail. A confirmed removed/replaced source still closes the page. Specialized WiFi/SSH/barcode redirects retain their existing routes; no claim that their second route shares this snapshot.

KDBX retains an active decoded database and two inactive warm databases, plus versioned presentation snapshots. MDBX already retains up to four native read connections, with foreground/unlock, file identity/WAL, credentials and requested native scope lifetime checks. This fix restores reuse instead of introducing a second decoded-vault cache. Metadata group indexes remain as before; locks/background revoke the existing sessions.

Validation uses synthetic data in an owned MuMu Android35 x86_64 user, phone width. Real MainActivity authentication → list touch → detail (first handle cold, subsequent handles reused), editor save/native readback/return and unchanged cancel, external native update, and lock hiding are exercised. Native cache identity is asserted independently of timing. Timings include navigation, animations and test observation; small samples are not a statistical benchmark or physical-device promise. Existing 500/10000-object component/repository tests supplement this route test, not substitute for it.

Failure history: preserve initial import/JUnit-return errors, F-Droid click timeouts, a deliberately stopped main test accidentally overlapping one F-Droid attempt, and added edit-return failure. The initial selector/guard hypothesis was insufficient: full-route instrumentation confirmed successful navigation and native read followed by the source observer misreading the previous empty list. Those timeouts were real integration failures. Final locator also uses actual touch at the unmerged visible card title; no retry clicks, timeout inflation or assertion deletion. The added save test exposed IllegalStateException at popBackStack caught as post-save content failure; navigation completion is now explicitly dispatched to Android Main. This was observed under instrumentation and is not evidence of a user-device save failure.

No user vault, remote service, OEM physical device or Release/R8 upgrade was tested in this navigation change. No commit, push or APK delivery.


## Final results

| Edition | Debug app/tests build | JVM | Device regressions | Real navigation | 1.5x navigation |
|---|---:|---:|---:|---:|---:|
| main | 146.50s | 32 passed | 22 passed / 55.132s | passed / 15.462s | passed / 14.574s |
| fd | 191.13s | 32 passed | 22 passed / 62.117s | passed / 11.587s | passed / 16.409s |

Each edition has 23 distinct passing device test methods. Navigation is repeated at 1.5x; it is not counted as a new method. Phone width is 360dp; the effective Activity font scale was recorded as 1.5 and restored to 1.0. Final test-only packaging took main 57.87s / F-Droid 46.64s. F-Droid metadata and six checker tests passed.

| Run | First cold handle, ms | Next opens, ms | Connection retained |
|---|---:|---:|---|
| main, final normal font | 1050.46 | 683.58, 566.84 | yes, both |
| fd, final normal font | 699.54 | 483.13, 466.87 | yes, both |
| old ordinary app, original semantic-click harness | 1599.96 | 919.73, 1183.29 | no, both |
| old ordinary app, later touch harness | 999.80 | 649.83, 589.60 | no, both |

The two old timing sets demonstrate significant harness/device variability. Final normal-font results are approximately 0.70–1.05s cold and 0.47–0.68s warm. The new implementation removes a proven redundant open and makes cache reuse assertable; these small samples do **not** establish a stable percentage speedup or that MDBX is faster than KDBX in every case. Component/repository tests cover 500/10000 unrelated objects; the real route fixture has 40 unrelated native logins. Native object timing is separate from screen latency.

The test05 fixture uses a distinct title and website after discovering 501 detached synthetic KDBX projections from comparator tests. Its failed first cache-identity assertion was corrected by allowing pending group reads to finish *after the first-content timer stops*, before borrowing/comparing idle handles. Cancellation closes an in-flight native read by design; no safety behavior was changed. The final06 tests passed without retry clicks, increased timeouts or removed assertions. A failed full-tree diagnostic hit Binder's size limit; final diagnostic output is bounded to 20,000 characters and uses synthetic fixture data only.

Raw failures, build receipts and source hashes remain in the local task evidence. Prior internal-field visibility changes are preserved. Final production changes are confined to MainActivity routing, PasswordDetailScreen initial-snapshot reuse/coherent source observation, and AddEditPasswordScreen UI-thread completion callbacks. MDBX native cache implementations match their pre-task SHA256s. Existing ordinary/F-Droid feature differences remain.

Cleanup restores the physical 1080x1920 display and font, returns to original user0, and removes only the owned synthetic user14. The existing MuMu instance, users0/10/11/12/16/19, configuration and data disk remain. Current main/test APKs are retained once per edition on D for verification; no extra delivery copies. No historical protected source, cache, diagnostic or recovery material is deleted.
