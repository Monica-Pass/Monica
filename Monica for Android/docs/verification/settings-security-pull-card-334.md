# Settings: Security Analysis pull card height

On the settings home screen, a short downward drag used to move the Security Analysis card straight to a partly open height. Returning to rest could snap back by the same amount. The expanded content entered measurement at 1% drag progress even while fully transparent. Its natural height could exceed the interpolated minimum height of the card.

The card now measures its resting and complete content separately and interpolates only between those heights. It draws visible content inside the resulting bounds. Both expanded hint variants are measured so changing the text at the release threshold does not resize the card at large font sizes. The settings gesture, release threshold, and tap action are unchanged.

The same Android regression tests ran on MuMu API 35/x86_64 against the production card source in a focused Debug test app. Both failed on the original source at 1.2% progress; in the regular-font case the observed height grew from 188 px to 364 px instead of staying near 191 px. Both cases passed on each repository's fixed source. The tests sample light and full pulls and reversal, cover a 224 dp column at 2× font scale, and check that a tap still requests one open while changing pull progress does not invoke it.

This verifies the card's measured motion with controlled pull input. It does not replace a full settings-screen gesture or release-build run.
