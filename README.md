# SocialApp

[![SocialApp-basic](https://github.com/pzverkov/SocialAppScale-Android/actions/workflows/ci-basic.yml/badge.svg)](https://github.com/pzverkov/SocialAppScale-Android/actions/workflows/ci-basic.yml)
[![SocialApp-scale](https://github.com/pzverkov/SocialAppScale-Android/actions/workflows/ci-scale.yml/badge.svg)](https://github.com/pzverkov/SocialAppScale-Android/actions/workflows/ci-scale.yml)

A two-screen Android marketplace app, kept as two variants in one repository.

| Variant | Role |
| --- | --- |
| [`SocialApp-basic`](SocialApp-basic/) | Lean single-module reference - the smallest build that does the job. |
| [`SocialApp-scale`](SocialApp-scale/) | Production-shaped variant, structured for the multi-module split. |

Both variants build from the same baseline today. `SocialApp-scale` is the track for production hardening and the `:core:*` / `:feature:*` module split; `SocialApp-basic` stays the lean reference. Each variant carries its own `README.md` and `ARCHITECTURE.md` with the full detail.

## Architecture

Both variants side by side: `SocialApp-basic`'s single-module package layers against `SocialApp-scale`'s Gradle module split.

![Architecture diagram comparing the basic and scale variants](docs/architecture-diagram.svg)

Source: [`docs/architecture-diagram.drawio`](docs/architecture-diagram.drawio), editable in [draw.io](https://app.diagrams.net/).

## Build

Each variant is a standalone Gradle build. Pick one and run its wrapper:

```
cd SocialApp-scale          # or SocialApp-basic
./gradlew :app:assembleDebug
```

Requirements: an Android SDK (`compileSdk 37.2`) and JDK 17. The Gradle daemon is pinned to a JDK 17 toolchain and auto-provisions it via the foojay resolver, so a matching `JAVA_HOME` is not required.

The build cache, configuration cache, and parallel execution are on by default (`gradle.properties`), so repeat builds reuse task outputs and rebuild only what changed.

A local mock API serves the item data:

```
cd SocialApp-scale && node mock-server/server.js   # emulator reaches it at http://10.0.2.2:3000
```

## Layout

```
SocialApp/
  gradle/libs.versions.toml   # dependency and plugin versions for SocialApp-basic
  SocialApp-basic/            # standalone Gradle build
  SocialApp-scale/            # standalone Gradle build
```

Each variant owns its version catalog: `SocialApp-basic` imports `gradle/libs.versions.toml`, `SocialApp-scale` keeps `SocialApp-scale/gradle/libs.versions.toml`. Everything else (wrapper, build scripts, app code) is per-variant.

## More

- Building, testing, and quality gates: [CONTRIBUTING.md](CONTRIBUTING.md)
- Security policy: [SECURITY.md](SECURITY.md)
- License: [MIT](LICENSE)
