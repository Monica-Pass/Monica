# Alook/XWalk autofill compatibility (#195)

[Issue #195](https://github.com/Monica-Pass/Monica/issues/195) and [PR #194](https://github.com/Monica-Pass/Monica/pull/194) by keweiya identified incomplete HTML attributes on Alook 11.8. Monica now ignores individual missing entries, names, values and native hints. Valid fields on the same node and elsewhere in the form still participate in matching. Empty HTML values retain their semantics, including an explicitly detached `form=""`. The request's error, cancellation, authentication and origin policies are unchanged.

Verified for the standard and F-Droid 1.0.333 debug builds on MuMu (Android 15, API 35, x86_64), in a separate user with synthetic credentials:

- The previous build of each edition, with the new test form, logged an autofill request `NullPointerException` and displayed no matching suggestion. Both fields remained empty.
- Each fixed build passed four framework flows: login with incomplete attributes and hints alongside a search box; computed HTML hints without labels; a WebView login whose DOM receives the values; and an ordinary native login. In the first case both credentials matched exactly and the search field remained empty.
- Each edition passed 142 JVM test cases, including parser tests on API 29 and 34 with a null list entry, missing names/values, null native hints, uppercase HTML keys, a search field and a detached form field.
- Early device runs exposed two fixture limitations: WebView 110 omitted the origin for a page loaded with a synthetic base URL, and coordinate taps sometimes missed a moving suggestion. The final run serves the ordinary HTTPS login page from the test APK and selects the system suggestion by its accessible click action. All four passed together in each edition; these fixture changes do not supply a domain to the production parser.

The emulator modeled the reported provider metadata; the Alook binary on Android 17 / HyperOS 4 was not independently tested.
