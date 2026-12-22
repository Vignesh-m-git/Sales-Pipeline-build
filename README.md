# Sales-Pipeline-build

Aura-X: an Android app, written in Java, with a sign-in screen whose checks run on a server (Supabase).

| Folder | What it is |
| --- | --- |
| `app/` | The Android app |
| `supabase/functions/auth-api/` | The server. It checks everything itself and never trusts the app |
| `supabase/migrations/` | The database tables for captchas and attempt limits |
| `supabase/functions/tests/` | Server tests, and a local server for trying the app without Supabase |
| `testdata/` | Example emails and passwords that both the app and the server are tested with |

## Security

| Risk | What stops it |
| --- | --- |
| Weak passwords | At least 12 characters, with upper and lower case, a number and a symbol. No common words, runs like `1234`, or the name from the email address |
| Invalid emails | The format is checked before anything else happens. Whether the address belongs to the person is **not** checked |
| Bots | Signing in and creating an account each need a new picture captcha, which works once and for 5 minutes |
| Guessing passwords | 5 tries per account in 15 minutes, plus limits per network address |
| SQL injection | Input only ever reaches the database as parameters, never as part of a query |
| Header injection | Line breaks and other control characters are refused, and no response header contains user input |
| Stolen phone data | The session is encrypted with a key held in the Android Keystore. Passwords are never stored |

The app contains no Supabase key. It only talks to `auth-api`.

## Building

Every push runs [Build and test](.github/workflows/build.yml), which offers `aura-x.apk` for download on the page of the
run. Each build is signed with a new temporary key, so uninstall the old app before installing a newer one.

To build it yourself, install Android Studio or the Android SDK and run `./gradlew assembleRelease`.

## Tests

```sh
./gradlew test lint                             # the app's rules
cd supabase/functions/tests && deno task test   # the server
```

For the tests that use the app on an emulator, first run `deno task serve` in `supabase/functions/tests`. Its captcha
answer is always `ACE47`. Then run:

```sh
./gradlew connectedDebugAndroidTest -PauthApiUrl=http://10.0.2.2:8787/auth-api
```
