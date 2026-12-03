# Storage picker verification: Android 1.0.333 (unreleased)

The batch Move/Copy sheet and the editor's storage picker open on folders. The database bar opens a searchable list inside the sheet. In single mode, choosing a database returns to its folders; in multiple mode the browser stays open so another database can be added. Returning to folders groups the results by selected database. Searching does not submit a choice. The existing confirmation action, where present, stays below the scrolling list.

The presentation reuses existing target identities, provider checks and selection callbacks. In the move sheet, dismissal invalidates a pending confirmation before calling the parent. The current action, destination and provider availability are still checked before a deferred confirmation can run.

| Final check | Ordinary | F-Droid |
| --- | ---: | ---: |
| Debug app and instrumentation package build | Passed | Passed |
| Selected JVM tests (7 suites) | 30/30 | 30/30 |
| MuMu API 35, x86_64 instrumentation | 27/27 (39.571 s) | 27/27 (37.273 s) |

The instrumented runs covered 12 picker presentation tests, 12 move and folder scope tests, the Steam picker and two Bitwarden editor workflows. Separate synthetic fixtures exercised 40 databases and 80 folders, same-named folders in different databases, parent-path search, empty results and Back. Other checks included delayed folders, invalidated confirmations, and preserving an editor draft across a wrong password or cancellation. A move from the editor was saved and the same record reopened.

Layout checks used a compact 90% RTL configuration and a dark 130% interface with 150% font size. The tests read the actual text layout, checked mode label widths and wrapping, and selected and confirmed a destination. The viewport shows fewer rows at the largest setting. Native screenshots and editable drafts remain local.

Earlier iterations included two compilation failures, an ordinary 17/22 run with fixture and selector issues, and an ordinary 23/27 run with ambiguous search and scrolling selectors. Both editions then reached 26/27: the compact RTL mode label overflowed. Equal-width buttons and revised padding and line wrapping fixed the layout. Both editions passed 27/27 before and after the final dismissal guard was restored; the table reports only the latter builds. The installed app and test package hashes were checked against each build's outputs.

These results cover synthetic data on one emulator and Debug builds. They do not measure frame rate or establish behavior on physical devices, other Android versions, or R8 builds. No version bump or release is part of this change.
