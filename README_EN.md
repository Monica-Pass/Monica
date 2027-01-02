<h1 align="center">Monica Local Password Vault</h1>

<div align="center">

[中文](README.md) | **English** | [日本語](README_JA.md) | [Tiếng Việt](README_VI.md) | [Русский](README_RU.md) | [黑羽川](彩蛋语言备份/README_Nya.md)

<img src="image/themepng.png" alt="Monica App Icon" width="420" />

<p><strong>A local-first password vault that bridges Bitwarden and KeePass</strong></p>
<p>Android · Local Vault · TOTP · WebDAV Backup</p>

[![Android 8.0+](image/badges/android-8.svg)](#getting-started) [![Kotlin](image/badges/kotlin.svg)](#getting-started) [![GPL-3.0](https://ziadoua.github.io/m3-Markdown-Badges/badges/LicenceGPLv3/licencegplv32.svg)](LICENSE) [![Stars](https://m3-markdown-badges.vercel.app/stars/1/3/Monica-Pass/Monica)](https://github.com/Monica-Pass/Monica/stargazers) [![Issues](https://m3-markdown-badges.vercel.app/issues/1/2/Monica-Pass/Monica)](https://github.com/Monica-Pass/Monica/issues)

<a href="https://github.com/Monica-Pass/Monica/releases"><img src="image/badges/release.svg" alt="Release" height="24" /></a> <a href="https://github.com/Monica-Pass/Monica/releases"><img src="image/badges/downloads.svg" alt="Downloads" height="24" /></a>

<a href="https://t.me/+IZUDLL-vWOA1Y2U1"><img src="image/badges/telegram-monica.svg" alt="Telegram" height="24" /></a> <a href="https://qm.qq.com/q/2vTdTkHV3u"><img src="image/badges/qq-group.svg" alt="QQ 1087865010" height="24" /></a>

<p align="center">
  <a href="https://afdian.com/a/JoyinJoester"><img src="image/badges/afdian-joyinjoester.svg" alt="Afdian" height="24" /></a>
  <a href="https://ko-fi.com/joyinjoester"><img src="image/badges/kofi-support.svg" alt="Ko-fi" height="24" /></a>
  <a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW"><img src="image/badges/paypal-support.svg" alt="PayPal" height="24" /></a>
  <a href="https://liberapay.com/JoyinJoester"><img src="image/badges/liberapay-eur.svg" alt="Liberapay" height="24" /></a>
</p>

<a href="https://trendshift.io/repositories/27059"><img src="https://trendshift.io/api/badge/repositories/27059" alt="Monica | Trendshift" width="250" height="55" /></a>

[Documentation](https://monica-pass.github.io/MonicaDocs/) · [Sponsorship and support](#support) · [Get started](#getting-started) · [Passkeys](#passkeys) · [Development](#development) · [Community and support](#community) · [Acknowledgments and attribution](#credits) · [Contributors](#contributors)

</div>

Monica is a local password vault that aggregates **Bitwarden** and **KeePass**.
It is built around local-first storage and helps you manage passwords, 2FA, secure notes, and sensitive attachments on Android devices.

Website: https://monica-pass.github.io/MonicaDocs/

---

> [!IMPORTANT]
> **Android key environment and backups**: Before enabling or switching OMK / OhMyKeymint, replacing Keystore / KeyMint components, flashing a ROM, or migrating the system on a device that holds vault data, export an independent encrypted backup and verify restoration without overwriting the original vault. Knowing the master password or copying the app data directory alone does not guarantee that every historical record will remain decryptable after such changes.
>
> Version 1.0.331 adds an explicitly confirmed recovery path using the original master password: valid existing recovery material can restore the original MDK and encrypted configuration even when Android Keystore is unavailable. Normal use does not automatically switch backends, and original files and system aliases are retained. This cannot recreate permanently lost keys or prove recovery of hardware-bound or unmigrated historical data.
>
> If records are already unreadable, preserve the app data and recovery material. Avoid clearing app data, uninstalling the app, or regenerating keys. See [Android key environments and data recovery](Monica%20for%20Android/docs/security/keystore-environment.md) for details and limitations.

<a id="getting-started"></a>

## Getting started

1. Download the APK for your device from [Releases](https://github.com/Monica-Pass/Monica/releases). Most recent phones use `arm64-v8a`.
2. Install Monica on **Android 8.0 or later** and set a master password when you first open it. You can use a local vault without a cloud account.
3. For password autofill, open **Settings → Autofill & passkeys** in Monica and follow the prompts to enable the system autofill service.

### Vaults and sync

- **Local storage** — Manage logins, cards, identities, private notes and attachments, and generate TOTP codes.
- **Existing vaults** — Sync a Bitwarden account or open and edit KeePass (`.kdbx`) and Monica (`.mdbx`) databases directly.
- **Backups and transfers** — Back up data or sync remote vaults over WebDAV, or transfer data between paired devices on your local network. The standard edition also supports OneDrive and Google Drive.

<a id="passkeys"></a>

### Passkeys (Android 14 and later)

In Monica, open **Settings → Autofill & passkeys → Passkey and Password Settings** and enable Monica in the system settings. Start passkey creation or sign-in on a supported website or app, then select Monica when prompted.

**Xiaomi HyperOS compatibility** — Some older mainland China builds of HyperOS hide third-party credential providers or reset the selected provider. This affects third-party password managers including Monica. When you create a passkey or sign in, the system may show only Xiaomi’s password manager.

On December 17, 2026, Xiaomi began the [second HyperOS 4 beta rollout in mainland China (OS4.0.100.1)](https://www.sina.cn/news/detail/5377141408533680.html). This build supports passkey autofill from third-party password managers after authentication. Check for system updates and confirm that Monica is enabled after updating. Support for creating new passkeys also depends on the device, OS build and requesting app or browser.

If an older build still hides third-party providers, users with root access and a compatible framework can consult the community project [HyperMonica](https://github.com/Wuming155/HyperMonica).

---

## Android Focus

### Core capabilities

- Local vault for credential storage.
- Aggregated import/integration with KeePass and Bitwarden.
- Fast search by title, domain, and tags.
- Biometric unlock with Android system capability.
- Unified TOTP storage and generation.

### Implementation details

- UI: Jetpack Compose + Material 3 Expressive + Navigation Compose.
- Data: Room (`PasswordDatabase`) + DAO + Repository, with native KDBX and MDBX storage integrations.
- Concurrency: Kotlin Coroutines + Flow.
- Dependency wiring: explicit constructors, factories, and application entry points.
- Security: Android Keystore, EncryptedSharedPreferences, BiometricPrompt.
- Background tasks: WorkManager (`AutoBackupWorker`) for automatic WebDAV backup.
- Protocols and integrations: Retrofit + OkHttp (Bitwarden API), kotpass (KeePass), sardine-android (WebDAV).

### Security model

- Sensitive local fields use AES-256-GCM. Room storage uses field encryption; titles, websites, usernames and other metadata are not all guaranteed to be encrypted. This is not whole-database encryption.
- Local master-password verification and MDK password wrapping use PBKDF2-HMAC-SHA256 with 600,000 iterations. Historical 100,000-iteration credentials without KDF metadata upgrade only after successful original-password verification, preserving the MDK and record ciphertext. Local Argon2id markers and unknown parameters are rejected. Bitwarden, KDBX and MDBX retain their own formats and KDFs.
- Portable encrypted backups: compatible V1 uses PBKDF2-HMAC-SHA256 with 100,000 iterations; enhanced V2 uses 600,000. Backup formats are handled separately from local master-password protection.
- Master-password recovery requires security answers and fresh system device-credential confirmation (Android 11+). A one-use permit is revoked on cancel, background or lock. New answers use random salts and 600,000-iteration PBKDF2-HMAC-SHA256; legacy SHA-256 answers and backups remain readable, and attempt limits persist across navigation and process restarts.
- Bitwarden, KeePass, and MDBX use the encryption and key derivation rules of their own formats and configurations.
- Local protection: master password hash and security settings are managed locally.
- Local use needs no cloud account, but the app declares network permissions. Besides configured sync, backups and updates, website icons can send domains to Google S2, and breach checks send the first five hexadecimal SHA-1 characters to Pwned Passwords. Displaying a page or an automatic task can initiate requests.

---

<a id="support"></a>

## Sponsorship and support

If Monica helps your workflow, consider supporting development and security improvements.

<div align="center">
<a href="image/support_author.jpg"><img src="image/support_author.webp" alt="WeChat and Alipay donation QR codes" width="320"/></a>
<br/>
<sub>Scan with WeChat or Alipay</sub>
</div>

<br/>

<div align="center">
<a href="https://afdian.com/a/JoyinJoester"><img src="image/badges/en/pay-afdian.svg" alt="Donate via Afdian" height="48" /></a>&nbsp;&nbsp;
<a href="https://ko-fi.com/joyinjoester"><img src="image/badges/en/pay-kofi.svg" alt="Donate via Ko-fi" height="48" /></a>
<br />
<a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW"><img src="image/badges/en/pay-paypal.svg" alt="Donate via PayPal" height="48" /></a>&nbsp;&nbsp;
<a href="https://liberapay.com/JoyinJoester"><img src="image/badges/en/pay-liberapay.svg" alt="Donate via Liberapay" height="48" /></a>
</div>

Your support mainly funds:

- Security hardening and audits.

- Android UX and stability improvements.

- Cross-platform consistency and documentation maintenance.

---

<a id="development"></a>

## Developer Notes

### MDBX local database format

MDBX is Monica’s encrypted local vault format. It supports nested folders, attachments, commit history, conflict detection, deletion markers, snapshot recovery and Tiga security modes.

For client integration, see the [MDBX workspace README](mdbx/README.en.md), [client integration guide](mdbx/CLIENT_INTEGRATION_GUIDE.md) and [format specification](mdbx/docs/README.md).

### Project layers (current code layout)

- `takagi/ru/monica/ui`: Compose screens and components.
- `takagi/ru/monica/data`: Room entities, DAO, database migrations.
- `takagi/ru/monica/repository`: data access wrappers.
- `takagi/ru/monica/security`: encryption, key handling, authentication-related logic.
- `takagi/ru/monica/bitwarden`: API, crypto, mapper, sync, and viewmodel logic.
- `takagi/ru/monica/autofill_ng`: Autofill services and flows.
- `takagi/ru/monica/passkey`: Android 14+ credential provider implementation.
- `takagi/ru/monica/workers`: background tasks such as automatic WebDAV backup.
- `mdbx`: Rust workspace and client integration documents for Monica's MDBX local database format.

### Main components (verifiable in source)

- Android UI: Jetpack Compose, Material 3 Expressive, Navigation Compose.
- Data and state: Room, DataStore Preferences, ViewModel.
- Security: Android Keystore, EncryptedSharedPreferences, BiometricPrompt.
- Network and protocol: Retrofit, OkHttp, Kotlinx Serialization.
- Sync and ecosystem: sardine-android (WebDAV), kotpass (KeePass), Bitwarden API integration.
- Async and jobs: Coroutines, Flow, WorkManager.
- Additional capabilities: CameraX + ZXing (QR scan), Credentials API (Passkey).

### Build and contribution

The table describes the current development checkout. It does not imply that these versions are in the latest published APK.

| Component | Current source configuration |
| --- | --- |
| Build JDK / Java and Kotlin bytecode | JDK 17 / target 11 |
| Android SDK | compile 37 · target 34 · minimum 26 (Android 8.0) |
| Gradle Wrapper / Android Gradle Plugin | 9.7.0 / 9.3.1 |
| Kotlin / KSP | 2.4.21 / 2.3.13 |
| Compose BOM | 2026.09.00 |
| Material 3 Expressive | 1.5.0-rc01, pinned separately from the BOM |
| Room / Navigation Compose | 2.8.5 / 2.10.2 |
| Lifecycle Runtime and ViewModel | 2.11.0 |
| DataStore / WorkManager / CameraX | 1.3.0 / 2.12.0 / 1.6.2 |

Use an Android Studio version compatible with the configured AGP, or the Gradle Wrapper from the command line. Install SDK Platform 37, an Android NDK, Rust, and `cargo-ndk`; JNI libraries are built from source.

Version sources: [version catalog](Monica%20for%20Android/gradle/libs.versions.toml), [Gradle Wrapper](Monica%20for%20Android/gradle/wrapper/gradle-wrapper.properties), and [app build configuration](Monica%20for%20Android/app/build.gradle). Setup details: [Android build guide](Monica%20for%20Android/README.md).

```bash
cd "Monica for Android"
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
# Prepare the application and instrumentation APKs for an x86_64 emulator:
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -PincludeX86TestAbi
```

Run these commands from the Android project directory after entering it from the repository root. In Windows PowerShell, use `./gradlew.bat`. Default APK builds target ARM; the last command adds x86_64 and prepares test APKs without running device tests.

Contributions via Issues and PRs are welcome.

---

<a id="community"></a>

## Community and support

Join the conversation on Telegram or QQ. Use GitHub Issues for bug reports and feature requests.

[![Join the Telegram group](https://ziadoua.github.io/m3-Markdown-Badges/badges/Telegram/telegram2.svg)](https://t.me/+IZUDLL-vWOA1Y2U1) [![Join QQ group 1087865010](image/badges/qq-community.svg)](https://qm.qq.com/q/2vTdTkHV3u) [![Report a bug or request a feature on GitHub](https://ziadoua.github.io/m3-Markdown-Badges/badges/Github/github2.svg)](https://github.com/Monica-Pass/Monica/issues) [![Sponsor Monica](https://ziadoua.github.io/m3-Markdown-Badges/badges/Sponsor/sponsor2.svg)](#support)

### F-Droid packaging and contact

For F-Droid metadata or packaging questions, email:

[![Send email](https://ziadoua.github.io/m3-Markdown-Badges/badges/Mail/mail2.svg) joyin8888@foxmail.com](mailto:joyin8888@foxmail.com)

**Friend Links** · [Linux.do](https://linux.do) · [TinadecOffice](https://github.com/Tinadec/TinadecOffice)

---

<a id="credits"></a>

## Acknowledgments and attribution

Monica's design, compatibility work, and several feature directions have been inspired and supported by the following projects and software:

| Project | Reference and use | License / source |
| --- | --- | --- |
| [Keyguard](https://github.com/AChep/keyguard-app) | reference for Android password manager interaction design and UX. | [All Rights Reserved](https://github.com/AChep/keyguard-app/blob/master/LICENSE) |
| [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) | inspiration for the Android vault scrollbar style. | [Proprietary License](https://github.com/PixelPlayerHQ/PixelPlayer/blob/master/LICENSE) |
| [Bitwarden](https://bitwarden.com/) | an important reference for the open-source password management ecosystem, vault model, and sync capabilities. | Clients: [GPL-3.0](https://github.com/bitwarden/clients/blob/main/LICENSE.txt); Server: [AGPL-3.0](https://github.com/bitwarden/server/blob/main/LICENSE.txt); Some components: [Bitwarden License](https://github.com/bitwarden/clients/blob/main/LICENSE_BITWARDEN.txt) |
| [KeePass](https://keepass.info/) | a foundational influence for the local vault philosophy and `.kdbx` ecosystem compatibility. | [GPL-2.0-or-later](https://keepass.info/help/v2/license.html) |
| [Stratum Auth](https://github.com/stratumauth/app) | Authenticator icons from v1.4.0: icons / extraicons. | GPL-3.0 · [v1.4.0](https://github.com/stratumauth/app/releases/tag/v1.4.0) · [icons](https://github.com/stratumauth/app/tree/v1.4.0/icons) / [extraicons](https://github.com/stratumauth/app/tree/v1.4.0/extraicons) |
| [Steam Desktop Authenticator](https://github.com/Jessecar96/SteamDesktopAuthenticator) | reference for Steam maFile format, Steam Guard, and trade confirmation compatibility. | [MIT](https://github.com/Jessecar96/SteamDesktopAuthenticator/blob/master/LICENSE) |
| [steamguard-cli](https://github.com/dyc3/steamguard-cli) | reference for Steam Guard login, authenticator transfer, and confirmation protocol implementation. | [GPL-3.0](https://github.com/dyc3/steamguard-cli/blob/master/LICENSE) |
| [AnotherVaporAuth](https://github.com/freefrank/AnotherVaporAuth) | reference for Steam mobile authenticator, login approval, and confirmation UX. | [MIT](https://github.com/freefrank/AnotherVaporAuth/blob/main/LICENSE) |
| [SVG Credit Card & Payment Icons](https://github.com/aaronfagan/svg-credit-card-payment-icons) | Bank card and payment icons. | [Apache-2.0](https://github.com/aaronfagan/svg-credit-card-payment-icons/blob/main/LICENSE) |
| [HyperPasskey](https://github.com/Howard20181/HyperPasskey) | Parts of the optional HyperOS hooks. | [GPL-3.0](Monica%20for%20Android/app/src/main/assets/licenses/HyperPasskey-GPL-3.0.txt) · [Attribution](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [CredentialProviderManager](https://github.com/dingwen07/CredentialProviderManager) | Credential-provider and system-settings diagnostics reference. | GPL-3.0 · [Attribution](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [password-manager-switch](https://github.com/cr-zhichen/password-manager-switch) | Shizuku default password manager settings logic. | [MIT](Monica%20for%20Android/app/src/main/assets/licenses/password-manager-switch.txt) |
| [ImageToolbox](https://github.com/T8RIN/ImageToolbox) | Filled slider track and floral thumb, adapted from T8RIN. | [Apache-2.0](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox-Apache-2.0.txt) · [Attribution](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox.txt) |

Brand names and logos remain the property of their respective owners.

### License

Copyright (c) 2025 JoyinJoester

Monica is released under [GNU General Public License v3.0](LICENSE).

---

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=Monica-Pass/Monica&type=Date)](https://star-history.com/#Monica-Pass/Monica&Date)

[Trendshift](https://trendshift.io/repositories/27059)

<a id="contributors"></a>

## Contributors

Thank you to everyone contributing code, translations, testing, reports and documentation.

<p align="center">
  <img src=".github/assets/contributor-flag.svg" alt="Contributors" width="660" />
</p>

GitHub contributor accounts from the main Monica and F-Droid repositories, with duplicate accounts listed once.

<!-- contributors:start -->
<table align="center">
<tbody>
<tr>
  <td align="center"><a href="https://github.com/JoyinJoester"><img src="https://avatars.githubusercontent.com/u/87232423?v=4&amp;s=96" width="64" height="64" alt="JoyinJoester" /><br /><sub><b>JoyinJoester</b></sub></a></td>
  <td align="center"><a href="https://github.com/Junyxor"><img src="https://avatars.githubusercontent.com/u/130233273?v=4&amp;s=96" width="64" height="64" alt="Junyxor" /><br /><sub><b>Junyxor</b></sub></a></td>
  <td align="center"><a href="https://github.com/aiguozhi123456"><img src="https://avatars.githubusercontent.com/u/126325311?v=4&amp;s=96" width="64" height="64" alt="aiguozhi123456" /><br /><sub><b>aiguozhi123456</b></sub></a></td>
  <td align="center"><a href="https://github.com/Mrmiaomrzh"><img src="https://avatars.githubusercontent.com/u/189438881?v=4&amp;s=96" width="64" height="64" alt="Mrmiaomrzh" /><br /><sub><b>Mrmiaomrzh</b></sub></a></td>
  <td align="center"><a href="https://github.com/Chaniug"><img src="https://avatars.githubusercontent.com/u/35595273?v=4&amp;s=96" width="64" height="64" alt="Chaniug" /><br /><sub><b>Chaniug</b></sub></a></td>
  <td align="center"><a href="https://github.com/claude"><img src="https://avatars.githubusercontent.com/u/81847?v=4&amp;s=96" width="64" height="64" alt="claude" /><br /><sub><b>claude</b></sub></a></td>
  <td align="center"><a href="https://github.com/buzhidao10068"><img src="https://avatars.githubusercontent.com/u/200157145?v=4&amp;s=96" width="64" height="64" alt="buzhidao10068" /><br /><sub><b>buzhidao10068</b></sub></a></td>
  <td align="center"><a href="https://github.com/tommynok"><img src="https://avatars.githubusercontent.com/u/69355171?v=4&amp;s=96" width="64" height="64" alt="tommynok" /><br /><sub><b>tommynok</b></sub></a></td>
</tr>
<tr>
  <td align="center"><a href="https://github.com/qisumi"><img src="https://avatars.githubusercontent.com/u/29310111?v=4&amp;s=96" width="64" height="64" alt="qisumi" /><br /><sub><b>qisumi</b></sub></a></td>
  <td align="center"><a href="https://github.com/1parado"><img src="https://avatars.githubusercontent.com/u/98088789?v=4&amp;s=96" width="64" height="64" alt="1parado" /><br /><sub><b>1parado</b></sub></a></td>
  <td align="center"><a href="https://github.com/XMZO"><img src="https://avatars.githubusercontent.com/u/50775621?v=4&amp;s=96" width="64" height="64" alt="XMZO" /><br /><sub><b>XMZO</b></sub></a></td>
  <td align="center"><a href="https://github.com/wzcv"><img src="https://avatars.githubusercontent.com/u/16702445?v=4&amp;s=96" width="64" height="64" alt="wzcv" /><br /><sub><b>wzcv</b></sub></a></td>
  <td align="center"><a href="https://github.com/wan-ans"><img src="https://avatars.githubusercontent.com/u/104829459?v=4&amp;s=96" width="64" height="64" alt="wan-ans" /><br /><sub><b>wan-ans</b></sub></a></td>
</tr>
</tbody>
</table>
<!-- contributors:end -->

Full contribution history：[Monica](https://github.com/Monica-Pass/Monica/graphs/contributors) · [F-Droid](https://github.com/Monica-Pass/Monica-Fdroid/graphs/contributors)
