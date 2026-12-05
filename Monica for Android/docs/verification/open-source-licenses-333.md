# Version dialog and open-source licenses — 1.0.333

The version dialog now uses the existing MaterialShapes.Sunny background and provides an Open source licenses entry. Both standalone and main-tab settings navigate to the same secondary page. Settings search indexes the shared Setting definition and opens that page directly.

The screen uses a large title, grouped rounded library cards, version and license badges, author credits and project descriptions. Search matches library, author, license or description. Selecting a card shows complete bundled legal text with text selection; opening the project website is a separate explicit action. Returning preserves the search and list state. Text is read on Dispatchers.IO with loading/error states. No runtime dependency, authentication, database, autofill behavior or build configuration was changed.

The curated major-component catalog has 35 ordinary / 34 F-Droid entries. Actual resolved release runtime versions, POM licenses and upstream text were checked, and the final APK assets match source byte-for-byte. This is not a complete transitive/native dependency inventory. Microsoft Authentication Library is ordinary-only; F-Droid retains its own catalog. UI strings cover 22 resource configurations; upstream names/descriptions/legal wording retain their original language. Maintenance and legal sources are documented in `docs/licenses/open-source-catalog.md`.

## Validation

Both editions built as actual x86_64 Debug app/test APKs with JDK17, using existing build directories and caches. Each passed 5 settings-search JVM tests and the final focused 23-method MuMu API35 device run (5 new license methods, 2 existing version-dialog methods and 16 settings-search methods). Installed APK SHA256 values were checked. New tests cover offline complete texts, unique catalog entries, author/no-result search, project links, list/detail back behavior, 1.5x text, and both version-dialog and settings-search navigation. The search suite checks all definitions across its existing 16 language tags. Native dark/light/large-text captures were inspected in both editions. Editable Canvas and screenshots are local only in ignored design directories.

- main: final build 125.804s; device 23/23 in 47.915s runner time.
- fd: final build 567.593s; device 23/23 in 45.811s runner time.

The first two ordinary compile attempts exposed missing navigation callbacks through SimpleMainScreen and SettingsTabContent; both were fixed. A subsequent task-local 2.5GiB compiler heap saturated; jstat showed 91 full collections taking 251 seconds. Only that verified task-owned Gradle process was stopped; the local invocation was raised to 6GiB without changing global settings or cleaning caches. The complete ordinary build then passed in 903.266 seconds. A final 125.804-second incremental build included the direct-page search focus correction, and the final package received the 23-method run.

The initial F-Droid broad run passed 23/27, not all 27. Four pre-existing unrelated tests could not pass in this fixture: `hyperOsSearchReachesRealPageAfterPasswordVerificationInLargeText` requires a specifically named isolated package; `folderBackupSearchOpensUnconfiguredPageWithoutChangingSettings` requires a folderbackup package; `everyIndexedSpecificSettingHasOneVisibleTargetOnItsRealPage` lacked the authenticated folder-backup fixture; and `localizedCatalogContainsUniqueConcreteItemsAndEmptySearchHasNoControls` incorrectly requires OneDrive in F-Droid. Their assertions were not removed or weakened. The final 23-method scope excludes these four and passed in both editions. Original failure logs remain local; no whole-suite success is claimed. The ordinary preliminary 9-method page run also passed.

F-Droid metadata and its six release-validator tests pass. Source/resource diffs pass whitespace checks; the converted upstream Bouncy Castle legal text retains three original trailing spaces on lines 2–4, recorded as a legal-text formatting exception without changing tested assets. All tests use isolated initially absent application IDs and synthetic data. No physical-device, TalkBack traversal, production vault or R8/Release-upgrade validation is claimed for this UI-only change. Version remains unreleased 1.0.333, ordinary code12/F-Droid41; no tag, Release or APK delivery.

Only task-owned test packages were uninstalled. Original MuMu users, apps and data were preserved and the emulator was left running. Four verified superseded prior-task APKs were removed, releasing 223,829,127 bytes; current app/test pairs remain on D, with all recent source/intermediate/failure/recovery material preserved.

## Final package hashes

- main / Monica-Android-x86_64-1.0.333-26120112-99.APK: `a7563a4c407735af48a077014ee403459534df3f99ecf2b40054337276a21302`
- main / app-debug-androidTest.apk: `a34b3d46499b86e16c6ed13b2109e0bd3c29f083b57c1757cb761c7348b2c118`
- fd / Monica-Android-x86_64-1.0.333.apk: `445bf5d53ea8cdb1088f94da09c81beac8ea670698550f9552fdeb2404310446`
- fd / app-debug-androidTest.apk: `5bd2e83d5c5d8d5370f66f9e69ffd50afc974c2fa25201e4057e87747fd8b70d`
