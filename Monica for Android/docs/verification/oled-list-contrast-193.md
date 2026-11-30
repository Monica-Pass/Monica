# OLED list contrast (#193)

MuMu, Android 15 (API 35), x86_64, debug builds, synthetic records. The canvas remains pure black. The vault folder row and the authenticator card now render as #242424 and #292929. Normal and selected fills differ; on-surface text and secondary text on both tested cards meet 4.5:1 in the default palette.

The device regression renders the actual vault folder row and authenticator card, samples their bitmaps, then selects them. It also checks the order of container tones, preserves accent roles, and toggles light/dark and OLED with the default, Ocean Blue and custom palettes. Both tests passed in this edition.

Before the fix the same instrumentation and device measured #000000 on the canvas and on both unselected cards. Both contrast tests failed on that build as expected. Separately, we created a synthetic authenticator in the actual app, opened Vault overview and its filtered list, and compared all three pages before and after installing the new build over the old one, retaining the record. Screenshots confirmed the list shapes against the black canvas. We also viewed the same authenticator in ordinary dark and light modes. These are emulator render checks, not a measurement of a physical OLED panel.
