# Passkey sign-in appearance

Monica's authentication screen after credential selection now uses a stationary Material 3 Expressive shape while waiting for the user and a morphing shape while verifying or signing. The key, fingerprint and sign-in icons distinguish the states even with Reduce Animations enabled. The status is also given in text. Website, account and use count remain available in a scrollable layout, including at larger font sizes. The app's OLED preference applies to this window.

The system credential picker and biometric prompt are outside this screen. Selection, verification, cancellation, signing and credential storage were not changed.

## Verification

MuMu, Android 15 (API 35), x86_64 debug build; an isolated Android user with synthetic credentials. Frame comparisons confirmed that the idle emblem stayed still, both active phases changed shape, and the reduced-motion sign-in frame stayed still. At 1.8× font size in a 320 × 340 dp viewport the website, account and all three buttons remained reachable by scrolling.

Production activity tests verified Local and MDBX assertions against the original public key, visible progress during signing, lock invalidation, password-fallback dismissal and cancellation. Selected-entry tests covered showing the requested account, Back during lookup and deletion before signing. No physical fingerprint, live site or real account was used.
