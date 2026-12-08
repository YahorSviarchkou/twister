#!/usr/bin/env bash
# Fills the Gradle home that wrench uses offline in its sandbox, as the owner
# and with network: a full check with the sandbox's JDK, Gradle home and empty
# mavenLocal resolves everything an offline check needs. Run it once after the
# setup in rules/codex.md and again when dependencies or plugins change.
#
# Usage: codex-gradle-fill.sh [<extra gradle arguments>]
set -euo pipefail

die() { echo "codex-gradle-fill: $*" >&2; exit 2; }

root=$(git -C "$(dirname "$0")" rev-parse --show-toplevel)
common=$(git -C "$root" rev-parse --path-format=absolute --git-common-dir)
home=$(cygpath -m "${CODEX_SANDBOX_HOME:-$(dirname "$(dirname "$common")")/codex-sandbox}")
[ -x "$home/jdk/bin/java.exe" ] || die "copy a JDK 25 to $home/jdk first"
mkdir -p "$home/gradle-home" "$home/m2-empty" "$home/tmp"

export JAVA_HOME="$home/jdk"
export GRADLE_OPTS="-Dorg.gradle.java.installations.paths=$home/jdk"
export JAVA_TOOL_OPTIONS="-Dmaven.repo.local=$home/m2-empty"
cd "$root"
status=0
./gradlew -g "$home/gradle-home" check --rerun-tasks --console=plain "$@" || status=$?
./gradlew -g "$home/gradle-home" --stop -q || true
exit "$status"
