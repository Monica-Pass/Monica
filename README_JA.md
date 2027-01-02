<h1 align="center">Monica ローカルパスワード保管庫</h1>

<div align="center">

[中文](README.md) | [English](README_EN.md) | **日本語** | [Tiếng Việt](README_VI.md) | [Русский](README_RU.md) | [黑羽川](彩蛋语言备份/README_Nya.md)

<img src="image/themepng.png" alt="Monica App Icon" width="420" />

<p><strong>Bitwarden と KeePass をつなぐローカル優先のパスワード保管庫</strong></p>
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

[ドキュメント](https://monica-pass.github.io/MonicaDocs/) · [寄付・支援](#support) · [はじめに](#getting-started) · [パスキー](#passkeys) · [開発ガイド](#development) · [コミュニティとサポート](#community) · [謝辞と出典](#credits) · [貢献者](#contributors)

</div>

Monica は **Bitwarden** と **KeePass** を統合するローカルパスワード保管庫です。
ローカル優先の保存を中心に、Android 端末でパスワード、2FA、セキュアノート、添付ファイルを一元管理できます。

サイト: https://monica-pass.github.io/MonicaDocs/

---

<a id="getting-started"></a>

## はじめに

1. [Releases](https://github.com/Monica-Pass/Monica/releases) から端末に合う APK をダウンロードします。最近のスマートフォンの多くは `arm64-v8a` に対応しています。
2. **Android 8.0 以降**の端末にインストールし、初回起動時にマスターパスワードを設定します。ローカルでの利用にクラウドアカウントは不要です。
3. パスワードを自動入力するには、Monica の **設定 → 自動入力とパスキー** からシステムの自動入力サービスを有効にします。

### 保管庫と同期

- ログイン情報、カード、個人情報、メモ、添付ファイルを端末で管理し、TOTP コードを生成できます。
- Bitwarden アカウントと同期したり、KeePass（`.kdbx`）や Monica（`.mdbx`）のデータベースを直接開いて編集したりできます。
- WebDAV でのバックアップやリモート保管庫の同期、ペアリング済み端末間の LAN 転送に対応しています。通常版では OneDrive と Google ドライブも利用できます。

<a id="passkeys"></a>

### パスキー（Android 14 以降）

Monica の **設定 → 自動入力とパスキー → パスキーとパスワード設定** からシステム設定を開き、Monica を有効にします。対応するサイトやアプリでパスキーの作成またはログインを開始し、選択画面で Monica を選びます。

**Xiaomi HyperOS との互換性**　一部の旧バージョンの中国本土向け HyperOS では、Monica を含むサードパーティの認証情報プロバイダが非表示になったり、選択がリセットされたりします。その場合、パスキー作成時やログイン時に Xiaomi のパスワードマネージャーだけが表示されることがあります。

2026 年 12 月 17 日に配信が始まった[中国本土向け HyperOS 4 第 2 期ベータ版（OS4.0.100.1）](https://www.sina.cn/news/detail/5377141408533680.html) では、本人確認後にサードパーティのパスワードマネージャーからパスキーを自動入力できます。システムの更新後、Monica が有効か確認してください。新しいパスキーを作成できるかどうかは、機種、OS のバージョン、アプリやブラウザによっても異なります。

旧バージョンでプロバイダを選べない場合、root 権限と対応フレームワークを備えた端末では、コミュニティ製の [HyperMonica](https://github.com/Wuming155/HyperMonica) も選択肢です。

---

## Android 重点

### 主な機能
- ローカル Vault による資格情報保管。
- KeePass / Bitwarden との統合インポート。
- タイトル・ドメイン・タグでの高速検索。
- Android の生体認証によるロック解除。
- TOTP の一元保存と生成。

### 実装ポイント
- UI: Jetpack Compose + Material 3 + Navigation Compose。
- データ層: Room（`PasswordDatabase`）+ DAO + Repository。
- 非同期: Kotlin Coroutines + Flow。
- 依存関係: Repository と Factory を手動で組み立て、必要なオブジェクトを渡します。
- セキュリティ: Android Keystore、EncryptedSharedPreferences、BiometricPrompt。
- バックグラウンド処理: WorkManager（`AutoBackupWorker`）で WebDAV 自動バックアップ。
- プロトコル/連携: Retrofit + OkHttp（Bitwarden API）、kotpass（KeePass）、sardine-android（WebDAV）。

### セキュリティモデル
- ローカルの機密フィールドには AES-256-GCM を使用します。Room はフィールド単位の暗号化であり、タイトル、URL、ユーザー名などのメタデータがすべて暗号化されるわけではありません。データベース全体の暗号化ではありません。
- ローカルのマスターパスワード検証と MDK のパスワード保護には PBKDF2-HMAC-SHA256 を 600,000 回使用します。KDF メタデータのない旧 100,000 回形式は、元のパスワード検証後に MDK とレコードの暗号文を維持して更新します。ローカルの Argon2id マーカーと未知のパラメータは拒否します。Bitwarden、KDBX、MDBX はそれぞれの形式と KDF に従います。
- 持ち運び可能な暗号化バックアップ：互換 V1 は PBKDF2-HMAC-SHA256 を 100,000 回、強化 V2 は 600,000 回使用します。バックアップ形式とローカルのマスターパスワード保護は別々に扱います。
- Bitwarden、KeePass/KDBX、MDBX はそれぞれの形式と暗号・KDF の規則に従います。上記は保管庫全体に共通する暗号方式や単一の KDF を意味しません。
- ローカル保護: マスターパスワードのハッシュと安全設定は端末内で管理。
- ローカル利用にクラウドアカウントは不要ですが、アプリはネットワーク権限を持ちます。同期・バックアップ・更新に加え、サイトアイコンは Google S2 にドメインを、漏洩チェックは Pwned Passwords に SHA-1 の先頭 5 桁を送る場合があります。画面表示や自動処理でも通信します。

---

<a id="support"></a>

## 寄付・支援

Monica が役に立った場合は、継続開発とセキュリティ強化への支援をご検討ください。

<div align="center">
<a href="image/support_author.jpg"><img src="image/support_author.webp" alt="WeChat・Alipay の寄付用QRコード" width="320"/></a>
<br/>
<sub>WeChat / Alipay で支援</sub>
</div>

<br/>

<div align="center">
<a href="https://afdian.com/a/JoyinJoester"><img src="image/badges/ja/pay-afdian.svg" alt="Afdianで支援" height="48" /></a>&nbsp;&nbsp;
<a href="https://ko-fi.com/joyinjoester"><img src="image/badges/ja/pay-kofi.svg" alt="Ko-fiで支援" height="48" /></a>
<br />
<a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW"><img src="image/badges/ja/pay-paypal.svg" alt="PayPalで支援" height="48" /></a>&nbsp;&nbsp;
<a href="https://liberapay.com/JoyinJoester"><img src="image/badges/ja/pay-liberapay.svg" alt="Liberapayで支援" height="48" /></a>
</div>

支援金の主な用途:

- セキュリティ強化と監査。

- Android UX と安定性改善。

- クロスプラットフォーム整合性とドキュメント整備。

---

<a id="development"></a>

## 開発者向け情報

### MDBX ローカルデータベース形式

MDBX は Monica の暗号化されたローカル保管庫の形式です。フォルダの階層化、添付ファイル、コミット履歴、競合検出、削除マーカー、スナップショットからの復元、Tiga セキュリティモードに対応しています。

他のクライアントへの組み込みについては、[MDBX の概要](mdbx/README.en.md)、[クライアント統合ガイド](mdbx/CLIENT_INTEGRATION_GUIDE.md)、[形式仕様](mdbx/docs/README.md)をご覧ください。

### プロジェクト層（現行コード）

以下の Kotlin/Java パッケージは `Monica for Android/app/src/main/java/` を基準とします。

- `takagi/ru/monica/ui`: Compose 画面とコンポーネント。
- `takagi/ru/monica/data`: Room エンティティ、DAO、DB マイグレーション。
- `takagi/ru/monica/repository`: データアクセスのラッパー。
- `takagi/ru/monica/security`: 暗号化、鍵管理、認証関連ロジック。
- `takagi/ru/monica/bitwarden`: API、暗号、マッパー、同期、ViewModel。
- `takagi/ru/monica/autofill_ng`: 自動入力サービスとフロー。
- `takagi/ru/monica/passkey`: Android 14+ Credential Provider 実装。
- `takagi/ru/monica/workers`: WebDAV 自動バックアップ等のバックグラウンド処理。
- `mdbx`: Monica MDBX ローカルデータベース形式の Rust workspace とクライアント接続ドキュメント。

### 現在使用中の主要コンポーネント（リポジトリで検証可能）
- Android UI: Jetpack Compose, Material 3 Expressive, Navigation Compose `2.10.2`。
- データ/状態: Room `2.8.5`, DataStore Preferences `1.3.0`, Lifecycle ViewModel `2.11.0`。
- セキュリティ: Android Keystore, EncryptedSharedPreferences, BiometricPrompt。
- 通信/プロトコル: Retrofit, OkHttp, Kotlinx Serialization。
- 同期/エコシステム: sardine-android (WebDAV), kotpass (KeePass), Bitwarden API 連携。
- 非同期/ジョブ: Coroutines, Flow, WorkManager `2.12.0`。
- 追加機能: CameraX `1.6.2` + ZXing（QR スキャン）, Credentials API（Passkey）。

### ビルドとコントリビューション

以下は現在チェックアウトしているソースの開発設定です。公開済みバージョンや、すべての端末での検証完了を示すものではありません。

| 項目 | 現在の設定 |
| --- | --- |
| Gradle Wrapper / Android Gradle Plugin | `9.7.0` / `9.3.1` |
| Kotlin / KSP | `2.4.21` / `2.3.13` |
| Compose BOM | `2026.09.00` |
| Material 3 Expressive | `1.5.0-rc01` を独立して固定（BOM 任せではありません） |
| Android SDK | `compileSdk 37`, `targetSdk 34`, `minSdk 26` (Android 8.0+) |
| ビルド用 JDK / Java・Kotlin のバイトコード対象 | `17` / `11` |

- Android Studio は、この AGP と SDK に対応する版を使用してください。
- 設定の一次情報: [version catalog](Monica%20for%20Android/gradle/libs.versions.toml), [app/build.gradle](Monica%20for%20Android/app/build.gradle), [Gradle Wrapper](Monica%20for%20Android/gradle/wrapper/gradle-wrapper.properties).
- Android 工程は `Monica for Android/` 内にあります。 Windows PowerShell では `./gradlew` を `./gradlew.bat` に置き換えてください。

```bash
cd "Monica for Android"
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

- SDK・NDK・Rust の要件は現在の Gradle 設定と CI に従ってください。
- Issue / PR でのコントリビューション歓迎。

---

<a id="community"></a>

## コミュニティとサポート

Telegram または QQ グループで交流できます。不具合の報告や機能のリクエストは GitHub Issues へどうぞ。

[![Telegram グループに参加](https://ziadoua.github.io/m3-Markdown-Badges/badges/Telegram/telegram2.svg)](https://t.me/+IZUDLL-vWOA1Y2U1) [![QQ グループ 1087865010 に参加](image/badges/qq-community.svg)](https://qm.qq.com/q/2vTdTkHV3u) [![GitHub で不具合を報告・機能をリクエスト](https://ziadoua.github.io/m3-Markdown-Badges/badges/Github/github2.svg)](https://github.com/Monica-Pass/Monica/issues) [![Monica を支援](https://ziadoua.github.io/m3-Markdown-Badges/badges/Sponsor/sponsor2.svg)](#support)

### F-Droid のパッケージと連絡先

F-Droid のメタデータやパッケージに関するお問い合わせは、メールでご連絡ください。

[![メールを送る](https://ziadoua.github.io/m3-Markdown-Badges/badges/Mail/mail2.svg) joyin8888@foxmail.com](mailto:joyin8888@foxmail.com)

**友好リンク** · [Linux.do](https://linux.do) · [TinadecOffice](https://github.com/Tinadec/TinadecOffice)

---

<a id="credits"></a>

## 謝辞と出典

Monica の設計、互換性対応、そして一部の機能方針は、以下のプロジェクトやソフトウェアから多くの着想と支援を受けています。

| プロジェクト | 参考・利用範囲 | ライセンス / 出典 |
| --- | --- | --- |
| [Keyguard](https://github.com/AChep/keyguard-app) | Android 向けパスワードマネージャーの操作設計と UX の参考。 | [All Rights Reserved](https://github.com/AChep/keyguard-app/blob/master/LICENSE) |
| [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) | Android 版のパスワード保管庫のスクロールバースタイルの参考。 | [Proprietary License](https://github.com/PixelPlayerHQ/PixelPlayer/blob/master/LICENSE) |
| [Bitwarden](https://bitwarden.com/) | オープンソースのパスワード管理エコシステム、Vault モデル、同期機能における重要な参考。 | クライアント: [GPL-3.0](https://github.com/bitwarden/clients/blob/main/LICENSE.txt); サーバー: [AGPL-3.0](https://github.com/bitwarden/server/blob/main/LICENSE.txt); 一部のコンポーネント: [Bitwarden License](https://github.com/bitwarden/clients/blob/main/LICENSE_BITWARDEN.txt) |
| [KeePass](https://keepass.info/) | ローカル Vault という思想と `.kdbx` エコシステム互換性の基盤。 | [GPL-2.0-or-later](https://keepass.info/help/v2/license.html) |
| [Stratum Auth](https://github.com/stratumauth/app) | 認証アプリアイコン：v1.4.0 の icons / extraicons。 | GPL-3.0 · [v1.4.0](https://github.com/stratumauth/app/releases/tag/v1.4.0) · [icons](https://github.com/stratumauth/app/tree/v1.4.0/icons) / [extraicons](https://github.com/stratumauth/app/tree/v1.4.0/extraicons) |
| [Steam Desktop Authenticator](https://github.com/Jessecar96/SteamDesktopAuthenticator) | Steam maFile 形式、Steam Guard、取引確認互換性の参考。 | [MIT](https://github.com/Jessecar96/SteamDesktopAuthenticator/blob/master/LICENSE) |
| [steamguard-cli](https://github.com/dyc3/steamguard-cli) | Steam Guard ログイン、認証器移行、確認プロトコル実装の参考。 | [GPL-3.0](https://github.com/dyc3/steamguard-cli/blob/master/LICENSE) |
| [AnotherVaporAuth](https://github.com/freefrank/AnotherVaporAuth) | Steam モバイル認証器、ログイン承認、確認フロー体験の参考。 | [MIT](https://github.com/freefrank/AnotherVaporAuth/blob/main/LICENSE) |
| [SVG Credit Card & Payment Icons](https://github.com/aaronfagan/svg-credit-card-payment-icons) | 銀行カード・決済アイコン。 | [Apache-2.0](https://github.com/aaronfagan/svg-credit-card-payment-icons/blob/main/LICENSE) |
| [HyperPasskey](https://github.com/Howard20181/HyperPasskey) | 任意の HyperOS モジュールの一部 Hook 実装。 | [GPL-3.0](Monica%20for%20Android/app/src/main/assets/licenses/HyperPasskey-GPL-3.0.txt) · [出典](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [CredentialProviderManager](https://github.com/dingwen07/CredentialProviderManager) | 認証情報プロバイダーとシステム設定診断の参考。 | GPL-3.0 · [出典](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [password-manager-switch](https://github.com/cr-zhichen/password-manager-switch) | Shizuku による既定のパスワード管理アプリ設定ロジック。 | [MIT](Monica%20for%20Android/app/src/main/assets/licenses/password-manager-switch.txt) |
| [ImageToolbox](https://github.com/T8RIN/ImageToolbox) | T8RIN のスライダーのトラックと花形つまみを改変。 | [Apache-2.0](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox-Apache-2.0.txt) · [出典](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox.txt) |

ブランド名およびロゴの商標権は各権利者に帰属します。

### ライセンス

Copyright (c) 2025 JoyinJoester

Monica は [GNU General Public License v3.0](LICENSE) で公開されています。

---

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=Monica-Pass/Monica&type=Date)](https://star-history.com/#Monica-Pass/Monica&Date)

[Trendshift](https://trendshift.io/repositories/27059)

<a id="contributors"></a>

## 貢献者

コード、翻訳、テスト、不具合報告、ドキュメントに協力してくださる皆様に感謝します。

<p align="center">
  <img src=".github/assets/contributor-flag.svg" alt="貢献者" width="660" />
</p>

Monica メインリポジトリと F-Droid リポジトリの GitHub 貢献アカウントを、重複なく掲載しています。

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

すべての貢献履歴：[Monica](https://github.com/Monica-Pass/Monica/graphs/contributors) · [F-Droid](https://github.com/Monica-Pass/Monica-Fdroid/graphs/contributors)
