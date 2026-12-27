#!/bin/sh
# Regenerates gradle/verification-metadata.xml for a variant after a dependency bump.
# Usage: scripts/update-verification-metadata.sh SocialApp-scale
# Runs every task CI and the release workflow use, against fresh downloads, so the file covers them all.
# Gradle records aapt2 for the host OS only, so the last step adds the other one (Mac and Linux).
set -eu
variant="${1:?usage: $0 SocialApp-basic|SocialApp-scale}"
cd "$(dirname "$0")/../$variant"
tasks="lintDebug testDebugUnitTest koverVerify assembleDebug assembleRelease assembleAndroidTest"
[ "$variant" = "SocialApp-scale" ] && tasks="$tasks :baselineprofile:assemble"
# shellcheck disable=SC2086
status=0
./gradlew --write-verification-metadata sha256 --refresh-dependencies --no-configuration-cache --continue $tasks || status=$?
python3 ../scripts/add-aapt2-checksums.py gradle/verification-metadata.xml
exit "$status"
