#!/usr/bin/env bash
# The only way Claude starts Codex. Model, effort and sandbox are fixed here,
# and no extra Codex flags are accepted. The role text from ../codex/<role>.md is put
# in front of the brief.
#
# Usage, brief on stdin:
#   codex-run.sh <dispatcher|caliper|adversary> <checkout> [--astra]
#   codex-run.sh auditor <checkout>
#   codex-run.sh lens <checkout> [<screenshot>]
#   codex-run.sh wrench <checkout>
set -euo pipefail

die() { echo "codex-run: $*" >&2; exit 2; }

[ $# -ge 2 ] && [ $# -le 3 ] || die "expected <role> <checkout> [option]"
role=$1
checkout=$2
option=${3-}
# git -C "" would silently mean the current directory.
[ -n "$checkout" ] || die "empty checkout"

sandbox=read-only
model=gpt-6.2-sol
effort=high
image=()
gradle=no
case $role in
  dispatcher|caliper|adversary)
    case $option in
      '') ;;
      --astra) model=gpt-6.2-astra ;;
      *) die "unknown option: $option" ;;
    esac ;;
  auditor)
    [ -z "$option" ] || die "auditor takes no option"
    model=gpt-6.3-astra ;;
  lens)
    model=gpt-6.1-terra
    effort=high
    ;;
  wrench)
    [ -z "$option" ] || die "wrench takes no option"
    sandbox=workspace-write
    gradle=yes ;;
  *) die "unknown role: $role" ;;
esac

# Only this repository and its worktrees.
common_dir() { git -C "$1" rev-parse --path-format=absolute --git-common-dir; }
[ "$(common_dir "$checkout")" = "$(common_dir "$(dirname "$0")")" ] ||
  die "not a checkout of this repository: $checkout"
root=$(git -C "$checkout" rev-parse --show-toplevel)

# Gradle offline in the wrench sandbox. The sandbox user may not list the
# owner's profile, where JDK 25 and javac fail to resolve real paths, so the
# JDK, the Gradle home, an empty mavenLocal and temp files live in one folder
# outside it: CODEX_SANDBOX_HOME, by default codex-sandbox next to the main
# checkout. codex-gradle-fill.sh prepares it; see rules/codex.md.
roots='[]'
gradle_env=''
if [ "$gradle" = yes ]; then
  home=$(cygpath -m "${CODEX_SANDBOX_HOME:-$(dirname "$(dirname "$(common_dir "$root")")")/codex-sandbox}")
  profile=$(cygpath -m "$USERPROFILE")
  case "${home,,}/" in "${profile,,}"/*) die "CODEX_SANDBOX_HOME must be outside $profile: $home" ;; esac
  [ -x "$home/jdk/bin/java.exe" ] || die "no JDK 25 in $home/jdk; see rules/codex.md"
  [ -d "$home/gradle-home/wrapper/dists" ] || die "no Gradle home in $home; run codex-gradle-fill.sh"
  mkdir -p "$home/m2-empty" "$home/tmp"
  # codex-gradle-fill.sh never runs on this Gradle home, only copies into it.
  # TODO(tw-125): dependency verification would also make a tampered jar fail
  # the build in every other Gradle home.
  roots="[\"$home/gradle-home\",\"$home/tmp\"]"
  gradle_env=",JAVA_HOME=\"$home/jdk\",GRADLE_USER_HOME=\"$home/gradle-home\""
  # The daemon ends a minute after the last build: while it lives, the fill
  # script cannot replace the Gradle home.
  gradle_env+=",GRADLE_OPTS=\"-Dorg.gradle.java.installations.paths=$home/jdk -Dorg.gradle.daemon.idletimeout=60000\""
  gradle_env+=",JAVA_TOOL_OPTIONS=\"-Dmaven.repo.local=$home/m2-empty -Djava.io.tmpdir=$home/tmp\""
  gradle_env+=",TEMP=\"$home/tmp\",TMP=\"$home/tmp\""
fi

# A relative screenshot path belongs to the target checkout.
if [ "$role" = lens ] && [ -n "$option" ]; then
  case $option in /*|?:*) ;; *) option="$root/$option" ;; esac
  [ -f "$option" ] || die "no such screenshot: $option"
  image=(--image "$option")
fi

prompt="$(dirname "$0")/../codex/$role.md"
[ -f "$prompt" ] || die "no role file: $prompt"

log=$(mktemp)
status=0
# safe.directory: the Windows sandbox runs git as another user.
{ cat "$prompt"; printf '
# Brief

'; cat; } | codex exec --cd "$root" --model "$model" --sandbox "$sandbox" \
  -c 'approval_policy="never"' -c "model_reasoning_effort=$effort" \
  -c 'sandbox_workspace_write.network_access=false' \
  -c "sandbox_workspace_write.writable_roots=$roots" \
  -c "shell_environment_policy.set={GIT_CONFIG_COUNT=\"1\",GIT_CONFIG_KEY_0=\"safe.directory\",GIT_CONFIG_VALUE_0=\"$root\"$gradle_env}" \
  - "${image[@]}" 2>"$log" || status=$?
if [ "$status" -ne 0 ]; then
  echo "codex exit $status"
  tail -30 "$log"
fi
rm -f "$log"
exit "$status"
