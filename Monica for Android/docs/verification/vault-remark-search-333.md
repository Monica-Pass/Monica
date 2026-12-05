# Android 1.0.333: search saved item and account remarks

The password editor stores a per-account remark in the validated credential group’s `note` field. A record can therefore have an empty `PasswordEntry.notes` even when its editor shows a remark. On the previous build a local password created through the editor was found by its remark on Passwords but not in the vault overview. An encrypted export of this synthetic record confirmed the field location. A first change that searched only record-level remarks still missed the same record, on both the small and large test databases.

Vault search now checks item remarks and the decoded account remark before grouping sibling passwords. The ordinary vault list and recycle bin also match the account remark. The lookup is batched and scoped to candidate passwords; it does not search the entire credential JSON, password value or arbitrary custom fields. The overview’s native metadata index and pin/copy pickers do not receive remarks. The Notes page checks an imported record’s separate remark as well as its body and tags. There is no schema change.

## MuMu reproduction and verification

Android 15 / API 35, x86_64, isolated Android user, synthetic data only. Both editions ran with R8 and resource shrinking enabled, using test package identities and a test signature. ADB drove the real app screens. The standard edition kept the same data through the upgrade. F-Droid used the same seven active test types plus 515 distinct note rows (522 active items, above the 512-row native index threshold).

| Search surface | Observation |
| --- | --- |
| Vault overview | A word unique to each of the seven remarks returned only the expected password, authenticator, passkey, card, document, address or note. An unrelated word and a substring of the password value returned no test row. |
| Vault → View all items | The editor-created account remark and the billing address remark each returned only their own record. An unrelated word returned no test row. |
| Passwords | The original editor-created account remark still found the password. |
| Notes | Separate remark and body each found the note. On the previous build only the body did. |
| Recycle bin | The test password was soft-deleted through the app. On the intermediate F-Droid build it was visible by title but absent by account remark; both final builds found it by that remark. |

On the standard pre-fix package, the standalone authenticator, passkey and wallet (card, document, address) searches already found their corresponding remarks. The focused JVM suites cover conflicting account metadata, a secondary account in a grouped project, locked sources and search scope, pin/copy exclusions, native metadata and notes projections. Device searches used the local vault; they do not establish physical-device, remote-vault or Google transfer behavior. This change does not alter passkey registration, assertion, import or export.

| Edition | JVM tests | Final UI queries | Tested APK SHA-256 |
| --- | ---: | ---: | --- |
| Standard | 22 | 19 | `b5457b9d74cfe304e4ed5679d0d3ca03450423701dceec7eb3d3dfb5089b6246` |
| F-Droid | 22 | 19 | `bdf408776536c34f27c58accca6bcbacbf1d2c3865e02ee161eb1ae5adf7fa62` |
