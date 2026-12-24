# Security

**English** · [Русский](SECURITY.ru.md)

How Hanten protects data, what it does not protect from, and what to check before a release.

## Lock and passwords

- The app password is not stored. Hanten keeps a PBKDF2 hash with a random salt and 120,000 iterations (HMAC-SHA256, or HMAC-SHA1 on old devices without it).
- The app password, proxy login and password, and the Telegram bot token do not get into backups.
- The lock closes the app screen. It does not encrypt the library or downloaded files.

## Backups

- **The backup file is not encrypted.** Whoever gets it sees the library, history and settings.
- A Telegram backup is sent through the user's own bot. The author of the app does not receive it.
- Android cloud backup excludes the main settings, cookies and tracker tokens.

## Network

- Unencrypted HTTP is allowed because some sources have no HTTPS.
- The app trusts certificates that the user has added to the system. This is needed for proxies, but the owner of such a certificate can read the traffic.
- The option that turns off certificate checks applies only to sources. Updates, trackers and Telegram always use the strict check.
- An update is installed only if it is signed with the Hanten key.

## Extensions

A Mihon or Tachiyomi extension is code that runs inside the app with its permissions.

- If an extension repository is added, the extension's signature is compared with the fingerprints of the added repositories.
- If there are no repositories, there is nothing to compare with, and the extension is loaded without this check.
- A repository opened from a link on a site is added only after confirmation.

Install extensions only from repositories you trust.

## Error reports

- The **Anonymous error reports** switch is shown during the first setup and is on by default there. It can be turned off at any time in **More → Services**, and this takes effect at once.
- A report contains the app version, technical details of the crash or error and the device, and the error text. For source errors, the text is cut to 500 characters. The text may include the address of a page.

## Known limitations

- Tracker tokens are stored in the app's private settings without extra encryption.
- The client secrets of Shikimori and AniList are in the APK, as in any mobile app without its own server. They do not give access to users' accounts.
- `QUERY_ALL_PACKAGES` is needed to find installed extensions.

## Release checklist

- [ ] There are no secrets in the code or history: `gitleaks detect`. Any that are found are revoked, not only deleted.
- [ ] `local.properties`, `sentry.properties` and `*.jks` are not in the index.
- [ ] The APK signature is correct: `apksigner verify --print-certs`.
- [ ] The permissions are as expected: `aapt dump permissions`.
- [ ] A backup contains no `tg_token`, `password` or `secret`.
- [ ] CI logs contain no secrets.
