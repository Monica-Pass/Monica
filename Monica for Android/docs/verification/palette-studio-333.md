# Palette gallery and adjustments

The gallery previews each available theme in the current appearance. Tap another row to select it; tap the selected row to edit. Style, contrast, inverse hues and a primary pigment are stored separately for each preset. Each three-color swatch morphs from a circle to a rounded nine-lobed badge and reverses from the visible contour. Reduced motion selects the final shape immediately. The connected style buttons and Generator’s rolling contrast slider share the sheet. The preview reflects the draft immediately. Back or Cancel leaves the saved theme untouched. Reset edits only the draft until Save. Custom Colors retains its separate editor for all five seeds.

The [ImageToolbox settings entry](https://github.com/T8RIN/ImageToolbox/blob/64c6dd7c0534032a91dbaff596735fda399ba557/feature/settings/src/main/java/com/t8rin/imagetoolbox/feature/settings/presentation/components/ColorSchemeSettingItem.kt), [palette sheet](https://github.com/T8RIN/ImageToolbox/blob/64c6dd7c0534032a91dbaff596735fda399ba557/core/ui/src/main/kotlin/com/t8rin/imagetoolbox/core/ui/widget/color_picker/AvailableColorTuplesSheet.kt) and [theme resolver](https://github.com/T8RIN/ImageToolbox/blob/64c6dd7c0534032a91dbaff596735fda399ba557/lib/dynamic-theme/src/main/java/com/t8rin/dynamic/theme/DynamicTheme.kt) were inspected in a local sparse checkout. Monica uses the hue of the RGB complement but preserves tonal roles: OLED black stays black, warning red stays red, and pictures and QR codes are not inverted. Existing theme transitions and the Plus palette gate remain in place. Appearance preferences do not change the credential database.

## Verification on MuMu

Android 15, x86_64, isolated debug apps and synthetic records. For each edition, the real Settings page opened the gallery and editor. After a style, inversion and contrast change, the two most frequent app colors on the Passwords page changed, then survived a cold start and returned to baseline after resetting the same preset. These actual compositor samples exclude system bars.

| Edition | Mode | Before (background / card) | Saved | Cold start | Reset |
| --- | --- | --- | --- | --- | --- |
| main | night | #011E1B / #223E3B | #320D16 / #61333C | #320D16 / #61333C | #011E1B / #223E3B |
| fd | oled | #000000 / #102C2A | #000000 / #4C2329 | #000000 / #4C2329 | #000000 / #102C2A |

The device regression coverage on each edition includes editor selection/save/cancel/reset and independent preset memory, both extremes of contrast across the 18 presets in light, dark and OLED, 18 Monet swatch previews, rendered Monet surfaces, OLED list contrast and palette retargeting. The matrix samples ordinary text and primary-button foregrounds. It is not a full-app accessibility audit or a measurement on physical OLED hardware.

main: a real contrast drag produced 14 new finished TOUCH tick events in Android's vibration service. This records OS dispatch, not physical motor feel.

fd: a real contrast drag produced 14 new finished TOUCH tick events in Android's vibration service. This records OS dispatch, not physical motor feel.

On both editions, pixel masks captured at a controlled Compose frame clock distinguish the circular, intermediate, reversed and final contours. With motion disabled the next frame matches the final outline. Additional device tests cover the shared slider’s bidirectional ticks, release, mute and reduced-motion behavior.

The ordinary app was also opened at 1.5× system font scale. A change in the nested primary-color picker was canceled; reopening showed the previous hex value. Dismissing the editor preserved the original page colors.

The full 12-test runs and the save, restart, reset and haptic checks above precede the final label-width layout adjustment. On the final packages the three palette studio tests passed again on each edition, and actual 1.5× English layouts placed all four style labels on single lines in two rows. The same package hashes were verified before each corresponding check.

An initial, superseded gallery was tested separately. An intermediate build called a composable shape helper inside a non-composable remember lambda and did not compile; neither that revision nor the initial gallery is used for the final results above. Both final packages were installed and their hashes verified on the emulator. The ordinary app also reopened the nested picker after saving an explicit primary color at 1.5x font scale. Physical OLED panels and vibration motors were not tested. The first large-font main-app run was interrupted when emulator Android services restarted. After restoring a separate synthetic profile on the same MuMu instance and checking the effective Activity font scale, the same package passed the full cancel/save/reopen path. The final layout adjustment was then validated as described above.
During the final ordinary verification the first three-test invocation passed two methods. Android rotated the Compose host from landscape to portrait and recreated it while the frame test was mounting; that run failed before capturing its first frame. The same package passed all three methods with the display fixed to the user rotation during instrumentation. The previous display policy was restored before the actual settings UI check.

## Near-black OLED surfaces

The OLED-only tonal ladder spans tone 8 for recessed overview rows, 13 for folder rows, 14 for normal containers, 15 for card faces and 16 for filled password stacks. Both the neutral scheme and the six paintings use this ladder; paintings keep their own surface hue. Black remains the canvas, accent containers retain selection feedback, and image artwork is untouched. Ordinary light and dark themes retain their previous surface values.

The same instrumented fixture painted the collapsed password stack, wallet artwork component without a background image, and overview item row on a black canvas in MuMu. With the pre-change app, the luminance bound failed. The final ordinary and F-Droid builds passed the same check; the two editions produced the same sampled fills. The independent folder and authenticator regression still requires fill-to-black contrast of at least 1.3:1, ordinary and secondary text at least 4.5:1, and a visible selection change.

| Appearance | Password stack | Wallet face | Recent row |
| --- | --- | --- | --- |
| Default before | #383838 | #303030 | #242424 |
| Default after | #282828 | #262626 | #181818 |
| Water Lilies after | #102C2A | #0D2A27 | #001C19 |

The picker uses [AndroidX MaterialShapes](https://developer.android.com/reference/kotlin/androidx/compose/material3/MaterialShapes): `Circle` → `Cookie9Sided` via `androidx.graphics.shapes.Morph`, and `Sunny` for the contrast readout. Colors stay inside the same evolving outline. These are library-provided shapes; screenshots supply no path geometry.
