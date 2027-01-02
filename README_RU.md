<h1 align="center">Monica Локальное хранилище паролей</h1>

<div align="center">

[中文](README.md) | [English](README_EN.md) | [日本語](README_JA.md) | [Tiếng Việt](README_VI.md) | **Русский** | [黑羽川](彩蛋语言备份/README_Nya.md)

<img src="image/themepng.png" alt="Monica App Icon" width="420" />

<p><strong>Локально‑ориентированное хранилище паролей, объединяющее Bitwarden и KeePass</strong></p>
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

[Документация](https://monica-pass.github.io/MonicaDocs/) · [Спонсорство и поддержка](#support) · [Начало работы](#getting-started) · [Ключи доступа](#passkeys) · [Разработка](#development) · [Сообщество и поддержка](#community) · [Благодарности и источники](#credits) · [Участники](#contributors)

</div>

Monica — это локальное хранилище паролей, которое объединяет **Bitwarden** и **KeePass**.
Проект построен вокруг принципа local-first и помогает управлять паролями, 2FA, защищенными заметками и конфиденциальными вложениями на устройствах Android.

Сайт: https://monica-pass.github.io/MonicaDocs/

---

<a id="getting-started"></a>

## Начало работы

1. Скачайте APK для своего устройства из раздела [Releases](https://github.com/Monica-Pass/Monica/releases). Для большинства современных телефонов подходит `arm64-v8a`.
2. Установите Monica на устройство с **Android 8.0 или новее** и задайте мастер-пароль при первом запуске. Для локального хранилища облачная учётная запись не нужна.
3. Для автозаполнения паролей откройте в Monica **Настройки → Автозаполнение и ключи доступа** и следуйте инструкциям для включения системной службы.

### Хранилища и синхронизация

- Храните на устройстве данные для входа, карты, личные данные, заметки и вложения, а также генерируйте коды TOTP.
- Синхронизируйте данные с Bitwarden или открывайте и редактируйте базы KeePass (`.kdbx`) и Monica (`.mdbx`) напрямую.
- Используйте WebDAV для резервного копирования и синхронизации удалённых хранилищ или передавайте данные между сопряжёнными устройствами по локальной сети. В стандартной версии также доступны OneDrive и Google Диск.

<a id="passkeys"></a>

### Ключи доступа (Android 14 и новее)

В Monica откройте **Настройки → Автозаполнение и ключи доступа → Passkey и пароли** и включите Monica в системных настройках. При создании ключа доступа или входе на сайт или в приложение выберите Monica в системном окне.

**Совместимость с Xiaomi HyperOS.** Некоторые старые сборки HyperOS для материкового Китая скрывают сторонних поставщиков учётных данных или сбрасывают выбор пользователя. Это затрагивает и Monica. При создании ключа доступа или входе система может показывать только менеджер паролей Xiaomi.

Во [второй бета-версии HyperOS 4 для материкового Китая (OS4.0.100.1)](https://www.sina.cn/news/detail/5377141408533680.html), которую начали распространять 17 декабря 2026 года, сторонние менеджеры паролей могут автоматически подставлять ключи доступа после проверки личности. После обновления системы убедитесь, что Monica включена. Возможность создания новых ключей зависит также от модели устройства, сборки системы, приложения или браузера.

Если в старой сборке по-прежнему нельзя выбрать поставщика, на устройствах с root-доступом и совместимым фреймворком можно воспользоваться модулем сообщества [HyperMonica](https://github.com/Wuming155/HyperMonica).

---

## Акцент на Android

### Ключевые возможности
- Локальный vault для хранения учетных данных.
- Сводный импорт/интеграция с KeePass и Bitwarden.
- Быстрый поиск по заголовку, домену и тегам.
- Разблокировка с помощью системной биометрии Android.
- Единое хранение и генерация TOTP.

### Детали реализации
- UI: Jetpack Compose + Material 3 + Navigation Compose.
- Data: Room (`PasswordDatabase`) + DAO + Repository.
- Concurrency: Kotlin Coroutines + Flow.
- Зависимости: Repository и Factory собираются вручную, необходимые объекты передаются явно.
- Security: Android Keystore, EncryptedSharedPreferences, BiometricPrompt.
- Фоновые задачи: WorkManager (`AutoBackupWorker`) для автоматического WebDAV‑бэкапа.
- Протоколы и интеграции: Retrofit + OkHttp (Bitwarden API), kotpass (KeePass), sardine-android (WebDAV).

### Модель безопасности
- Секретные локальные поля защищены AES-256-GCM. Room использует шифрование полей: названия, сайты, имена пользователей и другие метаданные не обязательно зашифрованы. Это не шифрование всей базы.
- Проверка локального мастер-пароля и парольная защита MDK используют PBKDF2-HMAC-SHA256 с 600,000 итераций. Старые данные без метаданных KDF с 100,000 итераций обновляются после проверки исходного пароля, сохраняя MDK и шифротекст записей. Локальные маркеры Argon2id и неизвестные параметры отклоняются. Bitwarden, KDBX и MDBX используют собственные форматы и KDF.
- Переносимые зашифрованные резервные копии: совместимый V1 использует PBKDF2-HMAC-SHA256 со 100,000 итераций, улучшенный V2 — с 600,000. Форматы резервных копий обрабатываются отдельно от защиты локального мастер-пароля.
- Bitwarden, KeePass/KDBX и MDBX следуют собственным форматам и правилам шифрования/KDF. Это описание не означает единый алгоритм шифрования всей базы или один KDF для всех хранилищ.
- Локальная защита: хэш мастер‑пароля и настройки безопасности управляются локально.
- Для локального использования не нужен облачный аккаунт, но приложение имеет сетевые разрешения. Кроме синхронизации, резервирования и обновлений, загрузка значков может передавать домен Google S2, а проверка утечек — первые пять шестнадцатеричных знаков SHA-1 сервису Pwned Passwords. Запросы могут запускаться при открытии страницы или автоматически.

---

<a id="support"></a>

## Спонсорство и поддержка

Если Monica помогает в работе, рассмотрите поддержку разработки и улучшений безопасности.

<div align="center">
<a href="image/support_author.jpg"><img src="image/support_author.webp" alt="QR-коды для пожертвований через WeChat и Alipay" width="320"/></a>
<br/>
<sub>Сканируйте WeChat или Alipay</sub>
</div>

<br/>

<div align="center">
<a href="https://afdian.com/a/JoyinJoester"><img src="image/badges/ru/pay-afdian.svg" alt="Помочь через Afdian" height="48" /></a>&nbsp;&nbsp;
<a href="https://ko-fi.com/joyinjoester"><img src="image/badges/ru/pay-kofi.svg" alt="Помочь через Ko-fi" height="48" /></a>
<br />
<a href="https://www.paypal.com/ncp/payment/BHSYWK73CA8FW"><img src="image/badges/ru/pay-paypal.svg" alt="Помочь через PayPal" height="48" /></a>&nbsp;&nbsp;
<a href="https://liberapay.com/JoyinJoester"><img src="image/badges/ru/pay-liberapay.svg" alt="Помочь через Liberapay" height="48" /></a>
</div>

Поддержка в первую очередь идет на:

- Усиление безопасности и аудиты.

- Улучшение UX и стабильности Android.

- Кроссплатформенную согласованность и поддержку документации.

---

<a id="development"></a>

## Заметки для разработчиков

### Локальный формат базы данных MDBX

MDBX — формат зашифрованного локального хранилища Monica. Он поддерживает вложенные папки, вложения, историю изменений, обнаружение конфликтов, метки удаления, восстановление из снимков и режимы безопасности Tiga.

Для интеграции с другими клиентами см. [обзор MDBX](mdbx/README.en.md), [руководство по интеграции](mdbx/CLIENT_INTEGRATION_GUIDE.md) и [спецификацию формата](mdbx/docs/README.md).

### Слои проекта (текущая структура кода)

Пути пакетов Kotlin/Java ниже указаны относительно `Monica for Android/app/src/main/java/`.

- `takagi/ru/monica/ui`: экраны и компоненты Compose.
- `takagi/ru/monica/data`: сущности Room, DAO, миграции БД.
- `takagi/ru/monica/repository`: обертки доступа к данным.
- `takagi/ru/monica/security`: шифрование, ключи и логика аутентификации.
- `takagi/ru/monica/bitwarden`: API, криптография, маппинг, синхронизация и логика ViewModel.
- `takagi/ru/monica/autofill_ng`: сервисы и потоки автозаполнения.
- `takagi/ru/monica/passkey`: реализация Credential Provider для Android 14+.
- `takagi/ru/monica/workers`: фоновые задачи, например WebDAV‑бэкап.
- `mdbx`: Rust workspace и документы интеграции клиентов для локального формата базы данных Monica MDBX.

### Используемые зрелые компоненты (проверяемо в репозитории)
- Android UI: Jetpack Compose, Material 3 Expressive, Navigation Compose `2.10.2`.
- Данные и состояние: Room `2.8.5`, DataStore Preferences `1.3.0`, Lifecycle ViewModel `2.11.0`.
- Security: Android Keystore, EncryptedSharedPreferences, BiometricPrompt.
- Network and protocol: Retrofit, OkHttp, Kotlinx Serialization.
- Sync and ecosystem: sardine-android (WebDAV), kotpass (KeePass), Bitwarden API integration.
- Асинхронность и задачи: Coroutines, Flow, WorkManager `2.12.0`.
- Дополнительные возможности: CameraX `1.6.2` + ZXing (сканирование QR), Credentials API (Passkey).

### Сборка и вклад

Ниже приведена конфигурация разработки текущего checkout. Она не обозначает уже выпущенную версию или завершенную проверку на всех устройствах.

| Компонент | Текущая конфигурация |
| --- | --- |
| Gradle Wrapper / Android Gradle Plugin | `9.7.0` / `9.3.1` |
| Kotlin / KSP | `2.4.21` / `2.3.13` |
| Compose BOM | `2026.09.00` |
| Material 3 Expressive | Отдельно закреплена версия `1.5.0-rc01`, независимо от BOM |
| Android SDK | `compileSdk 37`, `targetSdk 34`, `minSdk 26` (Android 8.0+) |
| JDK для сборки / целевой байткод Java и Kotlin | `17` / `11` |

- Используйте Android Studio с поддержкой этих версий AGP и SDK.
- Источники конфигурации: [version catalog](Monica%20for%20Android/gradle/libs.versions.toml), [app/build.gradle](Monica%20for%20Android/app/build.gradle), [Gradle Wrapper](Monica%20for%20Android/gradle/wrapper/gradle-wrapper.properties).
- Проект Android находится в `Monica for Android/`. В Windows PowerShell замените `./gradlew` на `./gradlew.bat`.

```bash
cd "Monica for Android"
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

- Требования к SDK, NDK и Rust определяются текущими настройками Gradle и CI.
- Вклад через Issues и PR приветствуется.

---

<a id="community"></a>

## Сообщество и поддержка

Присоединяйтесь к обсуждению в Telegram или QQ. Об ошибках и пожеланиях к функциям пишите в GitHub Issues.

[![Присоединиться к группе в Telegram](https://ziadoua.github.io/m3-Markdown-Badges/badges/Telegram/telegram2.svg)](https://t.me/+IZUDLL-vWOA1Y2U1) [![Вступить в группу QQ 1087865010](image/badges/qq-community.svg)](https://qm.qq.com/q/2vTdTkHV3u) [![Сообщить об ошибке или предложить функцию на GitHub](https://ziadoua.github.io/m3-Markdown-Badges/badges/Github/github2.svg)](https://github.com/Monica-Pass/Monica/issues) [![Поддержать Monica](https://ziadoua.github.io/m3-Markdown-Badges/badges/Sponsor/sponsor2.svg)](#support)

### Сборка F-Droid и контакты

По вопросам метаданных или сборки пакета F-Droid пишите на почту:

[![Написать письмо](https://ziadoua.github.io/m3-Markdown-Badges/badges/Mail/mail2.svg) joyin8888@foxmail.com](mailto:joyin8888@foxmail.com)

**Дружественные ссылки** · [Linux.do](https://linux.do) · [TinadecOffice](https://github.com/Tinadec/TinadecOffice)

---

<a id="credits"></a>

## Благодарности и источники

Дизайн Monica, адаптация совместимости и ряд функциональных направлений вдохновлены и поддержаны следующими проектами и программами:

| Проект | Использование и заимствования | Лицензия / источник |
| --- | --- | --- |
| [Keyguard](https://github.com/AChep/keyguard-app) | референс по взаимодействию и UX Android‑менеджера паролей. | [All Rights Reserved](https://github.com/AChep/keyguard-app/blob/master/LICENSE) |
| [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) | образец оформления полосы прокрутки хранилища паролей в Android‑версии. | [Proprietary License](https://github.com/PixelPlayerHQ/PixelPlayer/blob/master/LICENSE) |
| [Bitwarden](https://bitwarden.com/) | важный ориентир по open-source экосистеме управления паролями, модели vault и синхронизации. | Клиенты: [GPL-3.0](https://github.com/bitwarden/clients/blob/main/LICENSE.txt); Сервер: [AGPL-3.0](https://github.com/bitwarden/server/blob/main/LICENSE.txt); Отдельные компоненты: [Bitwarden License](https://github.com/bitwarden/clients/blob/main/LICENSE_BITWARDEN.txt) |
| [KeePass](https://keepass.info/) | основа философии локального хранилища и совместимости с `.kdbx`. | [GPL-2.0-or-later](https://keepass.info/help/v2/license.html) |
| [Stratum Auth](https://github.com/stratumauth/app) | Иконки аутентификатора из v1.4.0: icons / extraicons. | GPL-3.0 · [v1.4.0](https://github.com/stratumauth/app/releases/tag/v1.4.0) · [icons](https://github.com/stratumauth/app/tree/v1.4.0/icons) / [extraicons](https://github.com/stratumauth/app/tree/v1.4.0/extraicons) |
| [Steam Desktop Authenticator](https://github.com/Jessecar96/SteamDesktopAuthenticator) | референс по формату Steam maFile, Steam Guard и совместимости подтверждений обмена. | [MIT](https://github.com/Jessecar96/SteamDesktopAuthenticator/blob/master/LICENSE) |
| [steamguard-cli](https://github.com/dyc3/steamguard-cli) | референс по Steam Guard login, переносу аутентификатора и реализации протокола подтверждений. | [GPL-3.0](https://github.com/dyc3/steamguard-cli/blob/master/LICENSE) |
| [AnotherVaporAuth](https://github.com/freefrank/AnotherVaporAuth) | референс по мобильному Steam-аутентификатору, подтверждению входа и UX подтверждений. | [MIT](https://github.com/freefrank/AnotherVaporAuth/blob/main/LICENSE) |
| [SVG Credit Card & Payment Icons](https://github.com/aaronfagan/svg-credit-card-payment-icons) | Иконки банковских карт и платёжных систем. | [Apache-2.0](https://github.com/aaronfagan/svg-credit-card-payment-icons/blob/main/LICENSE) |
| [HyperPasskey](https://github.com/Howard20181/HyperPasskey) | Часть хуков необязательного модуля HyperOS. | [GPL-3.0](Monica%20for%20Android/app/src/main/assets/licenses/HyperPasskey-GPL-3.0.txt) · [Сведения об источнике](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [CredentialProviderManager](https://github.com/dingwen07/CredentialProviderManager) | Референс для диагностики провайдеров учётных данных и системных настроек. | GPL-3.0 · [Сведения об источнике](Monica%20for%20Android/app/src/main/assets/licenses/hyperos-builtins.txt) |
| [password-manager-switch](https://github.com/cr-zhichen/password-manager-switch) | Логика Shizuku для выбора менеджера паролей по умолчанию. | [MIT](Monica%20for%20Android/app/src/main/assets/licenses/password-manager-switch.txt) |
| [ImageToolbox](https://github.com/T8RIN/ImageToolbox) | Дорожка слайдера и цветочный ползунок, адаптированные из T8RIN. | [Apache-2.0](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox-Apache-2.0.txt) · [Сведения об источнике](Monica%20for%20Android/app/src/main/assets/licenses/ImageToolbox.txt) |

Названия брендов и логотипы принадлежат соответствующим правообладателям.

### Лицензия

Copyright (c) 2025 JoyinJoester

Monica распространяется по лицензии [GNU General Public License v3.0](LICENSE).

---

## История звезд

[![Star History Chart](https://api.star-history.com/svg?repos=Monica-Pass/Monica&type=Date)](https://star-history.com/#Monica-Pass/Monica&Date)

[Trendshift](https://trendshift.io/repositories/27059)

<a id="contributors"></a>

## Участники

Спасибо всем, кто помогает с кодом, переводами, тестированием, сообщениями об ошибках и документацией.

<p align="center">
  <img src=".github/assets/contributor-flag.svg" alt="Участники" width="660" />
</p>

Аккаунты участников GitHub из основного репозитория Monica и F-Droid, без повторов.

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

Полная история вкладов：[Monica](https://github.com/Monica-Pass/Monica/graphs/contributors) · [F-Droid](https://github.com/Monica-Pass/Monica-Fdroid/graphs/contributors)
