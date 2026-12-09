# Settings: Security Analysis pull card height

On the settings home screen, a short downward drag used to move the Security Analysis card straight to a partly open height. Returning to rest could snap back by the same amount. The expanded content entered measurement at 1% drag progress even while fully transparent. Its natural height could exceed the interpolated minimum height of the card.

The card now measures its resting and complete content separately and interpolates only between those heights. It draws visible content inside the resulting bounds. Both expanded hint variants are measured so changing the text at the release threshold does not resize the card at large font sizes. The settings gesture, release threshold, and tap action are unchanged.

The same Android regression tests ran on MuMu API 35/x86_64 against the production card source in a focused Debug test app. Both failed on the original source at 1.2% progress; in the regular-font case the observed height grew from 188 px to 364 px instead of staying near 191 px. Both cases passed on each repository's fixed source. The tests sample light and full pulls and reversal, cover a 224 dp column at 2× font scale, and check that a tap still requests one open while changing pull progress does not invoke it.

The follow-up keeps one shield and one title mounted. Pull progress moves and resizes them from the compact row into the centered stack; the same progress values give the same positions on the way back. The shield takes a shallow arc to clear the title. Long titles can use a stacked compact layout when the row would force more than two lines. The expanded prompt appears below the moving title as space becomes available.

Each edition passed five focused Debug tests on MuMu API 35/x86_64: two for height and tap behavior, two for node identity, intermediate bounds and reversal (including 224 dp RTL at 2× font size), and one using touch input through the production nested-scroll state and pull physics. The gesture test confirmed that holding or reversing below the threshold does not open the page and that an armed release requests navigation once. Twenty-two frames of the production card with Simplified Chinese resources were captured from the ordinary edition's run and reviewed.

The probe used the production card, selected string resources and pull state in a focused Compose activity with threshold haptics stubbed. It did not exercise the full Settings activity, a release build or a physical device.
