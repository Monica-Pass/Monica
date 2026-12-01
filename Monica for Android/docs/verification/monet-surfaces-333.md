# Monet surfaces and picker previews

Each of the six painting presets has a canvas pigment independent of its three accents. The light theme uses a lower-chroma version of the pigment. Night uses deeper tones of the same hue. OLED keeps the canvas and base surface pure black while folder rows and cards retain tonal separation. The same resolved scheme supplies the picker thumbnail and the app. The system, custom, Catppuccin and other preset palette definitions and the existing Plus requirement remain unchanged. Seven independently hosted Compose surfaces (keyboard, autofill picker, autofill authentication and save, password authentication dialog, passkey creation and hardware key) now pass the saved OLED setting to the same theme.

## Verification

On MuMu Android 15 (API 35, x86_64 debug), the previous ordinary build used the same night canvas (#131313) and detail card (#201F1F) across all six paintings. The test rendered the production sign-in composable with an invented account; it did not authenticate. The two most frequent screenshot colors below correspond to the canvas and detail card.

| Painting | Day | Night | OLED |
| --- | --- | --- | --- |
| Water Lilies | #E4F4F1 / #D6E6E3 | #011E1B / #122F2C | #000000 / #173330 |
| Impression, Sunrise | #E9F1FF / #DAE3F1 | #071B2D / #192B3E | #000000 / #1E3042 |
| Japanese Bridge | #EDF4DA / #DFE5CC | #131D04 / #232D11 | #000000 / #273215 |
| Haystacks | #FFEEDB / #F2E0C9 | #251702 / #37270E | #000000 / #3B2B12 |
| Rouen Cathedral | #FFECF1 / #F4DDE3 | #27131C / #3A232C | #000000 / #3E2831 |
| Parliament Fog | #F7EDFF / #E8DFF1 | #1D152D / #2E263E | #000000 / #322A42 |

Both editions passed the same seven instrumentation cases. Checks cover all 18 painting/appearance combinations, the actual rendered card and canvas, pairwise perceptual separation, and text contrast of at least 4.5:1 on list and card surfaces. Picker checks select each production option and sample its swatch against its own palette. Existing folder/OTP OLED contrast and theme-transition tests also passed. These are emulator render checks, not physical OLED panel measurements.

The first ordinary combined run failed a preview sample taken immediately after a click and did not finish the existing dock transition case within the runner timeout. With the same production APK, the preview test sampled the resting swatch before clicking and still asserted selection afterward. The three test groups were run with separate instrumentation sessions. The initial combined run is not counted as a pass.

## Main activity and independent windows

The real main activity was unlocked with a synthetic master password. ADB navigated via the dock through Passwords (two sample entries), Vault overview, Authenticator (one sample entry) and Settings. Page identity was read from Android's accessibility hierarchy; pixels were taken from the compositor screenshot, excluding the system bars. In each row below, all four pages rendered the expected background on at least 10% of the sampled app area. The local test fixture uses the normal settings API to set the appearance on a disposable debug profile; the production Plus gate is unchanged.

| Edition | Painting | Appearance | Background across the four pages |
| --- | --- | --- | --- |
| main | Water Lilies | night | #011E1B |
| main | Parliament Fog | night | #1D152D |
| main | Haystacks | day | #FFEEDB |
| main | Rouen Cathedral | oled | #000000 |
| fd | Parliament Fog | night | #1D152D |

The largest fill other than the background in the two ordinary night screenshots also changed on every page:

| Page | Water Lilies | Parliament Fog |
| --- | --- | --- |
| passwords | #223E3B | #3E354E |
| vault | #0B2825 | #282037 |
| authenticator | #122F2C | #2E263E |
| settings | #122F2C | #2E263E |

On F-Droid the actual Color Scheme setting was then opened and Water Lilies was selected. Returning to Settings and opening Passwords showed the Water Lilies canvas without restarting the process.

Seven independent theme callers now pass the OLED preference. Review covered all production calls to MonicaTheme, including the main activity. These are representative navigations, not visual checks of every screen, every independent window or a physical panel. The independent Monica keyboard was also opened via Android’s IME service in the dedicated profile; black pixels were sampled within the visible OLED keyboard.

In an earlier grouped F-Droid run, the dock capture did not find a Compose hierarchy and the OLED motion test did not sample the required number of frames. Both original methods passed separately on the same APK and then on the final APKs with no assertion changes. The initial F-Droid group is not counted as a pass. The first attempt to add the local navigation fixture did not change the test APK hash; it was rejected before navigation and rebuilt, with no changes to the production APK.
