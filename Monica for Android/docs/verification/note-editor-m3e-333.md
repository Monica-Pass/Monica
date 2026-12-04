# Note editor M3E — 1.0.333

The new/edit note page now uses connected tonal writing/tag surfaces, a borderless Edit/Preview switch, tonal actions and spring press feedback. Formatting and Save share one bottom row that follows the keyboard. Fullscreen changes mount one editor at a time. Existing text selection, Markdown actions, storage selection, drafts, image/attachment handling and persistence remain in place. The custom-field style is opt-in for notes.

Claude Code (`default`, reported `claude-opus-5`) designed and implemented the four UI files directly, without a mockup. Codex reviewed behavior, synchronized F-Droid, wrote/ran regression tests and corrected mode-tab touch height to 48dp. Native preview inspection also exposed a pre-existing Markdown checkbox bug: `- [x]` was parsed as unchecked. The renderer now removes the bullet prefix before reading the checkbox marker; a device regression reproduces the old display failure and verifies checked state through fullscreen changes.

Database schema, encryption, authentication, NoteViewModel, NoteEditorViewModel, NoteContentCodec and NoteDraftStore were not changed. The original save/delete/storage-target/Markdown transformation function bodies were compared and remain identical.

## Validation

Both editions: Debug app and instrumentation packages built with the current sources; 20 selected JVM tests and 9 device methods passed. Shared source/test files were checked byte-for-byte. Version remains unreleased 1.0.333 (normal code12 / F-Droid code41). F-Droid metadata and its six validation tests passed.

| Edition | Final build | JVM | Device | Device runner |
| --- | ---: | ---: | ---: | ---: |
| main | 49.915s | 20/20 | 9/9 | 19.778s |
| fd | 56.291s | 20/20 | 9/9 | 20.174s |

The device tests exercise real note creation/save/reopen with title/body/tags/favorite, all ten formatting actions, preview task selection and embedded unknown metadata, fullscreen/back, custom-field edit/delete confirmation, image-menu cancel/back, keyboard use, Chinese dark mode and 1.5x text. Native captures were inspected locally; screenshots are not committed.

## Earlier failures and limits

The first ordinary JVM run was 19/20: an existing source guard still expected duplicated compact/expanded NotePane slots. NotePane was unchanged; the guard now checks its actual shared adaptive list slot and both forwarded callbacks. The first device fixture incorrectly replaced the Activity context with the application context and could not mount the editor. A later batch was 8/9 because the save assertion read Room before the asynchronous save completed; it now awaits the matching database emission. A test-only compile failed on a hidden Android screenshot synchronization API; that call was removed. All original failure logs are retained locally. The unchecked bullet task was separately reproduced before its renderer fix; it is not attributed to the redesign.

Initial keyboard snapshots did not prove avoidance: MuMu's default IME reported visibility without a visible keyboard, then a real Monica keyboard exposed the fixture's missing adjustResize window configuration. The final fixture uses edge-to-edge and adjustResize like MainActivity, a nonzero keyboard-height requirement, and toolbar/Save bounds above the keyboard. An 8/9 batch with that window setup tapped Preview while keyboard dismissal was still changing the viewport; the fixture now waits for hidden IME insets and idle layout, scrolls the switch into view, and verifies the preview state before the existing checkbox assertions. Only the isolated user used the temporary test IME, and the original IME was restored before cleanup.

Testing used an existing MuMu Android 35 x86_64 instance and an isolated secondary user with synthetic data. This is not physical-device/OEM/R8 or real-cloud validation. Photo/camera import and attachment upload were not exercised. Display settings and the original user set were restored, only the task's user/packages were removed, and MuMu was left running. Old source/build/cache/log/recovery files were retained; only confirmed superseded APKs are eligible for reclamation. No APK delivery, release or tag was requested.
