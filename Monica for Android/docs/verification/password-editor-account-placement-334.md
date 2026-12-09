# First frame of the password detail and editor — Android 1.0.334

The selected row in a project can belong to a secondary account. Seeding the primary account from that row displayed its authenticator under the wrong name. A previous change hid the entire editor until a fresh read completed. On the previous ordinary APK a test paused the account lookup after tapping Edit and found no visible form.

Details now publish the loaded rows, field ownership and inspected passwords together. If a legacy row does not establish the group's layout, the header stays visible while its siblings are resolved. For a complete local or unlocked Bitwarden project, the editor opens with the accounts already in their display order. A code's own Edit menu keeps the tapped row's identity. Navigating between detail and edit in either direction has no fade, slide or scale.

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
