# Архитектура

[English](ARCHITECTURE.md) · **Русский**

Где что лежит в коде, как движутся данные и куда добавлять новое. Стиль кода и паттерны Hilt, Flow и Worker описаны в [AGENTS.md](../AGENTS.md) (на английском).

## Коротко

Hanten написан на Kotlin с ViewBinding, Hilt, Room, OkHttp и Coil. Он состоит из двух репозиториев:

| Репозиторий | Что внутри | Как попадает в APK |
|---|---|---|
| `Hanten` | Приложение: интерфейс, база данных, загрузки, трекеры, копии, читалки | Модуль `:app` |
| [`hanten-parsers`](https://github.com/DezFix/hanten-parsers) | Парсеры источников и их общий API | Зависимость JitPack `com.github.DezFix:hanten-parsers` |

Путь данных:

```text
экран → ViewModel → use case → репозиторий → Room, парсер или сеть
```

## Пакеты

Всё лежит в `app/src/main/kotlin/hanten/wre/app/`.

| Пакет | За что отвечает |
|---|---|
| `core` | База данных, сеть, кэш, настройки, общие классы интерфейса |
| `main` | `MainActivity`, навигация, первая настройка, блокировка |
| `today`, `upcoming` | Вкладка **Сегодня** и прогноз новых глав |
| `explore`, `search`, `remotelist` | Каталог, поиск, список тайтлов источника |
| `list`, `filter` | Общие списки, фильтры и сортировка |
| `favourites`, `history`, `bookmarks` | Библиотека и папки, история, закладки |
| `details`, `alternatives` | Карточка тайтла, главы, другие источники тайтла |
| `reader` | Читалка манги |
| `novel` | Читалка ранобэ (HTML, EPUB, PDF), озвучка, ранобэ офлайн |
| `download`, `local` | Очередь загрузок, локальные файлы |
| `tracker` | Проверка новых глав, уведомления |
| `scrobbling` | Shikimori, AniList, MyAnimeList |
| `backups` | Копирование, восстановление, импорт из Mihon, отправка в Telegram |
| `profile`, `stats`, `suggestions` | Уровень и достижения, статистика, рекомендации |
| `mihon` | Совместимость с расширениями Mihon и Tachiyomi |
| `settings`, `more`, `widget` | Настройки, вкладка **Ещё**, виджеты на рабочем столе |
| `sync` | Синхронизация. Выключена: `is_sync_enabled=false`, сервера нет |

Крупные функции разделены одинаково: в `data` таблицы, DAO и репозитории, в `domain` логика, в `ui` экраны и ViewModel.

В `core` начните с этого:

| Пакет | Что там |
|---|---|
| `core/db` | `MangaDatabase`, DAO, таблицы, миграции |
| `core/network` | Клиенты OkHttp, interceptors, cookies, DNS over HTTPS, прокси |
| `core/parser` | `MangaRepository` и его реализации, `MirrorSwitcher` |
| `core/prefs` | `AppSettings`, `SourceSettings` |
| `core/github` | Поиск обновлений и их установка |

## Запуск приложения

`HantenApp` наследует `core/BaseApp.kt`. При запуске он:

1. применяет тему;
2. включает отчёты об ошибках, если пользователь их разрешил;
3. подключает Conscrypt для TLS 1.3 на Android старше 10;
4. загружает расширения и планирует фоновую работу.

Периодическая работа настраивается в `WorkScheduleManager`. Основные воркеры: `TrackWorker`, `DownloadSchedulerWorker`, `DownloadWorker`, `NovelDownloadWorker`, `SuggestionsWorker` и `LocalStorageCleanupWorker`.

## База данных

Room, `core/db/MangaDatabase.kt`, файл `hanten-db`. Текущая версия указана в `DATABASE_VERSION`, схемы лежат в `app/schemas`.

| Таблицы | Что хранят |
|---|---|
| `manga`, `tags`, `manga_tags`, `chapters` | Тайтлы, жанры, кэш глав |
| `history`, `stats` | Прогресс чтения, время и страницы |
| `favourites`, `favourite_categories` | Библиотека и папки |
| `bookmarks`, `preferences` | Закладки, настройки отдельных тайтлов |
| `tracks`, `track_logs` | Новые главы и журнал проверок |
| `scrobblings` | Привязки к трекерам |
| `sources`, `external_extension_repos` | Источники, репозитории расширений |
| `download_queue`, `smart_downloads`, `novel_downloads`, `local_index` | Загрузки и локальные файлы |
| `suggestions` | Рекомендации |

История и избранное сначала помечаются удалёнными (`deleted_at`), а стирает их позже `gc()`.

## Источники

`MangaRepository.Factory` выбирает реализацию по типу источника:

| Источник | Репозиторий |
|---|---|
| Парсер из `hanten-parsers` | `ParserMangaRepository` |
| Локальные файлы | `LocalMangaRepository` |
| Расширение Mihon | `MihonMangaRepository` |
| Внешний плагин | `ExternalMangaRepository` |
| Неизвестный | `EmptyMangaRepository` |

**Парсеры.** `MangaLoaderContextImpl` даёт им сеть, cookies, JavaScript и обработку картинок. `MirrorSwitcher` пробует зеркала, если сайт не отвечает, `CachingMangaRepository` держит описания и страницы в памяти. Версия библиотеки указана в строке `parsers` файла `gradle/libs.versions.toml`.

**Расширения.** `MihonExtensionLoader` находит установленные APK, проверяет версию API и подпись и загружает классы через `ChildFirstPathClassLoader`. Пакет `eu.kanade.tachiyomi` — это копия API, который нужен расширениям.

**Ранобэ.** Текстовые источники отдают главу как HTML, а не как список картинок. Используйте `getChapterContent()`, чтобы не угадывать по типу источника.

## Сеть

| Клиент | Где используется |
|---|---|
| `@BaseHttpClient` | Обновления, трекеры, Telegram |
| `@MangaHttpClient` | Парсеры, картинки, загрузки. Построен на первом, добавляет заголовки и ограничения кэша |

- `CloudFlareInterceptor` узнаёт страницу проверки и бросает `CloudFlareProtectedException`. После этого интерфейс показывает кнопку для прохождения проверки.
- `RateLimitInterceptor` ждёт после ответа 429 или бросает `TooManyRequestExceptions`.
- `CurlLoggingInterceptor` работает только в debug-сборке.

## Основные потоки

**Карточка тайтла**

```text
DetailsActivity → DetailsViewModel → DetailsLoadUseCase → MangaDataRepository, источник
```

**Читалка манги**

```text
ReaderActivity → ReaderViewModel → ChaptersLoader → PageLoader → Coil
                       └→ HistoryUpdateUseCase, StatsCollector
```

`PageLoader` загружает до трёх страниц одновременно. Режимы: `STANDARD`, `REVERSED`, `VERTICAL` и `WEBTOON`.

**Читалка ранобэ**

```text
NovelReaderActivity (HTML, EPUB) или PdfReaderActivity (PDF) → NovelStorageManager
```

**Загрузки**

```text
DownloadQueueRepository → DownloadSchedulerWorker → DownloadWorker → LocalMangaOutput (CBZ или папка)
```

**Новые главы**

```text
WorkScheduleManager → TrackWorker → CheckNewChaptersUseCase → TrackingRepository → уведомление
```

**Резервные копии**

`BackupRepository` пишет zip-архив из разделов, перечисленных в `BackupSection`. `PeriodicalBackupService` делает это по расписанию, `TelegramBackupUploader` отправляет файл через бота пользователя. `MihonBackupConverter` читает `.tachibk`.

**Обновление приложения**

`AppUpdateRepository` спрашивает у GitHub последний релиз. `AppUpdateFlow` сравнивает версии, скачивает APK, проверяет его подпись через `AppValidator` и открывает установку.

## Куда добавлять код

| Задача | Куда смотреть |
|---|---|
| Настройка | `core/prefs/AppSettings.kt`, `res/xml/pref_*.xml`, `res/values/strings.xml` |
| Экран | `<feature>/ui`, `AndroidManifest.xml`, `AppRouter` |
| Таблица или столбец | Сущность и DAO, миграция, `DATABASE_VERSION`, схема в `app/schemas` |
| Источник | `hanten-parsers`, затем версия `parsers` в `libs.versions.toml` |
| Трекер | `scrobbling/<service>`, `ScrobblerService`, `ScrobblingModule` |
| Раздел копии | `BackupSection`, `BackupRepository`, `backups/data/model` |
| Фоновая работа | `<feature>/work` или `ui/worker`, `WorkScheduleManager` |

## Что нельзя сломать

1. **Не теряйте `CancellationException`.** Используйте `runCatchingCancellable` вместо `runCatching`.
2. **Никакой сети внутри `withTransaction`.** Трекеры, парсеры и Telegram вызываются вне транзакции.
3. **ID тайтла не зависит от домена.** Иначе история и библиотека потеряются при смене зеркала.
4. **Миграции идут только вверх.** Room не умеет возвращаться к старой версии.
5. **Порядок глав постоянный.** На него рассчитывают читалка и трекер.
6. **Секреты не попадают в git, копии и логи релиза.** Подробнее в [Безопасности](SECURITY.ru.md).
7. **Не удаляйте чужие файлы `*.tmp`** в папке загрузок. Используйте `LocalMangaRepository.cleanup()`.
