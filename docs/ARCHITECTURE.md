# Architecture

**English** · [Русский](ARCHITECTURE.ru.md)

Where things are in the code, how data moves and where to add something new. Code style and Hilt, Flow and Worker patterns are in [AGENTS.md](../AGENTS.md).

## In short

Hanten is written in Kotlin with ViewBinding, Hilt, Room, OkHttp and Coil. It consists of two repositories:

| Repository | What is inside | How it gets into the APK |
|---|---|---|
| `Hanten` | The app: interface, database, downloads, trackers, backups, readers | The `:app` module |
| [`hanten-parsers`](https://github.com/DezFix/hanten-parsers) | Source parsers and their common API | The JitPack dependency `com.github.DezFix:hanten-parsers` |

The path of data:

```text
screen → ViewModel → use case → repository → Room, parser or network
```

## Packages

Everything is in `app/src/main/kotlin/hanten/wre/app/`.

| Package | What it does |
|---|---|
| `core` | Database, network, cache, settings, common interface classes |
| `main` | `MainActivity`, navigation, first setup, app lock |
| `today`, `upcoming` | The **Today** tab and the forecast of new chapters |
| `explore`, `search`, `remotelist` | Catalog, search, title list of a source |
| `list`, `filter` | Common lists, filters and sorting |
| `favourites`, `history`, `bookmarks` | Library and folders, history, bookmarks |
| `details`, `alternatives` | Title page, chapters, other sources of the title |
| `reader` | Manga reader |
| `novel` | Novel reader (HTML, EPUB, PDF), read-aloud, offline novels |
| `download`, `local` | Download queue, local files |
| `tracker` | Check for new chapters, notifications |
| `scrobbling` | Shikimori, AniList, MyAnimeList |
| `backups` | Backup, restore, import from Mihon, sending to Telegram |
| `profile`, `stats`, `suggestions` | Level and achievements, statistics, recommendations |
| `mihon` | Compatibility with Mihon and Tachiyomi extensions |
| `settings`, `more`, `widget` | Settings, the **More** tab, home screen widgets |
| `sync` | Synchronization. Turned off: `is_sync_enabled=false`, there is no server |

Large features are divided the same way: `data` holds tables, DAO and repositories, `domain` holds logic, `ui` holds screens and ViewModels.

In `core`, look here first:

| Package | What it holds |
|---|---|
| `core/db` | `MangaDatabase`, DAO, tables, migrations |
| `core/network` | OkHttp clients, interceptors, cookies, DNS over HTTPS, proxy |
| `core/parser` | `MangaRepository` and its implementations, `MirrorSwitcher` |
| `core/prefs` | `AppSettings`, `SourceSettings` |
| `core/github` | Search for updates and their installation |

## App start

`HantenApp` extends `core/BaseApp.kt`. On start it:

1. applies the theme;
2. turns on error reports, if the user allows them;
3. adds Conscrypt for TLS 1.3 on Android older than 10;
4. loads the extensions and schedules background work.

Periodic work is set up in `WorkScheduleManager`. The main workers are `TrackWorker`, `DownloadSchedulerWorker`, `DownloadWorker`, `NovelDownloadWorker`, `SuggestionsWorker` and `LocalStorageCleanupWorker`.

## Database

Room, `core/db/MangaDatabase.kt`, the `hanten-db` file. The current version is in `DATABASE_VERSION`, the schemas are in `app/schemas`.

| Tables | What they store |
|---|---|
| `manga`, `tags`, `manga_tags`, `chapters` | Titles, genres, chapter cache |
| `history`, `stats` | Reading progress, time and pages |
| `favourites`, `favourite_categories` | Library and folders |
| `bookmarks`, `preferences` | Bookmarks, settings of separate titles |
| `tracks`, `track_logs` | New chapters and the log of checks |
| `scrobblings` | Links to trackers |
| `sources`, `external_extension_repos` | Sources, extension repositories |
| `download_queue`, `smart_downloads`, `novel_downloads`, `local_index` | Downloads and local files |
| `suggestions` | Recommendations |

History and favourites are first marked as deleted (`deleted_at`) and removed later by `gc()`.

## Sources

`MangaRepository.Factory` chooses the implementation by the type of source:

| Source | Repository |
|---|---|
| Parser from `hanten-parsers` | `ParserMangaRepository` |
| Local files | `LocalMangaRepository` |
| Mihon extension | `MihonMangaRepository` |
| External plugin | `ExternalMangaRepository` |
| Unknown | `EmptyMangaRepository` |

**Parsers.** `MangaLoaderContextImpl` gives them the network, cookies, JavaScript and image processing. `MirrorSwitcher` tries mirrors when a site does not respond, `CachingMangaRepository` keeps details and pages in memory. The version of the library is the `parsers` line in `gradle/libs.versions.toml`.

**Extensions.** `MihonExtensionLoader` finds installed APKs, checks the API version and signature, and loads the classes through `ChildFirstPathClassLoader`. The `eu.kanade.tachiyomi` package is a copy of the API that extensions need.

**Novels.** Text sources return a chapter as HTML, not as a list of images. Use `getChapterContent()` to avoid guessing by the type of source.

## Network

| Client | Where it is used |
|---|---|
| `@BaseHttpClient` | Updates, trackers, Telegram |
| `@MangaHttpClient` | Parsers, images, downloads. Built on the first one, adds headers and cache limits |

- `CloudFlareInterceptor` recognises a check page and throws `CloudFlareProtectedException`. The interface then shows the button for passing the check.
- `RateLimitInterceptor` waits after a 429 response or throws `TooManyRequestExceptions`.
- `CurlLoggingInterceptor` works only in debug builds.

## Main flows

**Title page**

```text
DetailsActivity → DetailsViewModel → DetailsLoadUseCase → MangaDataRepository, source
```

**Manga reader**

```text
ReaderActivity → ReaderViewModel → ChaptersLoader → PageLoader → Coil
                       └→ HistoryUpdateUseCase, StatsCollector
```

`PageLoader` loads up to three pages at a time. The modes are `STANDARD`, `REVERSED`, `VERTICAL` and `WEBTOON`.

**Novel reader**

```text
NovelReaderActivity (HTML, EPUB) or PdfReaderActivity (PDF) → NovelStorageManager
```

**Downloads**

```text
DownloadQueueRepository → DownloadSchedulerWorker → DownloadWorker → LocalMangaOutput (CBZ or folder)
```

**New chapters**

```text
WorkScheduleManager → TrackWorker → CheckNewChaptersUseCase → TrackingRepository → notification
```

**Backups**

`BackupRepository` writes a zip archive of sections listed in `BackupSection`. `PeriodicalBackupService` does this on a schedule, `TelegramBackupUploader` sends the file through the user's bot. `MihonBackupConverter` reads `.tachibk`.

**App update**

`AppUpdateRepository` asks GitHub for the latest release. `AppUpdateFlow` compares versions, downloads the APK, checks its signature with `AppValidator` and opens the installation.

## Where to add code

| Task | Where to look |
|---|---|
| Setting | `core/prefs/AppSettings.kt`, `res/xml/pref_*.xml`, `res/values/strings.xml` |
| Screen | `<feature>/ui`, `AndroidManifest.xml`, `AppRouter` |
| Table or column | The entity and DAO, a migration, `DATABASE_VERSION`, the schema in `app/schemas` |
| Source | `hanten-parsers`, then the `parsers` version in `libs.versions.toml` |
| Tracker | `scrobbling/<service>`, `ScrobblerService`, `ScrobblingModule` |
| Backup section | `BackupSection`, `BackupRepository`, `backups/data/model` |
| Background work | `<feature>/work` or `ui/worker`, `WorkScheduleManager` |

## What not to break

1. **Do not swallow `CancellationException`.** Use `runCatchingCancellable` instead of `runCatching`.
2. **No network inside `withTransaction`.** Trackers, parsers and Telegram are called outside a transaction.
3. **A title's ID does not depend on the domain.** Otherwise history and the library are lost when a mirror changes.
4. **Migrations only go up.** Room cannot return to an older version.
5. **Chapter order is stable.** The reader and the tracker rely on it.
6. **Secrets stay out of git, backups and release logs.** Details are in [Security](SECURITY.md).
7. **Do not delete other people's `*.tmp` files** in the download folder. Use `LocalMangaRepository.cleanup()`.
