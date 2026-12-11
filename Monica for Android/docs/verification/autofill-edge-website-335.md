# Edge website matching in Android autofill (1.0.335)

In Edge 158.0.4370.56 on Android 15, the system autofill request for a local login form contained no origin on the focused field or its WebView. Android supplied the scheme and domain on Edge's native address bar, twelve levels into the window. Its text and autofill value were empty. The previous build opened the picker with the browser package and no website suggestions.

Monica prefers the origin reported for the focused document. If that is missing, a recognized browser's own visible address bar in the same window can identify a single web document. The fallback excludes edited address bars, conflicting addresses, nested documents and non-web schemes. Page text does not establish a website. If no address is available, the picker says so. In Edge's compatibility tree the HTML password role may also be missing. An unambiguous leading static registration or reset label can withhold a saved password; editable text and later links are not used for this check.

| Check | Regular and F-Droid results |
| --- | --- |
| Edge login, Monica accessibility service off | Opened the system form menu, selected Monica, verified the synthetic master password, and saw the current domain and the suggested website login in the picker. After selection the page confirmed both username and password. |
| Edge registration | Selecting the same saved login filled the username and left the new-password field empty. An intermediate build with only the domain fix filled both fields on the same fixture. |
| Native forms | System autofill filled the native login and left the new and confirmation passwords empty on registration. |
| JVM regression | 184 tests per edition, including framework structures on API 29 and 34, domain matching and conflicting or missing origin evidence. |

The device tests used the installed Edge browser in a temporary MuMu Android 15 user and synthetic loopback pages; nothing was submitted. The default autofill settings were used for honoring opt-outs. With strict opt-out handling enabled, Edge marked a container as excluding all descendants and Monica honored it. These results do not cover every Edge build, OEM or form without identifying metadata.
