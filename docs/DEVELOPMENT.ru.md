# Разработка

[English](DEVELOPMENT.md) · **Русский**

Как собрать Hanten, запустить проверки и выпустить релиз.

## Что нужно

- JDK 17, например [Temurin](https://adoptium.net/temurin/releases/).
- Android SDK: платформа 36, build tools 36.0.0. Минимальная поддерживаемая версия: SDK 23 (Android 6.0).
- Android Studio, если вам удобнее работать в IDE.

## Команды

| Команда | Что делает |
|---|---|
| `./gradlew assembleDebug` | Собирает `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease` | Собирает релизный APK, см. [Подпись](#подпись) |
| `./gradlew testDebugUnitTest` | Запускает unit-тесты |
| `./gradlew lintDebug` | Запускает Android Lint |
| `./gradlew connectedDebugAndroidTest` | Запускает тесты на подключённом устройстве |

Вариант `nightly` есть в `app/build.gradle`, но не публикуется.

## Подпись

Релизная сборка берёт ключ из переменных окружения. Без `KEYSTORE_FILE` APK останется неподписанным.

| Переменная | Значение |
|---|---|
| `KEYSTORE_FILE` | Путь к хранилищу ключей |
| `KEYSTORE_PASSWORD` | Пароль хранилища |
| `KEY_ALIAS` | Имя ключа |
| `KEY_PASSWORD` | Пароль ключа |

В GitHub это секреты репозитория с теми же именами, но в `KEYSTORE_FILE` лежит сам файл в base64:

```bash
base64 -w 0 your-keystore.jks
```

Все релизы подписываются одним ключом. Приложение проверяет его отпечаток SHA-256 в `AppValidator.kt` и не ставит обновление с другой подписью:

```text
D3:F2:AB:2D:82:AF:A0:AB:02:D5:F6:83:98:26:84:7D:85:0B:39:F8:02:65:77:7D:EB:DE:AB:E6:79:E3:CC:67
```

Никогда не добавляйте в репозиторий хранилище ключей и пароли.

## CI

| Workflow | Когда запускается | Что делает |
|---|---|---|
| `debug.yml` | Pull request в `main` или `devel`, push в `devel` | Unit-тесты, Lint, debug APK (хранится 7 дней) |
| `release.yml` | Тег `v*` | Проверка версии, unit-тесты, Lint, подписанный APK, релиз на GitHub |
| `issue_moderator.yml` | Issues | Модерация issues |

У парсеров свой CI, он описан в [hanten-parsers](https://github.com/DezFix/hanten-parsers/blob/master/CONTRIBUTING.ru.md).

## Релиз

1. Пройдите [проверку перед релизом](SECURITY.ru.md#проверка-перед-релизом).
2. Укажите одну и ту же версию в `app/build.gradle` и `app/src/main/AndroidManifest.xml`. Код версии: `major * 10000 + minor * 100 + patch`, то есть 30006 для 3.0.6.
3. Переименуйте раздел «Не выпущено» в `CHANGELOG.md` в `## 3.0.6`, без скобок и даты. Этот раздел станет текстом релиза. Добавьте его перевод в `CHANGELOG.en.md`.
4. Отправьте тег:

```bash
git tag v3.0.6
git push origin v3.0.6
```

Если версии не совпадут с тегом, релиз остановится.

**Приложение читает `CHANGELOG.md`** из ветки `devel` и показывает его пользователю, поэтому не переименовывайте и не переносите этот файл.

## Если что-то не работает

| Проблема | Что проверить |
|---|---|
| SDK location not found | `sdk.dir` в `local.properties` или переменную `ANDROID_HOME` |
| Keystore corrupted or password incorrect | Base64 файла и секреты. Локально: `keytool -list -v -keystore keystore.jks` |
