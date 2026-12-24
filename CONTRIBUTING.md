# Contributing

**English** · [Русский](CONTRIBUTING.ru.md)

Bug reports, fixes and translations are welcome.

## Where to start

| You want to | What to do |
|---|---|
| Fix a bug from an issue | Assign it to yourself or leave a comment |
| Add a feature | Open an issue first, so we can agree on it |
| Add or fix a manga source | Go to [hanten-parsers](https://github.com/DezFix/hanten-parsers) |
| Correct a translation | Edit `app/src/main/res/values*/strings.xml` |

## Rules

- **Performance matters more than beautiful code.**
- **No needless dependencies.** The size of the APK matters.
- **Explain your changes** in the pull request.
- **Keep the documents in pairs.** If you change a document, change its copy in the other language too.

## Before a pull request

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

You do not need Android Studio for this, only JDK 17 and Android SDK 36. Pull requests go to the `devel` branch. CI runs the same checks and attaches a debug APK.

Code style and patterns are described in [AGENTS.md](AGENTS.md), the structure of the project in [Architecture](docs/ARCHITECTURE.md).
