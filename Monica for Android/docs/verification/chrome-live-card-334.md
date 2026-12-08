# Notification card autofill follow-up (1.0.334)

## Reported route and change

The user identified Chrome, the live-notification entry, an OEM floating window, and an accessibility service that was disabled or possibly disconnected. The screenshot alone did not establish a card classifier failure.

A notification opens the picker without Android's framework authentication callback. Returning values to the originating controls from that entry requires the connected accessibility service and the captured, still-current destination. Ordinary framework suggestions do not require accessibility.

When a compatible card/document/address is selected from a live notification without an available direct channel, the existing copy dialog now provides **Return to form** and explains selecting another input before choosing Monica from system suggestions. This action closes the picker and releases the notification request; it does not retain selected field values, enable a service, or claim to fill immediately. Existing copy and accessibility-settings actions remain. Both editions include translations in all 22 existing live-notification resource configurations.

The first implementation only closed the picker. Its end-to-end test showed that tapping the already-focused field did not reopen suggestions. The action was renamed from “Use system autofill” to “Return to form,” and explicit focus-change guidance was added. The native test follows that real route and checks empty fields before the subsequent selection, correct values afterward, and accessibility remaining unavailable throughout.

## Chrome verification setup

MuMu Android 15 / API 35, x86_64, isolated Monica package names and synthetic vault entries. Chrome 158.0.8127.107 was installed for this task from the existing public AVD's application APKs, without copying browser data. The original default browser was not changed. The public AVD was not used for execution.

The test Chrome initially selected **Autofill with Google**. After observing that setting, the task-owned installation was changed to **Autofill using another service** through its normal settings and restart confirmation. This is a test prerequisite, not evidence of the setting on the user's phone. A normal fixture subsequently produced and completed a real Monica notification fill on both editions.

The payment fixture is served only on device loopback. It contains `cc-number`, `cc-exp`, `cc-csc`, and `cc-name` fields. JavaScript reports equality flags and input positions to that local server; it never writes a field value or calls a fill API. The actual Android touch opens framework suggestions or the real notification, the normal master-password UI verifies access, and the picker performs the fill. Assertions require all four flags and zero form submissions. All values are synthetic.

Chrome did not expose its web accessibility subtree to this UiAutomation connection with the Monica accessibility service disabled. The fixture therefore reports layout geometry for a real injected touch; Android's native candidate/picker UI and all output assertions remain unchanged. The measured viewport must match the Chrome window. This test locator does not change production accessibility or classification logic.

## Regression evidence

See `chrome-live-card-334-results.json` for final build hashes, test outcomes, and retained earlier failures. The native matrix covers disabled-service explanation, disabled-service return to framework fill, direct notification card fill, cancellation and one-shot token replay, replaced forms, authorization checked before each field, screen-off revocation, copy without accessibility, and ordinary fill with live notifications disabled.

| Verification | Ordinary | F-Droid |
| --- | --- | --- |
| Autofill JVM scope | 485 passed | 487 passed |
| Native device matrix | 9 distinct methods passed | 9 distinct methods passed |
| Chrome: framework, notification-to-framework, direct notification | 3 distinct methods passed | 3 distinct methods passed |
| Final return-to-framework test, font scale 1.0 / 1.5 | Both passed | Both passed |

Each edition has 12 distinct passing device methods, with the font checks repeating one method. There were no skipped, failed, or errored cases in the reported JVM scope. Final builds completed in 86.704 seconds (ordinary) and 73.841 seconds (F-Droid). The final fixture-only change uses the target EditText click action after returning; both font sizes passed against those final test APKs. The earlier native matrix and Chrome runs used the same production APK hashes. F-Droid metadata and all six release-validator tests passed.

The 1.5-font-scale dialog screenshots were inspected for both editions: the explanation and return button fit, and lower copy actions remain within the scrollable content. A direct Chrome fill screenshot shows all four synthetic values and flags 15. The framework-return screenshot caught the picker exit transition and is not evidence of the final Chrome visual state; field equality and zero submissions are established by the independent page assertions.

Earlier failures are retained: the old version lacked a return action; the initial return implementation did not re-trigger suggestions on the same focused field; Chrome's first-run notification prompt blocked a run; subsequent runs lacked a web accessibility subtree; and a Google-provider run did not produce a Monica notification. A 1.5-font-scale native invocation returned to the form but a coordinate click left the original field focused; the test was changed to invoke the target EditText click action. A user-interrupted build has no successful completion receipt. No failed or zero-test invocation is counted as passing.

## Official-client comparison and limits

Read-only comparison against `bitwarden/android` commit `1862658f0766728c3ff9fae66ab022beb80b764d` found `BitwardenAccessibilityProcessorImpl.handleAttemptFill` returns unless `cipherView.login` exists and fills username/password; its framework parser has separate Card and Identity handling. This is source evidence only. The official APK was downloaded and hash-checked but never installed or run; there is no comparative usability benchmark.

This follow-up does not establish OEM floating-window behavior, physical-device behavior, every Chrome/site variant, release/R8 behavior, or a general “better than Bitwarden” result. MuMu did not advertise freeform support and its relevant global flags were off; no OEM small-window equivalence is claimed. The earlier 16 website scenarios per edition remain separately documented in `session-functional-review-334.md`; they are not represented as real Chrome runs here. No real account, bank card, payment, or cloud endpoint was used.

Type 7/COSE and sealed-document compatibility, the specific user's 31-entry Google QR failure, and a separate Claude redesign of autofill settings are not completed by this change.

## Delivery and storage

Both editions retain the accepted design. Root bilingual release notes, local next-version notes, and applicable F-Droid 42 summaries describe the fallback. No issue or PR is newly closed by this follow-up.

Raw failures and necessary sources/build results were preserved. Task-owned device packages and obsolete downloaded APKs were removed, original settings/users restored, and both emulators kept running. No APK is delivered and no release or tag is created.
