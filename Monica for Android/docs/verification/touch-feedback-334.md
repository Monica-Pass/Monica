# Touch feedback for detail actions, settings search and create buttons (1.0.334)

Taps use the app's existing feedback setting and strength. The feedback belongs to the button or to an accepted popup selection; clipboard writes, automatic masking, Back and layout changes do not themselves request a vibration.

The compact and regular field layouts cover account names, passwords, custom fields and other details that share the field component. Separate actions in password history, credential notes, SSH, native KeePass, autofill details, embedded fields, barcodes and Markdown code blocks now use the same feedback. The create buttons cover both password-page modes, the vault overview menu and its actions, and the authenticator, wallet, notes and Send tabs. Independent add buttons for accounts, vaults, native entries and fields, templates, API tokens and credentials are wired at their own click handlers.

## Device checks

The ordinary Debug edition passed 15/15 instrumentation cases on MuMu (Android 15, x86_64). F-Droid passed 14/15 together and the remaining case in isolation on the same APKs. Both used isolated packages and synthetic data. All touch-feedback checks passed in both final batches. A device probe tapped the production composables and checked the calling package's completed TOUCH events in Android's vibration service:

| Expected response | Checks per edition | Observed |
| --- | ---: | --- |
| Normal strength | 19 | One tick per action |
| Strong | 15 | One heavy click per action |
| Feedback off, cancellation or dismissal | 20 | No vibration request from the app |

The probe covered settings search and its close button, the four password detail toolbar actions, copying/showing/hiding fields in both layouts and from the field menu, the expandable create button and its menu action, and opening the template editor. It checked the action still ran when feedback was off. Cancelling archive or delete preserved the synthetic item. Regression cases also checked clipboard contents, large text, current/next authenticator codes, and edit/save/return navigation. Five JVM tests covered the existing dispatcher, including no duplicate fallback request and no request when disabled.

In the first ordinary device run, ten existing regressions passed but the probe was missing from the test APK: its Kotlin file had only been registered as a Java source. In the initial F-Droid test build KSP could not relativize the source and the project across Windows drives. The final runs used the corrected Kotlin test source set, identical probe source on the same drive as each project, and checked the packaged probe before installation. The emulator confirms Android accepted each requested effect; physical motor feel on OEM hardware was not measured.

The F-Droid batch timeout occurred when waiting for the current-code QR image after returning from the migration QR dialog. The migration payload had already been decoded; the test had not yet decoded the current image. The isolated repeat decoded both and verified the current code without changing the APK, test or timeout. The cause of the first missed image was not established.
