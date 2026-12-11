# KeePass folder selection on the Passwords page · 1.0.335

The 1.0.334 release mapping (ID `1ec3bc7933564a77beb297952cb0c4388b7a27179cac7fcd7dc65f75ee410cdf`) resolves the reported exception to `KeePassPasswordNativeScope.initialGroup` → `KeePassMonicaPasswordStore.matchesScope` → `PasswordViewModel.filterNativeListRows` → the Passwords page. It was a folder **read** by a path-only selection. The stack cannot distinguish a missing path from an ambiguous one.

On the old list code, two synthetic KDBX fixtures each threw the same exception at the same three application methods. Two distinctly named folders both worked with valid paths before testing the obsolete selection. Two identically named folders worked by UUID before testing their shared path.

On MuMu (API 35, x86_64), both debug editions passed the following checks:

- Created two differently named folders through the native manager's Create folder dialog. Opening the Passwords page with the old path showed only the expected login. After renaming that folder, force-stopped the app and reopened the same file and saved selection in a different process. The page offered a return to that database, with neither login exposed. Selecting the original UUID showed the correct login even with an outdated path.
- Checked native folder shortcuts, counts and distinct keys in both fixtures, including an escaped slash and non-ASCII name. Missing, ambiguous and malformed selections returned no passwords; a missing or ambiguous destination rejected the save. File bytes stayed unchanged during these reads and rejected writes. Existing locked, read-only and competing-revision write checks passed.
- Each edition passed 17 JVM tests, 5 device storage methods and both phases of the device UI test. JVM coverage includes literal slash vs. nested paths, percent signs, and order-independent handling of collisions.

These were isolated test packages with synthetic data. No user file, physical OEM device or new minified release was tested. The original filename, folder names and precise source of the reporter's old selection are unknown.
