# Android 17 target SDK verification · 1.0.335

Both Android distributions use compile and target SDK 37 with minimum SDK 26. Tests used isolated application IDs, a test certificate, synthetic records and no production accounts.

An API 37 x86_64 AVD was necessary because the available MuMu and shared AVD run API 35 and 32. Both obfuscated variants were installed over their matching 1.0.334 target 34 builds on the same device with data retained. Both accepted the old master password, displayed the original credential, saved an edit and a new login, rejected an incorrect archive password and restored one entry from the pre-upgrade encrypted backup. A new process could read the original, edited and new values. Detail and back navigation also passed at 2560 × 1680. The AVD was reset to its original display size. F-Droid required disabling KSP incremental processing for this local cross-drive build.

Each final debug build passed 60 JVM cases. The API 37 rerun passed 34 checks per edition across startup, separate Bitwarden endpoints, local network permission rejection and grant, WebDAV, nearby sync and navigation. Two more backup dialog checks per edition passed with a test package identifier override. Earlier coverage included target 34 debug data, credential provider, autofill, keyboard, layout and simulated Bitwarden. MuMu API 35 reruns passed 12 navigation and 5 WebDAV checks per edition. The rounds overlap and should not be added together.

All ten merged native libraries per edition and ABI (arm64-v8a and x86_64) had ELF LOAD alignment of at least 16384 bytes. Both x86_64 debug and R8 packages passed zipalign -c -P 16 4 and ELF checks. The upgrade AVD used 4096-byte pages. These checks alone do not establish 16 KB runtime behavior. Physical device, production signing and live self-hosted service compatibility remain outside this test.

| Test build | SHA-256 |
| --- | --- |
| main Old R8 | `2be683ab708dd73538e05aef758cc60e301df7d6903e6384317284dc23ef7fc2` |
| main New R8 | `d72893a28c642d227fccd49e08655b6196cee769d214772a6a88e72b85f15bcf` |
| main Debug | `5db8ea49494e2076613a21b10e2b1860347669fea2306949172819dc3dd7b461` |
| fd Old R8 | `0cfc1426f5e4888479105b1dc148745774c31fdd9a5dcd30d7fb709a2d66736d` |
| fd New R8 | `7d1bc3800923f601b5b587db9e95e9cb50223290e1b91f812975829dc031256c` |
| fd Debug | `5e5b710e32238881ddd81701f3809b579e000ff2a86b580b6b2c69142d166d11` |

Test signing certificate SHA-256 `6e1c4c795d062b74c28c3d4fa13833a71deef19f6501e917ee6b3df60797a4b0`.
