# Android system autofill: form corpus, 1.0.335

Tested December 11–12, 2026, on MuMu Android 15 (API 35). The device comparison used local forms in Android System WebView 110.0.5481.154.1, the system autofill service, ordinary selection/verification, and four synthetic vault records. A separate Chrome 158.0.8127.42 run used a loopback checkout with Chrome configured to use Android's provider. No external website received form data.

| On the original 59 scored scenarios | Correct | Missing | Wrong value | Wrong target | Correct / written |
| --- | ---: | ---: | ---: | ---: | ---: |
| Original signed Monica 1.0.335-26121012-01 | 72 | 40 | 2 | 18 | 72/92 |
| Original AutofillLab 0.2.0 | 101 | 13 | 0 | 0 | 101/101 |
| Updated Monica, ordinary edition | 103 | 11 | 0 | 0 | 103/103 |

The first two rows are the original paired measurement. The last uses the same fixtures, expected values, focus and scoring rules. The test driver was updated to recognize the current menu labels and picker tabs with counts. These are observed workflows: the original driver did not finish selecting an identity in some cases. The totals do not isolate a classifier-only improvement. On the pre-fix QA build a separate check with the updated selector confirmed 1/4 for a split card number, 1/7 at checkout, a spurious security-code write and a login suggestion for split phone fields. Two supplemental pre-fix picker observations lost their UI handles and were not scored.

- Four weakly labeled logins (D01–03, D25): all eight fields filled. Conflicting types, duplicate account roles and eight single-character password cells stayed empty. A 21-character password filled a 21-character field; an eight-character field accepted neither a prefix nor a partial login beside it.
- A bound code filled all six one-character inputs and the standalone masked code input. Incomplete and duplicate code groups stayed empty. Four card-number inputs plus expiry month, year and security code filled 7/7. The six-code and four-card fixtures each received one input/change event per filled field.
- A selected identity filled separate phone components, street/postal code and distinct passport, license and social-security fields. The fixed picker opened a usable source without a manual tab switch. Missing values were not substituted across document types.

Of the 11 missing targets, three belong to two deliberately undersized password scenarios (the whole login is withheld), two were cleared by the page after it received input/change, and six requested values were not supplied as distinct fields: three cardholder name parts, a full identity name and the generic ID in two forms. A blank field counts as missing, never as a successful write.

Both editions passed 221 targeted JVM test executions, plus a 34-test follow-up (some overlap) covering dropdown and inline selection and the code-only callback on API 29/34. An outdated source assertion failed on the first follow-up; the final checks require the code callback to carry no precomputed value or direct dataset.

Both editions passed the final six Android workflows: native login, selecting an account on native registration without overwriting new passwords, four fields in the independent Chrome checkout without accessibility or submission, saving a typed web login and registration after their forms disappeared, and cancelling a locked save without a write. The two web saves confirm the actual Android SaveUI, the reviewed entry, and both decrypted values read back from the database. Earlier test runs waited for a saved-login suggestion on registration, restored the old keyboard while opening the form, or missed the submitted state underneath the system sheet. The final fixture uses a controlled IME, reports the page's own submit transition to the test, and clicks the actual system Save action.

Open/closed Shadow DOM and the two iframe focus probes did not establish focus and were excluded. The no-input widget and placeholder iframe were not scored. The 67-entry source ledger also contains public-entry checks and proxies, not 67 real website/app passes. No retail Android device, production vault, all-browser claim, Release/R8 build or floating-window implementation is part of these results.

[Per-scenario results](autofill-form-corpus-335.csv): the three counts columns show correct / missing / wrong value / wrong target. Excluded rows have no scores.
