# Build Vitreo

[Documentation](docs/README.md) · [Testing](docs/development/TESTING.md) · [Releasing](docs/development/RELEASING.md)

## Toolchain

| Component | Project configuration |
| --- | --- |
| JDK | 17 in CI; local builds also verified with 21 |
| Android SDK / build tools | Platform 35 / 35.0.0, plus platform-tools |
| Android Gradle Plugin / Gradle | 8.9.3 / 8.11.1 |
| Kotlin / Compose plugin | 2.1.21 |
| Compose BOM | 2025.04.01 |
| Minimum / target Android API | 31 / 35 |
| Python | 3.10+ for bootstrap and repository checks |

Configure JAVA_HOME and ANDROID_HOME, accept the Android SDK licenses and put
platform-tools on PATH. The first build needs network access for Gradle and Maven
dependencies. Runtime news and updates are independent of build-time downloads.

## Build and verify

```sh
python3 scripts/check_project.py
python3 scripts/check_docs.py
python3 -m unittest discover -s tests -q
bash gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:assemblePreview
```

The optimized test APK is `app/build/outputs/apk/preview/app-preview.apk`.
`:app:assembleDebug` produces `app/build/outputs/apk/debug/app-debug.apk`.
Use Android Studio or the same commands from a configured shell. On Windows,
`gradlew.bat` uses Python from PATH.

| Variant | App ID | Purpose |
| --- | --- | --- |
| Release | dev.vitreo.launcher | Signed production APK; requires the private signing configuration |
| Preview | dev.vitreo.launcher.preview | Optimized, non-debuggable test build with a development signature |
| Debug | dev.vitreo.launcher.debug | Development and instrumentation |

Release and Preview are separate installations. For stable key continuity,
required signing variables and migrating a test layout, see [Signing](docs/development/SIGNING.md).

## Gradle bootstrap

The repository's text bootstrap, `scripts/gradle_bootstrap.py`, uses installed
Gradle 8.11.1 or downloads the official ZIP and verifies its SHA-256 before
extracting it. It is not a complete official wrapper with gradle-wrapper.jar.
Actions supplies the same Gradle version through setup-gradle.

The distribution checksum is
`f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6`.
The configured URL/checksum live in `gradle/wrapper/gradle-wrapper.properties`.
Check [Gradle's published checksums](https://gradle.org/release-checksums/) when changing it.

Full device commands and optional probes are in [Testing](docs/development/TESTING.md).
Versioning, signed workflows and publication recovery are in [Releasing](docs/development/RELEASING.md).

## Coordinated upgrades

Keep the Kotlin Android and Compose plugins on the same release. The move to
Kotlin 2.4 needs a compatible Android Gradle Plugin. Core 1.19.1 and Compose
UI 1.12.1 (BOM 2026.09.00) require compile SDK 37 and AGP 9.1 or later.
Revisit the Dependabot exclusions together with that migration. A Gradle
major upgrade must also update the text bootstrap, checksum checks and CI
pins together. A generated wrapper script alone would require a missing JAR.

## Keyboard assets

The offline tables are checked in. To rebuild them, check out FlorisBoard
v0.5.2 separately and run `python3 scripts/import_keyboard.py /path/to/florisboard`.
The importer only reads the local checkout. Run the keyboard JVM tests after
regenerating the data and review upstream licensing before updating versions.

LiteRT 2.5.0 also requires newer Kotlin metadata support. Upgrade it with
the toolchain. Gradle wrapper version PRs are excluded because they replace
the custom bootstrap and break the distribution checksum check.

Regenerate the emoji groups with `python3 scripts/import_emoji.py /path/to/emoji-test.txt`
using [Unicode Emoji 17.0](https://www.unicode.org/Public/17.0.0/emoji/emoji-test.txt).
The source is separate from the FlorisBoard checkout.
