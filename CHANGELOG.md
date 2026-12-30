# Changelog

All notable changes are listed here, newest first. The format follows Keep a Changelog and versions follow semantic versioning. The tag, the release title, and `versionName` in `SocialApp-scale/app/build.gradle.kts` always match.

## [Unreleased]

## [1.2.0] - 2026-12-30

Release builds no longer call a domain that anyone can register, so replace 1.1.0 and earlier. The scale app also shows the last saved items when the backend does not answer. `https://socialapp.app/item/...` links no longer open the app; shared `socialapp://` links keep working.

### Security
- Release builds and `https` item links use `socialapp.example`, a reserved name. The earlier placeholder, `socialapp.app`, is a domain that anyone can register.

### Added
- SocialApp-scale keeps the last good item list. When the network or the server fails, the list, favorites and item screens show it with a notice.

### Changed
- A read that loses its connection or gets a 502, 503 or 504 retries once after a short random delay. Timeouts and 4xx responses fail straight away.
- SocialApp-basic moves to Retrofit 3.0.0 and OkHttp 5.5.1.

## [1.1.0] - 2026-12-27

The list screen keeps your place when Android kills the app, favorites survive quick double taps and no network call hangs longer than 30 seconds. Nothing to act on.

### Added
- Search text, filter and grid layout survive process death.
- A scaling guide for 1M, 5M and 10M+ users (SocialApp-scale/docs/SCALING.md).
- The Room version 1 schema in both variants, the base for future migration tests.

### Fixed
- Two quick taps on a favorite no longer add it twice.
- Each HTTP call now ends after 30 seconds.

### Security
- guava 33.8.0 in SocialApp-scale replaces 32.0.0 (GHSA-xxph-c9ww-hj94).
- GitHub now receives the dependencies that ship in each APK, so Dependabot alerts cover transitive ones.

### Changed
- AGP 9.5.3 and compile SDK 37.2 in both variants. targetSdk stays 36 and JDK 17 stays the baseline.
- Kotlin 2.4.21, Compose BOM 2026.12, navigation 2.10.2 and Hilt 2.61. SocialApp-scale also moves to Metro 1.6.1.
- core-ktx 1.20.0 and Roborazzi 1.82.0.
- Dependabot opens at most two Gradle PRs a month and skips patch releases.

### Known limits
- Kotlin 2.5 and Coil 3.7 wait until CodeQL and Hilt support Kotlin 2.5.

## [1.0.1] - 2026-12-06

Dependency refresh, nothing to act on. The app behaves as in 1.0.0; the build moves to Gradle 9.9.2 and newer test and library versions.

### Changed
- Gradle 9.9.2 in both variants, with the distribution checksum pinned.
- okhttp 5.5.1, coil 3.6.3, hilt 2.60.1, room 2.8.5, kotlinx-serialization-json 1.13.0 and kover 0.9.11 where each variant uses them.
- roborazzi 1.79.0 and robolectric 4.18.1 for the screenshot tests.
- Dependency checksums regenerated for both variants.
- CodeQL action 4.39.4.
- The scale build gets a 6g Gradle heap so the screenshot androidTest dex merge fits.

### Known limits
- AGP 9.5, navigation 2.10 and lifecycle 2.11 are held: they need JDK 21 and compileSdk 37.

## [1.0.0] - 2026-11-16

First tagged release of the `SocialApp-scale` variant. It is a reference app, so the release APK is unsigned and ships with a build provenance attestation instead.

### Added
- Jetpack Compose marketplace app with item list and detail screens, debounced search, favorites in Room, and deep links with share attribution.
- Multi-module layout (`:core:*`, `:feature:*`) with Metro DI, convention plugins, and a build rule that rejects feature-to-feature and core-to-feature dependencies.
- On-device AI in `:core:ai`: description summarization and image description through Gemini Nano where the device supports it, and on-device translation everywhere.
- One shared OkHttp client for Retrofit and Coil, baseline profile generation, and a Store interceptor seam for crash breadcrumbs.
- Supply chain controls: actions pinned to commit SHAs, read-only workflow token, CodeQL on every pull request, Dependabot grouped by version family, a pinned Gradle distribution checksum, and one required gate check per variant.

### Known limits
- Cleartext HTTP to the local mock server is enabled for development (see SECURITY.md).
- The release APK is unsigned. Verify it with `gh attestation verify <apk> --repo pzverkov/SocialAppScale-Android`.

[Unreleased]: https://github.com/pzverkov/SocialAppScale-Android/compare/v1.2.0...HEAD
[1.2.0]: https://github.com/pzverkov/SocialAppScale-Android/releases/tag/v1.2.0
[1.1.0]: https://github.com/pzverkov/SocialAppScale-Android/releases/tag/v1.1.0
[1.0.1]: https://github.com/pzverkov/SocialAppScale-Android/releases/tag/v1.0.1
[1.0.0]: https://github.com/pzverkov/SocialAppScale-Android/releases/tag/v1.0.0
