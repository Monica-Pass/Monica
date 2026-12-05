# Wallet sorting with incomplete MDBX documents

An Android 17 (API 37) crash report from ordinary build 1.0.333-26120212-01 traced through wallet ordering to the typed MDBX document decoder. Renumbering cards could reach a document missing `documentType` and `documentNumber`, even when a different card was dragged. The ordinary pre-fix code reproduced the same decoder failure on MuMu API 35 using a synthetic document that also omitted `fullName`.

The MDBX writer reads the current native object, changes only `sort_order`, and applies the existing revision-checked commit and operation journal. It projects only the order column to Room. A repeated order creates no new native commit. If the projection fails after a commit, retry reads the authoritative order, including a subsequent edit from another client. The wallet reports a failed save and reconciles the visible list with the persisted order. Commits are per database and batch.

## Device and upgrade checks

Both editions ran on MuMu API 35, x86_64, under a dedicated Android user with synthetic data. The MDBX test exercised a real vault containing opaque document data and an unknown JSON field. It checked native and Room values, a repeated write, a forced Room failure, a subsequent client edit, recovery and refusal to write when locked. Separate tests drove the real wallet screen with a Room fixture, dragging stacks and individual cards, reopening the screen and checking order, membership and covers.

| Edition | JVM | MDBX device tests | Wallet device tests | R8 upgrade |
| --- | ---: | ---: | ---: | --- |
| Ordinary | 82 | 15 | 17 | 1.0.332 → 1.0.333 |
| F-Droid | 82 | 15 | 17 | 1.0.332 → 1.0.333 |

For each edition, the old R8 app saved a login and exported an encrypted backup. The new R8 app was installed over it with the same isolated package ID and test signing certificate. The original master password unlocked the old login, a new login survived a cold start, and restoring the old backup recovered the deleted fixture while preserving the new login. Installed hashes matched the local APKs. The x86_64 test signing certificate SHA-256 was `6e1c4c795d062b74c28c3d4fa13833a71deef19f6501e917ee6b3df60797a4b0`.

The first ordinary UI run passed 15 of 17 tests. Two selection tests could not find the Compose hierarchy. Their class passed 4/4 independently, and both final complete UI batches passed. The first ordinary backup export through MuMu DocumentsUI returned a permission error. Both accepted backup and restore runs used an isolated test document provider and the normal Monica export/import screens. Device coverage was limited to MuMu API 35 with synthetic vaults. The API 37 evidence comes from the reported crash stack.

| Edition | Tested APK | SHA-256 |
| --- | --- | --- |
| main | Debug app | `5e125ea1ee1d6a5f5ca11aaeec41ce6adb187fd1d856bfd5330b36f468314d91` |
| main | Debug tests | `7d8115f73754ac5a2194115a8e9daf8866d529993fb392309eb4dffd19d3642b` |
| main | Old R8 app | `a56475188da8b59cb943d669e881275fe685e8d6f888e63c8cb2ad808c318fbe` |
| main | New R8 app | `5222690f4d2cdcd3da7e25e27b0f2f03b42448c8e659e367858fbe32141c02c5` |
| fd | Debug app | `e7346cb379672a32073b6ce6415c420eadf8544f61042c81dbca8cd321f26ba7` |
| fd | Debug tests | `2a6660f4ce08f86eab3a37a2b59af28a6a5c347282a6f3d7b4f9382f2c6184fc` |
| fd | Old R8 app | `25c86875c3273fe7399a49f46d9279d7d52f165b4428398dd579a103fa864436` |
| fd | New R8 app | `255f461ccf1f3bb2125b56fbf2554d80d26fff8dfca3ded8fa9302737f8d8a90` |
