# Android passkey registration — [#206](https://github.com/Monica-Pass/Monica/issues/206)

Tested on MuMu, Android 15 / API 35, in an isolated user with a synthetic local vault. An independent native test RP with no network permission used the Android system credential chooser. The old provider for this check was the published ARM64 **1.0.334-26121012-97** APK (SHA-256 `955cc26da1dbb32f13df47dc85676227028fed69420e124e27c3a81a7d79b9cb`).

| Through the system chooser | Published 334 | Fixed ordinary Android build |
| --- | --- | --- |
| One request, one successful master-password verification | RP received one response; Monica’s dedicated passkey list had one row. No unsolicited second registration observed. | RP received one registration response. |
| Same account, new challenge, first credential explicitly in `excludeCredentials` | RP received a different credential; Monica showed **two** rows. | RP received an error. Provider tests also check the precise `InvalidStateError` and one unchanged row. |
| Request a fresh assertion using the first credential | The test RP verified its signature with the public key from the first response. | The test RP again verified the original signature key after the second request was refused. |

In a separate deletion step on 334, only the fixture credential just used to sign was deleted. One same-named row remained in Monica. Requesting **only the deleted ID** produced no signed assertion during observation; no terminal Android error was captured for that step. No user records were used or removed.

## Provider regression tests

The tests use real create/get Activity results, password verification, and Room. To exercise narrow lifecycle windows they deliberately delay a local write or briefly hold the result dispatcher. Those timing conditions are tests, not observations about the reporter’s device.

| Scenario | Pre-fix ordinary build | Fixed ordinary and F-Droid builds |
| --- | --- | --- |
| Dismiss password verification | Create stayed disabled with a spinner. | Create, bind and cancel work again; cancellation writes no row. |
| Recreate before verification completes | Requires fresh verification; creates once. | Same. |
| Recreate after verification with a pending save | Replacement offered Create again. | Caller receives cancellation, no second offer or row. |
| Finish after the local row is visible but before result delivery | The row was removed, yet diagnostics recorded `result_sent`. | No successful response, residual row or success event. |
| RP excludes an existing ID | Second registration succeeded. | Typed refusal; original key still signs. |
| Two independently permitted registrations for the same account | Distinct keys, both signatures verify. | Same. No deduplication by account or site. |

Both editions passed all six device scenarios, registration with and without PRF, a cold assertion with portable transfers, and 85 related JVM tests per edition. The ordinary pre-fix debug build also registered a credential before an in-place update to the fixed debug build: the updated provider verified its cold assertion without clearing the app. This was not a signed 334-to-335 release upgrade. An initial fixed-build test hit ActivityScenario’s unrepresentable transient lifecycle state; the final test waits for the caller’s result and still checks the button, typed error and row count.

**Limits:** This was a synthetic RP and real master-password verification. No OnePlus fingerprint sensor, PayPal production server or abrupt process kill was used. The reporter’s two logged results were 46.219 seconds apart; the export does not contain the request bodies or PayPal’s acceptance. The fixes address the reproduced Monica behavior, not a proven cause of those exact two registrations. An Android result is not a receipt from the RP.
