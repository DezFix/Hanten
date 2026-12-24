<div align="center">

<img src="metadata/en-US/icon.png" width="120" alt="Логотип Hanten">

# Hanten

**Читалка манги, манхвы и ранобэ для Android**

[![Релиз](https://img.shields.io/github/v/release/DezFix/Hanten?label=%D1%80%D0%B5%D0%BB%D0%B8%D0%B7&color=blue)](https://github.com/DezFix/Hanten/releases/latest)
[![Лицензия](https://img.shields.io/badge/%D0%BB%D0%B8%D1%86%D0%B5%D0%BD%D0%B7%D0%B8%D1%8F-GPL--3.0-blue)](LICENSE)
![Платформа](https://img.shields.io/badge/%D0%BF%D0%BB%D0%B0%D1%82%D1%84%D0%BE%D1%80%D0%BC%D0%B0-Android%206.0%2B-blue)
[![Источники](https://img.shields.io/badge/dynamic/yaml?url=https%3A%2F%2Fraw.githubusercontent.com%2FDezFix%2Fhanten-parsers%2Frefs%2Fheads%2Fmaster%2F.github%2Fsummary.yaml&query=total&label=%D0%B8%D1%81%D1%82%D0%BE%D1%87%D0%BD%D0%B8%D0%BA%D0%B8&color=blue)](https://github.com/DezFix/hanten-parsers)

[English](README.md) · **Русский**

[Скачать](https://github.com/DezFix/Hanten/releases/latest) · [Сайт](https://dezfix.github.io/hanten/) · [Что нового](CHANGELOG.md) · [Сообщить об ошибке](https://github.com/DezFix/Hanten/issues)

</div>

Hanten находит мангу и ранобэ на разных сайтах, собирает их в одну библиотеку и сообщает о новых главах. Без рекламы и аккаунтов. В приоритете русские и украинские источники, но сломанные источники на других языках тоже чинятся, если читатели о них пишут.

<p align="center">
  <img src="metadata/en-US/images/phoneScreenshots/1.png" width="230" alt="Экран «Сегодня»">
  <img src="metadata/en-US/images/phoneScreenshots/2.png" width="230" alt="Библиотека">
  <img src="metadata/en-US/images/phoneScreenshots/4.png" width="230" alt="Карточка тайтла">
</p>

## Возможности

- **Сегодня.** Продолжить чтение, новые главы и примерная дата следующей на одном экране.
- **Много источников.** Около 40 русских и украинских, в том числе Senkuro, Реманга, MangaLib и RanobeLib, а также источники на других языках и расширения [keiyoushi](https://github.com/keiyoushi/extensions).
- **Библиотека.** Цветные папки, фильтры по статусу и типу, прогресс чтения на каждой обложке.
- **Две читалки.** Манга по страницам или вебтуном, ранобэ с темами и озвучкой в фоне.
- **Чтение офлайн.** Скачивание глав и свои архивы CBZ.
- **Трекеры.** Shikimori, AniList и MyAnimeList.
- **Простой переезд.** Открывает копии из Mihon и Tachiyomi (`.tachibk`), Kotatsu и Futon.
- **Приватность.** Режим инкогнито и защита паролем или отпечатком.

## Установка

1. Скачайте `.apk` со страницы [Releases](https://github.com/DezFix/Hanten/releases/latest). Нужен Android 6.0 или новее.
2. Откройте файл и разрешите установку.

Дальше приложение само находит новые версии и ставит их из GitHub Releases.

Чтобы убедиться, что файл подлинный, сравните отпечаток SHA-256 его сертификата:

```text
D3:F2:AB:2D:82:AF:A0:AB:02:D5:F6:83:98:26:84:7D:85:0B:39:F8:02:65:77:7D:EB:DE:AB:E6:79:E3:CC:67
```

## Быстрый старт

1. При первом запуске выберите, что вы читаете и какими источниками пользоваться. Здесь же можно перенести библиотеку из другого приложения.
2. Откройте **Каталог**, найдите тайтл и добавьте его в библиотеку.
3. Вернитесь в **Сегодня**: там видно, где вы остановились и что вышло нового.

## Ограничения

- **Источники ломаются.** Сайты меняются и закрываются, поэтому часть источников может не работать, пока их не починят.
- **Некоторые сайты просят пройти проверку.** Тогда приложение показывает кнопку, которая открывает сайт во встроенном браузере.
- **Даты выхода примерные.** Они рассчитаны по датам прошлых глав.
- **Резервные копии не шифруются.** Храните файл там, где его не возьмут другие.

Hanten не хранит и не распространяет контент: как браузер, он показывает то, что опубликовали сторонние сайты. Запросы на удаление контента следует направлять владельцам этих сайтов. Подробнее в [правовой позиции](docs/LEGAL.ru.md).

## Документация

| Документ | О чём |
|---|---|
| [Архитектура](docs/ARCHITECTURE.ru.md) | Структура кода, потоки данных, куда добавлять код |
| [Разработка](docs/DEVELOPMENT.ru.md) | Сборка, тесты, подпись и релизы |
| [Безопасность](docs/SECURITY.ru.md) | Как защищены данные, известные ограничения, проверка перед релизом |
| [Правовая позиция](docs/LEGAL.ru.md) | Контент, ответственность, DMCA |
| [Как помочь](CONTRIBUTING.ru.md) | Как предложить изменение |
| [hanten-parsers](https://github.com/DezFix/hanten-parsers) | Библиотека источников |

## Сборка

Нужны JDK 17 и Android SDK 36.

```bash
git clone https://github.com/DezFix/Hanten.git
cd Hanten
./gradlew assembleDebug
```

Готовый файл: `app/build/outputs/apk/debug/app-debug.apk`.

## Поддержать

Hanten бесплатный и без рекламы. Если он вам пригодился, проект можно поддержать на [Ko-fi](https://ko-fi.com/dezfix).

## Лицензия

[GPL-3.0](LICENSE). Авторы заимствованного кода перечислены в [NOTICE](NOTICE).

Hanten вырос из [Kotatsu](https://github.com/KotatsuApp/Kotatsu) и [Futon](https://github.com/AppFuton/Futon). Спасибо также [Mihon](https://github.com/mihonapp/mihon) и Tachiyomi, [Kotatsu-Redo](https://github.com/Kotatsu-Redo/kotatsu-parsers-redo), [Kototoro](https://github.com/Kototoro-app/Kototoro), [keiyoushi](https://github.com/keiyoushi/extensions), переводчикам и всем, кто сообщал об ошибках.
