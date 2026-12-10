# First frame of the password detail and editor — Android 1.0.334

The selected row in a project can belong to a secondary account. Seeding the primary account from that row displayed its authenticator under the wrong name. A previous change hid the entire editor until a fresh read completed. On the previous ordinary APK a test paused the account lookup after tapping Edit and found no visible form.

Details now publish the loaded rows, field ownership and inspected passwords together. If a legacy row does not establish the group's layout, the header stays visible while its siblings are resolved. For a complete local or unlocked Bitwarden project, the editor opens with the accounts already in their display order. A code's own Edit menu keeps the tapped row's identity. At the time of the first-frame checks below, transitions between detail and edit were disabled.

The detail data is confined to the current session and is not a write authorization. Typing is available immediately; saving and editing existing attachments wait for an independent source check. A matching result preserves in-progress input. A changed source or revoked session cannot authorize the draft. Copies, direct navigation and sources requiring a native read still use the regular reader; when it is needed the progress indicator is the Material 3 Expressive shape in the toolbar.

## Device checks

- With the fresh Room group lookup suspended, the first editor frame already contains the form, has no loading indicator, and shows the secondary authenticator only under its owner. The test types a new title before resuming the read, and checks both the input and the vertical position of the code afterward.
- The code-menu case uses both real Compose destinations in a NavHost with the production transitions. Each outgoing clock tick must still display the detail; the first editor composition must show the form. A separate legacy case holds the sibling lookup on the detail page, checks the visible header and account placement, then saves and verifies the original row IDs and OTP ownership.
- Concurrent source changes, an application lock, and a Bitwarden-only lock revoke the draft. Other cases cover missing and unreadable fields, cancellation, recreation, copy/new entry identity, large text, and saving and reopening grouped credentials.
- On a fresh isolated install, an MDBX group made from a native fixture hides both credentials on lock. The new/existing Bitwarden attachment cases use a synthetic unlocked master key, the identity established during parent creation, a real encrypted upload to MockWebServer, and an exact check of the remote delete target.

| Edition | Incremental Debug build | JVM tests | MuMu device tests | Device runner time |
| --- | ---: | ---: | --- | ---: |
| Ordinary Android | 119.5 s | 28 | 43 (40 editor, 3 provider) | 131.10 s |
| F-Droid | 244.4 s | 28 | 43 (40 editor, 3 provider) | 120.89 s |

Earlier expanded runs failed the conflicting-metadata case, then the attachment and MDBX fixture checks. The final editor keeps a lone row's password but assigns no ambiguous account OTP; the attachment test now supplies the same key and identified account as normal sync. The MDBX check ran under its existing allowlisted disposable package. An earlier code-menu test also matched two Edit labels and then sampled an outgoing navigation tick; the final check selects the menu action and distinguishes the two destinations without unblocking the DAO.

The two x86_64 Debug variants used synthetic data on MuMu running Android 15. Neither a production account nor the device from the report was used. These results do not measure frame times on that phone or cover a minified Release build.

## Returning from the editor

The recording shows two returns to the same detail. Each time, the editing screen disappears, the detail body is briefly empty, and the accounts and code then move into place. The back stack still held the destination, but the Compose screen rebuilt the route decision, accounts and parsed codes on return. On the previous ordinary APK, pausing the database read reproduced the missing account on the first returning frame. An earlier fixture run failed during secure storage setup and was excluded from this comparison.

A complete local or unlocked Bitwarden detail now keeps its account layout in memory on its own back stack entry while editing. An unchanged Back can draw it immediately, including after cancelling a Back gesture. The screen checks the data again in the background. Saving discards the previous layout; an observed account change, field change or deletion invalidates it too. Returning also checks that the original vault session is still unlocked. Direct and native-vault reads retain their own loading paths. The return-state fix has no minimum delay or loading overlay.

On MuMu (Android 15, x86_64), the device test used both real Compose destinations in a test NavHost. With fresh group reads suspended, it checked both account cards and the code under the second account on the first frame after the editor disappeared. The code stayed within one pixel of its original vertical position after both toolbar Back and gesture Back. Reference and return screenshots used synthetic credentials. Other return tests covered a saved title, a change to custom fields without changing the password row, external account changes, deletion, and app or Bitwarden lock. The remaining 48 device cases exercised the editor, MDBX detail and Bitwarden attachment paths.

| Edition | Final incremental Debug build | JVM tests | Device tests | Device runner time |
| --- | ---: | ---: | ---: | ---: |
| Ordinary Android | 96.2 s | 29 | 56 | 158.25 s |
| F-Droid | 80.1 s | 29 | 56 | 152.51 s |

Only the final batches are counted here. The earlier F-Droid build had seven return cases; it predates the custom-field-only case. The final F-Droid APK pair was rebuilt and tested against the canonical sources. These are emulator checks with synthetic data, not a frame-time measurement on the reporting phone.

## The list transition on Edit and Back

Password detail and Edit now use the same NavHost transitions as the list. Entering and returning both fade (160 ms) and scale between 98% and full size (180 ms at normal speed). Only the route configuration changed; a ready form or returning account layout is composed as the transition starts.

In a real Compose NavHost on MuMu (Android 15, x86_64), the code-menu test held the fresh database read and measured the editor at the first, intermediate and settled animation frames. It grew through three distinct widths; the form was present without a loader on its first composition and the code belonged to the secondary account. On toolbar Back, the detail grew through intermediate widths too. With the read still held, both accounts were visible from the first returning composition and the code's position within its own card stayed within one pixel after accounting for the page scale. A cancelled then completed Back gesture restored the same layout.

Each final Debug variant passed 14 device cases and 28 selected JVM tests, including coverage of changes to the record, save, deletion and revoked sessions. An earlier ordinary device run passed 13 of 14: the test dispatcher called the deleted-record navigation callback from a database worker. Running that fixture's navigation on the Android UI thread kept the deletion check intact. The final device runs used synthetic data and the production detail and editor composables in a test NavHost.
