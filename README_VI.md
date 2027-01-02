<h1 align="center">Kho Mat Khau Cuc Bo Monica</h1>

<div align="center">

[中文](README.md) | [English](README_EN.md) | [日本語](README_JA.md) | **Tiếng Việt** | [Русский](README_RU.md) | [黑羽川](彩蛋语言备份/README_Nya.md)

<img src="image/themepng.png" alt="Monica App Icon" width="420" />

<p><strong>Kho mat khau uu tien local, ket noi Bitwarden va KeePass</strong></p>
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

[Tài liệu](https://monica-pass.github.io/MonicaDocs/) · [Tài trợ và hỗ trợ](#support) · [Bắt đầu](#getting-started) · [Khóa truy cập](#passkeys) · [Phát triển](#development) · [Cộng đồng và hỗ trợ](#community) · [Lời cảm ơn và nguồn tham khảo](#credits) · [Người đóng góp](#contributors)

</div>

Monica la kho mat khau cuc bo tong hop **Bitwarden** va **KeePass**.
Ung dung uu tien luu tru local, giup quan ly mat khau, 2FA, ghi chu bao mat va tep dinh kem tren thiet bi Android.

Trang web: https://monica-pass.github.io/MonicaDocs/

---

<a id="getting-started"></a>

## Bắt đầu

1. Tải APK phù hợp với thiết bị từ [Releases](https://github.com/Monica-Pass/Monica/releases). Hầu hết điện thoại đời mới dùng `arm64-v8a`.
2. Cài Monica trên **Android 8.0 trở lên** và đặt mật khẩu chính khi mở ứng dụng lần đầu. Bạn có thể dùng kho cục bộ mà không cần tài khoản đám mây.
3. Để tự động điền mật khẩu, mở **Cài đặt → Tự động điền và khóa truy cập** trong Monica rồi làm theo hướng dẫn để bật dịch vụ tự động điền của hệ thống.

### Kho dữ liệu và đồng bộ hóa

- Quản lý thông tin đăng nhập, thẻ, thông tin cá nhân, ghi chú riêng tư và tệp đính kèm trên thiết bị, đồng thời tạo mã TOTP.
- Đồng bộ với tài khoản Bitwarden hoặc mở và chỉnh sửa trực tiếp cơ sở dữ liệu KeePass (`.kdbx`) và Monica (`.mdbx`).
- Sao lưu hoặc đồng bộ kho từ xa qua WebDAV, hoặc truyền dữ liệu giữa các thiết bị đã ghép đôi trong mạng nội bộ. Bản tiêu chuẩn còn hỗ trợ OneDrive và Google Drive.

<a id="passkeys"></a>

### Khóa truy cập (Android 14 trở lên)

Trong Monica, mở **Cài đặt → Tự động điền và khóa truy cập → Cài đặt Passkey và Mật khẩu** rồi bật Monica trong phần cài đặt hệ thống. Khi tạo khóa truy cập hoặc đăng nhập trên trang web hay ứng dụng có hỗ trợ, hãy chọn Monica khi hệ thống hỏi.

**Khả năng tương thích với Xiaomi HyperOS.** Một số bản HyperOS cũ dành cho Trung Quốc đại lục ẩn nhà cung cấp thông tin xác thực bên thứ ba hoặc đặt lại lựa chọn của người dùng. Điều này ảnh hưởng đến các trình quản lý mật khẩu bên thứ ba, bao gồm cả Monica. Khi tạo khóa truy cập hoặc đăng nhập, bạn có thể chỉ thấy trình quản lý mật khẩu của Xiaomi.

[Bản HyperOS 4 Beta đợt 2 dành cho Trung Quốc đại lục (OS4.0.100.1)](https://www.sina.cn/news/detail/5377141408533680.html) bắt đầu được phát hành ngày 17 tháng 12 năm 2026, cho phép trình quản lý mật khẩu bên thứ ba tự động điền khóa truy cập sau khi xác thực danh tính. Sau khi cập nhật hệ thống, hãy kiểm tra xem Monica đã được bật chưa. Việc tạo khóa mới còn phụ thuộc vào mẫu thiết bị, phiên bản hệ thống, ứng dụng hoặc trình duyệt.

Nếu bản cũ vẫn ẩn nhà cung cấp bên thứ ba, người dùng có quyền root và bộ khung tương thích có thể tham khảo mô-đun [HyperMonica](https://github.com/Wuming155/HyperMonica) của cộng đồng.

---

## Trong Tam Android

### Tinh nang cot loi
- Vault local de luu tru thong tin dang nhap.
- Nhap/tich hop du lieu KeePass va Bitwarden.
- Tim kiem nhanh theo tieu de, domain va tag.
- Mo khoa bang sinh trac hoc cua he thong Android.
- Luu tru va sinh ma TOTP tap trung.

### Chi tiet trien khai
- UI: Jetpack Compose + Material 3 + Navigation Compose.
- Data layer: Room (`PasswordDatabase`) + DAO + Repository.
- Bat dong bo: Kotlin Coroutines + Flow.
- Phụ thuộc: khởi tạo Repository và Factory thủ công, rồi truyền các đối tượng cần thiết.
- Bao mat: Android Keystore, EncryptedSharedPreferences, BiometricPrompt.
- Nen task: WorkManager (`AutoBackupWorker`) cho auto backup WebDAV.
- Giao thuc va tich hop: Retrofit + OkHttp (Bitwarden API), kotpass (KeePass), sardine-android (WebDAV).

### Mo hinh bao mat
- Các trường nhạy cảm cục bộ dùng AES-256-GCM. Room mã hóa từng trường; tiêu đề, website, tên người dùng và siêu dữ liệu khác không được đảm bảo mã hóa toàn bộ. Đây không phải mã hóa toàn bộ cơ sở dữ liệu.
- Xác minh mật khẩu chính cục bộ và bảo vệ MDK bằng mật khẩu dùng PBKDF2-HMAC-SHA256 với 600,000 vòng. Dữ liệu cũ 100,000 vòng không có siêu dữ liệu KDF chỉ được nâng cấp sau khi xác minh mật khẩu gốc, giữ nguyên MDK và bản mã. Dấu Argon2id cục bộ và tham số không rõ bị từ chối. Bitwarden, KDBX và MDBX có định dạng và KDF riêng.
- Bản sao lưu mã hóa có thể chuyển giữa các thiết bị: V1 tương thích dùng PBKDF2-HMAC-SHA256 với 100,000 vòng lặp; V2 tăng cường dùng 600,000. Định dạng sao lưu được xử lý riêng với cơ chế bảo vệ mật khẩu chính cục bộ.
- Bitwarden, KeePass/KDBX và MDBX tuân theo định dạng cùng thuật toán mã hóa/KDF riêng. Mô tả trên không có nghĩa toàn bộ kho dùng chung một thuật toán mã hóa hay một KDF.
- Bao ve local: hash master password va cai dat bao mat duoc quan ly tren thiet bi.
- Dùng cục bộ không cần tài khoản đám mây nhưng ứng dụng có quyền mạng. Ngoài đồng bộ, sao lưu và cập nhật, biểu tượng website có thể gửi tên miền tới Google S2; kiểm tra rò rỉ gửi năm ký tự SHA-1 hệ thập lục phân đầu tiên tới Pwned Passwords. Hiển thị trang hoặc tác vụ tự động cũng có thể gửi yêu cầu.

---

<a id="support"></a>

## Tài trợ và hỗ trợ

Neu Monica huu ich cho ban, hay can nhac ung ho de duy tri phat trien va nang cap bao mat.

<div align="center">
<a href="image/support_author.jpg"><img src="image/support_author.webp" alt="Mã QR ủng hộ qua WeChat và Alipay" width="320"/></a>
<br/>
<sub>Ho tro qua WeChat / Alipay</sub>
</div>

<br/>

<div align="center">
<a href="https://afdian.com/a/JoyinJoester"><img src="image/badges/vi/pay-afdian.svg" alt="Ủng hộ qua Afdian" height="48" /></a>&nbsp;&nbsp;
<a href="https://ko-fi.com/joyinjoester"><img src="image/badges/vi/pay-kofi.svg" alt="Ủng hộ qua Ko-fi" height="48" /></a>
<br />
<a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW"><img src="image/badges/vi/pay-paypal.svg" alt="Ủng hộ qua PayPal" height="48" /></a>&nbsp;&nbsp;
<a href="https://liberapay.com/JoyinJoester"><img src="image/badges/vi/pay-liberapay.svg" alt="Ủng hộ qua Liberapay" height="48" /></a>
</div>

Nguon ung ho duoc uu tien cho:

- Tang cuong bao mat va kiem toan.

- Cai tien UX va do on dinh tren Android.

- Dong bo tinh nang da nen tang va bao tri tai lieu.

---

<a id="development"></a>

## Ghi chú cho nhà phát triển

### Định dạng cơ sở dữ liệu cục bộ MDBX

MDBX là định dạng kho dữ liệu cục bộ được mã hóa của Monica. Định dạng này hỗ trợ thư mục lồng nhau, tệp đính kèm, lịch sử thay đổi, phát hiện xung đột, đánh dấu mục đã xóa, khôi phục từ ảnh chụp nhanh và các chế độ bảo mật Tiga.

Để tích hợp vào ứng dụng khác, hãy xem [tổng quan về MDBX](mdbx/README.en.md), [hướng dẫn tích hợp](mdbx/CLIENT_INTEGRATION_GUIDE.md) và [đặc tả định dạng](mdbx/docs/README.md).

### Cau truc ma nguon hien tai

Các đường dẫn gói Kotlin/Java bên dưới tính từ `Monica for Android/app/src/main/java/`.

- `takagi/ru/monica/ui`: man hinh va thanh phan Compose.
- `takagi/ru/monica/data`: entity Room, DAO, migration co so du lieu.
- `takagi/ru/monica/repository`: lop truy cap du lieu.
- `takagi/ru/monica/security`: ma hoa, quan ly khoa, logic xac thuc.
- `takagi/ru/monica/bitwarden`: API, crypto, mapper, sync, viewmodel.
- `takagi/ru/monica/autofill_ng`: dich vu va luong autofill.
- `takagi/ru/monica/passkey`: Credential Provider cho Android 14+.
- `takagi/ru/monica/workers`: task nen nhu auto backup WebDAV.
- `mdbx`: Rust workspace va tai lieu tich hop client cho dinh dang co so du lieu local Monica MDBX.

### Thanh phan da duoc su dung (co the doi chieu trong repo)
- Android UI: Jetpack Compose, Material 3 Expressive, Navigation Compose `2.10.2`.
- Dữ liệu và trạng thái: Room `2.8.5`, DataStore Preferences `1.3.0`, Lifecycle ViewModel `2.11.0`.
- Bao mat: Android Keystore, EncryptedSharedPreferences, BiometricPrompt.
- Network va protocol: Retrofit, OkHttp, Kotlinx Serialization.
- Dong bo va he sinh thai: sardine-android (WebDAV), kotpass (KeePass), tich hop Bitwarden API.
- Bất đồng bộ và tác vụ: Coroutines, Flow, WorkManager `2.12.0`.
- Tính năng bổ sung: CameraX `1.6.2` + ZXing (quét QR), Credentials API (Passkey).

### Build va dong gop

Các phiên bản sau là cấu hình phát triển của mã nguồn đang được checkout, không phải tuyên bố về bản đã phát hành hay kết quả kiểm thử trên mọi thiết bị.

| Thành phần | Cấu hình hiện tại |
| --- | --- |
| Gradle Wrapper / Android Gradle Plugin | `9.7.0` / `9.3.1` |
| Kotlin / KSP | `2.4.21` / `2.3.13` |
| Compose BOM | `2026.09.00` |
| Material 3 Expressive | Cố định riêng ở `1.5.0-rc01`, không lấy phiên bản từ BOM |
| Android SDK | `compileSdk 37`, `targetSdk 34`, `minSdk 26` (Android 8.0+) |
| JDK để build / đích bytecode Java và Kotlin | `17` / `11` |

- Dùng phiên bản Android Studio tương thích với AGP và SDK này.
- Nguồn cấu hình: [version catalog](Monica%20for%20Android/gradle/libs.versions.toml), [app/build.gradle](Monica%20for%20Android/app/build.gradle), [Gradle Wrapper](Monica%20for%20Android/gradle/wrapper/gradle-wrapper.properties).
- Dự án Android nằm trong `Monica for Android/`. Trên Windows PowerShell, thay `./gradlew` bằng `./gradlew.bat`.

```bash
cd "Monica for Android"
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

- Theo yêu cầu SDK, NDK và Rust trong cấu hình Gradle và CI hiện tại.
- Hoan nghenh dong gop qua Issue va PR.

---

<a id="community"></a>

## Cộng đồng và hỗ trợ

Tham gia thảo luận trên Telegram hoặc QQ. Để báo lỗi hoặc đề xuất tính năng, hãy dùng GitHub Issues.

[![Tham gia nhóm Telegram](https://ziadoua.github.io/m3-Markdown-Badges/badges/Telegram/telegram2.svg)](https://t.me/+IZUDLL-vWOA1Y2U1) [![Tham gia nhóm QQ 1087865010](image/badges/qq-community.svg)](https://qm.qq.com/q/2vTdTkHV3u) [![Báo lỗi hoặc đề xuất tính năng trên GitHub](https://ziadoua.github.io/m3-Markdown-Badges/badges/Github/github2.svg)](https://github.com/Monica-Pass/Monica/issues) [![Ủng hộ Monica](https://ziadoua.github.io/m3-Markdown-Badges/badges/Sponsor/sponsor2.svg)](#support)

### Đóng gói và liên hệ F-Droid

Nếu có thắc mắc về siêu dữ liệu hoặc việc đóng gói cho F-Droid, hãy gửi email đến:

[![Gửi email](https://ziadoua.github.io/m3-Markdown-Badges/badges/Mail/mail2.svg) joyin8888@foxmail.com](mailto:joyin8888@foxmail.com)

**Lien Ket Ban Be** · [Linux.do](https://linux.do) · [TinadecOffice](https://github.com/Tinadec/TinadecOffice)

---

<a id="credits"></a>

## Lời cảm ơn và nguồn tham khảo

Thiet ke, kha nang tuong thich va mot so dinh huong tinh nang cua Monica da nhan duoc nhieu cam hung va ho tro tu cac du an va phan mem sau:

| Dự án | Phạm vi tham khảo và sử dụng | Giấy phép / nguồn |
| --- | --- | --- |
| [Keyguard](https://github.com/AChep/keyguard-app) | tai lieu tham khao cho thiet ke tuong tac va trai nghiem nguoi dung cua trinh quan ly mat khau Android. | [All Rights Reserved](https://github.com/AChep/keyguard-app/blob/master/LICENSE) |
| [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) | tham khao cho kieu thanh cuon kho mat khau tren Android. | [Proprietary License](https://github.com/PixelPlayerHQ/PixelPlayer/blob/master/LICENSE) |
| [Bitwarden](https://bitwarden.com/) | nguon tham khao quan trong cho he sinh thai quan ly mat khau ma nguon mo, mo hinh vault va kha nang dong bo. | Ứng dụng: [GPL-3.0](https://github.com/bitwarden/clients/blob/main/LICENSE.txt); Máy chủ: [AGPL-3.0](https://github.com/bitwarden/server/blob/main/LICENSE.txt); Một số thành phần: [Bitwarden License](https://github.com/bitwarden/clients/blob/main/LICENSE_BITWARDEN.txt) |
| [KeePass](https://keepass.info/) | nen tang cho triet ly local vault va kha nang tuong thich voi he sinh thai `.kdbx`. | [GPL-2.0-or-later](https://keepass.info/help/v2/license.html) |
| [Stratum Auth](https://github.com/stratumauth/app) | Biểu tượng xác thực từ v1.4.0: icons / extraicons. | GPL-3.0 · [v1.4.0](https://github.com/stratumauth/app/releases/tag/v1.4.0) · [icons](https://github.com/stratumauth/app/tree/v1.4.0/icons) / [extraicons](https://github.com/stratumauth/app/tree/v1.4.0/extraicons) |
| [Steam Desktop Authenticator](https://github.com/Jessecar96/SteamDesktopAuthenticator) | tham khao ve dinh dang Steam maFile, Steam Guard va kha nang tuong thich xac nhan giao dich. | [MIT](https://github.com/Jessecar96/SteamDesktopAuthenticator/blob/master/LICENSE) |
| [steamguard-cli](https://github.com/dyc3/steamguard-cli) | tham khao ve dang nhap Steam Guard, chuyen authenticator va trien khai giao thuc xac nhan. | [GPL-3.0](https://github.com/dyc3/steamguard-cli/blob/master/LICENSE) |
| [AnotherVaporAuth](https://github.com/freefrank/AnotherVaporAuth) | tham khao ve Steam mobile authenticator, phe duyet dang nhap va trai nghiem xac nhan. | [MIT](https://github.com/freefrank/AnotherVaporAuth/blob/main/LICENSE) |
| [SVG Credit Card & Payment Icons](https://github.com/aaronfagan/svg-credit-card-payment-icons) | Biểu tượng thẻ ngân hàng và thanh toán. | [Apache-2.0](https://github.com/aaronfagan/svg-credit-card-payment-icons/blob/main/LICENSE) |
| [HyperPasskey](https://github.com/Howard20181/HyperPasskey) | Một phần mã hook cho mô-đun HyperOS tùy chọn. | [GPL-3.0](Monica%20for%20Android/app/src/main/assets/licenses/HyperPasskey-GPL-3.0.txt) · [Ghi nhận nguồn](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [CredentialProviderManager](https://github.com/dingwen07/CredentialProviderManager) | Tham khảo chẩn đoán nhà cung cấp thông tin xác thực và cài đặt hệ thống. | GPL-3.0 · [Ghi nhận nguồn](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [password-manager-switch](https://github.com/cr-zhichen/password-manager-switch) | Logic Shizuku để đặt trình quản lý mật khẩu mặc định. | [MIT](Monica%20for%20Android/app/src/main/assets/licenses/password-manager-switch.txt) |
| [ImageToolbox](https://github.com/T8RIN/ImageToolbox) | Rãnh thanh trượt và nút hình hoa, phỏng theo T8RIN. | [Apache-2.0](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox-Apache-2.0.txt) · [Ghi nhận nguồn](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox.txt) |

Ten thuong hieu va logo thuoc quyen so huu cua cac chu so huu tuong ung.

### Giay Phep

Copyright (c) 2025 JoyinJoester

Monica duoc phat hanh theo [GNU General Public License v3.0](LICENSE).

---

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=Monica-Pass/Monica&type=Date)](https://star-history.com/#Monica-Pass/Monica&Date)

[Trendshift](https://trendshift.io/repositories/27059)

<a id="contributors"></a>

## Dong Gop Vien

Cảm ơn mọi người đã đóng góp mã nguồn, bản dịch, kiểm thử, báo lỗi và tài liệu.

<p align="center">
  <img src=".github/assets/contributor-flag.svg" alt="Dong Gop Vien" width="660" />
</p>

Các tài khoản đóng góp trên GitHub của kho Monica chính và F-Droid; mỗi tài khoản chỉ xuất hiện một lần.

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

Toàn bộ lịch sử đóng góp：[Monica](https://github.com/Monica-Pass/Monica/graphs/contributors) · [F-Droid](https://github.com/Monica-Pass/Monica-Fdroid/graphs/contributors)
