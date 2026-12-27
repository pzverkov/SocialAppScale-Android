# Contributing

This repository hosts two variants of the same app. Both are standalone Gradle builds with their own dependency catalogs.

## Prerequisites

- Android SDK with `compileSdk 37.2`
- JDK 17 (the Gradle daemon pins and auto-provisions it; a matching `JAVA_HOME` is not required). JDK 17 is the baseline for both variants: a dependency that needs a newer JDK waits unless it closes a security issue.

## Working on a variant

Each variant builds in isolation:

```
cd SocialApp-scale          # or SocialApp-basic
./gradlew :app:assembleDebug
```

## Quality gates

A change is ready when these pass in the variant you touched:

```
./gradlew testDebugUnitTest    # unit tests
./gradlew koverVerify          # coverage floor: 65% line, 60% branch
./gradlew lintDebug            # lint runs with abortOnError
```

Instrumentation tests need a device or emulator:

```
./gradlew connectedDebugAndroidTest
```

## Continuous integration

GitHub Actions runs the same gates (`lintDebug`, `testDebugUnitTest`, `koverVerify`, `assembleDebug`) on every pull request and on `main`. The workflows are path-filtered per variant, so a change touching only one project (or only docs) builds only what it affects. A change to the root catalog (`gradle/**`) triggers `SocialApp-basic`. A green checkmark on the PR means the gates passed.

## Dependency versions

Plugin and library versions live in `gradle/libs.versions.toml` (`SocialApp-basic`) and `SocialApp-scale/gradle/libs.versions.toml` (`SocialApp-scale`). Bump them in the catalog of the variant you change, then confirm that variant builds and passes the gates.

## Dependency checksums

Each variant pins the SHA-256 of every dependency in `gradle/verification-metadata.xml`, and Gradle fails the build when a download does not match. After any dependency or plugin bump, regenerate the file and commit it with the bump:

```
scripts/update-verification-metadata.sh SocialApp-scale    # or SocialApp-basic
```

Review the diff: only the bumped components should change. A Dependabot PR that fails with "Dependency verification failed" needs this step before it can merge. To run it on GitHub, start `gh workflow run verification-metadata.yml --ref <dependabot branch>`, then start the checks by re-pushing the bot commit under your own login: `gh pr checkout <number> && git commit --amend --no-edit && git push --force-with-lease`.

## Conventions

Each variant's `ARCHITECTURE.md` documents the design rules and the feature-onboarding playbook: state as a sealed interface, repository interfaces in `domain` and implementations in `data`, fakes over mocks, UI models separate from domain models. Match them.

## Commits and pull requests

- Write commit subjects in plain, lowercase, imperative form ("add favorites cache", not "Added favorites cache").
- Keep a change focused, and separate refactoring from behavior changes.
- Open a pull request once the quality gates pass, and describe what changed and why.
