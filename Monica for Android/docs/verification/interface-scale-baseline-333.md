# Interface scale upgrade verification

Tested the 1.0.333 debug builds on MuMu, Android 15, x86_64, with system density 280 DPI. The old and new builds used the same isolated application ID for each edition. ADB replaced the installed app while retaining its data. The fixture read the setting through SettingsManager and checked both numbers on the production scale sheet.

| Previous setting | Edition | Before update | After update |
| --- | --- | --- | --- |
| Never set | Both | 100%, 280 DPI | 100%, 252 DPI |
| Explicit 90% | Standard | 90%, 252 DPI | 100%, 252 DPI |
| Explicit 100% | F-Droid | 100%, 280 DPI | 111%, 280 DPI |

For each explicit choice, the fixture saved the value using the old build. The settings file had the same SHA-256 immediately before and after APK replacement. The unit tests checked the display conversion and physical size at all 41 old slider positions.

Both editions passed eight JVM tests and 20 device tests for resizing, reset, slider input and motion. The first standard upgrade check could not start because the test class was missing from the instrumentation APK. Adding its Kotlin source directory to the test build corrected the fixture. Both complete upgrade sequences then passed on MuMu.
