#!/usr/bin/env bash
# Fills the Gradle home that wrench uses offline in its sandbox, as the owner
# and with network: a full check with the sandbox's JDK and an empty mavenLocal
# resolves everything an offline check needs. Run it once after the setup in
# rules/codex.md and again when dependencies or plugins change.
#
# The check runs on gradle-owner, which the sandbox cannot write, and the
# result is copied to gradle-home. Nothing ever goes the other way, so what
# the sandbox leaves in its home (jars, init scripts) never runs as the owner.
# The checkout is another matter: run this on one whose changes are reviewed.
#
# Usage: codex-gradle-fill.sh [<extra gradle arguments>]
set -euo pipefail

die() { echo "codex-gradle-fill: $*" >&2; exit 2; }

root=$(git -C "$(dirname "$0")" rev-parse --show-toplevel)
common=$(git -C "$root" rev-parse --path-format=absolute --git-common-dir)
home=$(cygpath -m "${CODEX_SANDBOX_HOME:-$(dirname "$(dirname "$common")")/codex-sandbox}")
[ -x "$home/jdk/bin/java.exe" ] || die "copy a JDK 25 to $home/jdk first"
owner="$home/gradle-owner"
mkdir -p "$owner" "$home/gradle-home" "$home/m2-empty" "$home/tmp"

export JAVA_HOME="$home/jdk"
export GRADLE_OPTS="-Dorg.gradle.java.installations.paths=$home/jdk"
export JAVA_TOOL_OPTIONS="-Dmaven.repo.local=$home/m2-empty"
cd "$root"
status=0
./gradlew -g "$owner" check --rerun-tasks --console=plain "$@" || status=$?
./gradlew -g "$owner" --stop -q || true
# Mirrored: what only the sandbox's home has is deleted. Robocopy reports
# success as 0 to 7. A failed check still leaves what it has downloaded.
copied=0
MSYS2_ARG_CONV_EXCL='*' robocopy "$(cygpath -w "$owner")" "$(cygpath -w "$home/gradle-home")" \
  /MIR /XD daemon /XF '*.lock' /R:2 /W:2 /MT:8 /NFL /NDL /NJH /NP || copied=$?
[ "$copied" -lt 8 ] || die "could not copy $owner to $home/gradle-home (robocopy $copied)"
exit "$status"
