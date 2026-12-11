# Android system Autofill dropdown and strong-password suggestion

The production dropdown ports the [compact group](https://github.com/Monica-Pass/Monica/commit/136befccf60c890fbfcdc388c2b003365ea3a578) and [password confirmation](https://github.com/Monica-Pass/Monica/commit/a4de42324358fce13ede1b4326db85558677c391) from the independent preview. Android owns the popup outline and chooses which rows are visible. The group uses 4 dp exterior corners, close to the Android default, and 2 dp corners between adjacent rows. A 2 dp inset on each side and a closer dark surface tone reduce the visible edge of the system shell. Android can further filter the menu without making a new request. The generated password stays in the real confirmation flow and is never part of the dropdown presentation.

The application uses the existing signup/change detection, request identity, selection authentication, sensitive clipboard handling, recovery history and new-password target IDs. The confirmation is initially masked. The existing keyboard inline presentation is retained when supplied by the IME, including on newer Android versions where the field also has its own menu.

The APKs came from detached snapshots of each committed branch with only this task’s source changes applied. Full builds in the shared live tree were discarded as acceptance evidence after a separate in-progress change caused a compile error.

On MuMu (Android 15, x86_64), the Android system displayed the new dropdown in a separate native form. Device checks covered login, registration/change-password field targeting, both ways to cancel, masked entry, reveal, regeneration, sensitive clipboard and password history, verified KeePass selection, and the native MDBX save path. The same password was written to the new and confirmation fields; the old password stayed untouched. Registration without suggestions and login with suggestions enabled did not produce a generator row. The packaged Classical Chinese strings also inflated in the real RemoteViews.

| Edition | JVM tests | Distinct device methods |
| --- | ---: | ---: |
| Regular | 40 | 13 |
| F-Droid | 40 | 13 |

The real dropdown and masked dialog were reviewed in dark mode and at 1.5× font scale on a narrow light display. Earlier fixture failures are retained with the local QA logs. Those checks used a stale label, interacted with the UI before it settled, or started with another synthetic vault fixture still installed. No production account, browser, physical device, or signed release was used for this check.
