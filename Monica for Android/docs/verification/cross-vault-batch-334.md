# Cross-vault list moves and copies — Android 1.0.334 (unreleased)

This audit follows the [linked-note and return fix](bitwarden-bound-notes-and-return-334.md). A linked note can travel with a login as a reviewed, encrypted snapshot. Selecting a standalone note in the list uses a different writer.

| Case | Result in the list |
| --- | --- |
| Moving a password with attachments to a free Bitwarden account alongside independent items | Confirmation explains the split. The password is copied without files and its original stays intact. The batch also processes the other eligible selections. A rejected copy does not count as a success. A folder move within the same account keeps its existing cipher. |
| Copying an independent note or authenticator | The batch awaits the destination write and rejects an ignored insert. Stored note content is decoded before copying. Authenticator copies to KeePass use the selected group. |
| Moving or copying an independent note with local files into Bitwarden | The list cannot verify that the files travelled. It stops before writing and shows a dismissible explanation; a file or image handle alone is not a portable attachment. This also protects the other items in that selection. This does not change the database manager’s separate, verified attachment path to KeePass and MDBX. |
| Moving a pending Bitwarden item out, or transferring between two accounts | A pending create may already be in flight. Wait for a verified cloud revision before moving out. The list does not relabel an item as belonging to another account and report it as moved. For a supported item, copy and check sync in the second account before removing the original. A locked source cannot be copied. |
| An expected restriction prevents the transfer | The picker can close without hiding the reason. Recognized account, sync, note-file and unresolved-binding restrictions show a dialog. There is no destructive override. |

The pre-fix device run failed all four focused scenarios (free-account mixed selection, account change, pending wallet item and pending Passkey). Another negative control reported two successes after the destination ignored both inserts. A separate control accepted a note containing a real attachment but produced a destination with zero attachments. None used user records.

Final validation used Android 15 / x86_64 on MuMu with isolated QA packages, synthetic records, real KDBX/MDBX files and a local test Bitwarden service. The device suite drove the actual list dialog, checked the saved destinations and source records, reopened the chosen KeePass group and exercised failed writes, lock/cancel, screenshot settings and verified attachment readback. Counts below are for the final source in each edition.

| Edition | Targeted JVM tests | Device methods |
| --- | ---: | ---: |
| Ordinary | 129 | 109 |
| F-Droid | 129 | 109 |

An intermediate F-Droid device run passed 37 methods before instrumentation reported a system crash during the screenshot test. The VM returned online; the two QA packages were checked against their installed hashes and removed. The interrupted run is not counted as a pass. No production account or user database was used. A committed Bitwarden destination row can still be pending server synchronization. These checks do not establish atomicity across stores or verify a production cloud, physical phone or new minified Release build.
