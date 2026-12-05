# Whole-percent interface scale and live preview

The scale slider has 41 choices, from 90% to 130% in 1% steps, relative to the current default size. The application background previews each choice while the slider panel stays at system density. Releasing the slider saves the choice. Removing the sheet during an unfinished drag clears the preview and restores the saved size.

New choices use a separate integer preference. Without that preference, the original system-density value is read unchanged, including legacy choices outside the new slider range. Opening the sheet does not clamp or rewrite it. A user's deliberate new choice takes precedence, without quantizing its physical size to the old system-percent grid.

## Validation

Both debug editions passed nine JVM tests and 27 MuMu API 35/x86_64 device tests. The device suite covers all 41 slider positions, real background geometry before release, reversing the drag, a fixed slider position, one save on release, reset, disposal of an unfinished preview, RTL/large text/reduced motion, and the existing animation and editor-menu tests. SettingsManager read/write checks cover all 41 legacy physical values and all 41 new integer choices.

The standard edition was tested before the change with the same two new range/preview tests. It reported a range of 88.888885–133.33333 and a background width of 175 pixels both before and during a drag; both tests failed. After the change they pass.

The first standard full suite passed 26 of 27 tests. Its persistence fixture immediately read the replayed previous value from the shared settings flow. The fixture was corrected to await the matching emitted settings within five seconds, keeping the physical-size assertions. The final standard full suite and the F-Droid full suite both passed.

This verifies the production scale provider, sheet and storage manager using synthetic test content. It is not a physical-device frame-rate benchmark or a full signed-release upgrade test. Application APIs, target SDK, authentication and autofill-notification behavior are unchanged.
