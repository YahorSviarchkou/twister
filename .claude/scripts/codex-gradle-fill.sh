#!/usr/bin/env bash
# Fills the Gradle home that wrench uses offline in its sandbox, as the owner
# and with network: a full check with the sandbox's JDK and an empty mavenLocal
# resolves everything an offline check needs. Run it once after the setup in
# rules/codex.md and again when dependencies or plugins change.
#
# The check runs on gradle-owner, which the sandbox cannot write, and the
# result takes the place of gradle-home as a whole. Nothing ever goes the other
# way, so what the sandbox leaves in its home (jars, init scripts) never runs
# as the owner. The checkout must be clean: what it holds runs as the owner
# too, so commit only what you have reviewed. A failed check changes nothing.
#
# Usage: codex-gradle-fill.sh [<extra gradle arguments>]
set -euo pipefail

die() { echo "codex-gradle-fill: $*" >&2; exit 2; }

root=$(git -C "$(dirname "$0")" rev-parse --show-toplevel)
common=$(git -C "$root" rev-parse --path-format=absolute --git-common-dir)
home=$(cygpath -m "${CODEX_SANDBOX_HOME:-$(dirname "$(dirname "$common")")/codex-sandbox}")
[ -x "$home/jdk/bin/java.exe" ] || die "copy a JDK 25 to $home/jdk first"
[ -z "$(git -C "$root" status --porcelain)" ] ||
  die "$root has changes that are not committed; review and commit them, or use a clean worktree"
owner="$home/gradle-owner"
mkdir -p "$owner" "$home/m2-empty" "$home/tmp"

export JAVA_HOME="$home/jdk"
export GRADLE_OPTS="-Dorg.gradle.java.installations.paths=$home/jdk"
export JAVA_TOOL_OPTIONS="-Dmaven.repo.local=$home/m2-empty"
cd "$root"
status=0
./gradlew -g "$owner" check --rerun-tasks --console=plain "$@" || status=$?
./gradlew -g "$owner" --stop -q || true
[ "$status" -eq 0 ] || { echo "codex-gradle-fill: the check failed, gradle-home stays as it was" >&2; exit "$status"; }

# Copied beside the old home and put in its place by renaming, so the sandbox
# has one whole home at any time. Robocopy reports success as 0 to 7.
sandbox="$home/gradle-home"
rm -rf "$sandbox.new"
copied=0
MSYS2_ARG_CONV_EXCL='*' robocopy "$(cygpath -w "$owner")" "$(cygpath -w "$sandbox.new")" \
  /E /XD daemon .tmp /XF '*.lock' /R:2 /W:2 /MT:8 /NFL /NDL /NJH /NJS /NP || copied=$?
[ "$copied" -lt 8 ] || die "could not copy $owner (robocopy $copied); gradle-home stays as it was"
rm -rf "$sandbox.old"
if [ -e "$sandbox" ]; then
  mv "$sandbox" "$sandbox.old" || die "$sandbox is in use; stop wrench and its Gradle daemon and run this again"
fi
mv "$sandbox.new" "$sandbox"
rm -rf "$sandbox.old"
