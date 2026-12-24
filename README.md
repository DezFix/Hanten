<div align="center">

<img src="metadata/en-US/icon.png" width="120" alt="Hanten logo">

# Hanten

**Manga, manhwa and light novel reader for Android**

[![Release](https://img.shields.io/github/v/release/DezFix/Hanten?label=release&color=blue)](https://github.com/DezFix/Hanten/releases/latest)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android%206.0%2B-blue)
[![Sources](https://img.shields.io/badge/dynamic/yaml?url=https%3A%2F%2Fraw.githubusercontent.com%2FDezFix%2Fhanten-parsers%2Frefs%2Fheads%2Fmaster%2F.github%2Fsummary.yaml&query=total&label=sources&color=blue)](https://github.com/DezFix/hanten-parsers)

**English** · [Русский](README.ru.md)

[Download](https://github.com/DezFix/Hanten/releases/latest) · [Website](https://dezfix.github.io/hanten/) · [What's new](CHANGELOG.en.md) · [Report a bug](https://github.com/DezFix/Hanten/issues)

</div>

Hanten finds manga and novels on many sites, keeps them in one library and tells you when new chapters come out. No ads and no account. Russian and Ukrainian sources come first, but broken sources in other languages get fixed too when readers report them.

<p align="center">
  <img src="metadata/en-US/images/phoneScreenshots/1.png" width="230" alt="Today screen">
  <img src="metadata/en-US/images/phoneScreenshots/2.png" width="230" alt="Library">
  <img src="metadata/en-US/images/phoneScreenshots/4.png" width="230" alt="Title page">
</p>

## Features

- **Today.** Continue reading, new chapters and an estimated date of the next one on a single screen.
- **Many sources.** About 40 Russian and Ukrainian ones, including Senkuro, Remanga, MangaLib and RanobeLib, plus sources in other languages and [keiyoushi](https://github.com/keiyoushi/extensions) extensions.
- **Library.** Colored folders, filters by status and type, reading progress on every cover.
- **Two readers.** Manga in pages or as a webtoon, novels with themes and background read-aloud.
- **Offline reading.** Chapter downloads and your own CBZ archives.
- **Trackers.** Shikimori, AniList and MyAnimeList.
- **Easy to move in.** Opens backups from Mihon and Tachiyomi (`.tachibk`), Kotatsu and Futon.
- **Privacy.** Incognito mode and a lock with a password or fingerprint.

## Install

1. Download the `.apk` from [Releases](https://github.com/DezFix/Hanten/releases/latest). You need Android 6.0 or newer.
2. Open the file and allow the installation.

The app then finds new versions by itself and installs them from GitHub Releases.

To check that the file is genuine, compare the SHA-256 fingerprint of its certificate:

```text
D3:F2:AB:2D:82:AF:A0:AB:02:D5:F6:83:98:26:84:7D:85:0B:39:F8:02:65:77:7D:EB:DE:AB:E6:79:E3:CC:67
```

## Quick start

1. On the first launch, choose what you read and which sources to use. Here you can also bring your library from another app.
2. Open **Catalog**, find a title and add it to the library.
3. Come back to **Today**: it shows where you stopped and what is new.

## Limitations

- **Sources break.** Sites change and close, so some sources may stop working until they are fixed.
- **Some sites ask for a check.** In that case the app shows a button that opens the site in a built-in browser.
- **Release dates are estimates.** They are calculated from the dates of earlier chapters.
- **Backups are not encrypted.** Keep the file where others cannot get it.

Hanten does not store or distribute content: like a browser, it shows what third-party sites have published. Requests to remove content should go to the owners of those sites. Details are in the [legal position](docs/LEGAL.md).

## Documentation

| Document | What it covers |
|---|---|
| [Architecture](docs/ARCHITECTURE.md) | Code structure, data flows, where to add code |
| [Development](docs/DEVELOPMENT.md) | Build, tests, signing and releases |
| [Security](docs/SECURITY.md) | How data is protected, known limitations, release checklist |
| [Legal position](docs/LEGAL.md) | Content, responsibility, DMCA |
| [Contributing](CONTRIBUTING.md) | How to suggest a change |
| [hanten-parsers](https://github.com/DezFix/hanten-parsers) | Library of sources |

## Build

You need JDK 17 and Android SDK 36.

```bash
git clone https://github.com/DezFix/Hanten.git
cd Hanten
./gradlew assembleDebug
```

The result is `app/build/outputs/apk/debug/app-debug.apk`.

## Support

Hanten is free and has no ads. If you find it useful, you can support it on [Ko-fi](https://ko-fi.com/dezfix).

## License

[GPL-3.0](LICENSE). Authors of the borrowed code are listed in [NOTICE](NOTICE).

Hanten grew out of [Kotatsu](https://github.com/KotatsuApp/Kotatsu) and [Futon](https://github.com/AppFuton/Futon). Thanks also to [Mihon](https://github.com/mihonapp/mihon) and Tachiyomi, [Kotatsu-Redo](https://github.com/Kotatsu-Redo/kotatsu-parsers-redo), [Kototoro](https://github.com/Kototoro-app/Kototoro), [keiyoushi](https://github.com/keiyoushi/extensions), the translators and everyone who reported bugs.
