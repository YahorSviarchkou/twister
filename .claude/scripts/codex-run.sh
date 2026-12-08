#!/usr/bin/env bash
# The only way Claude starts Codex. Model, effort and sandbox are fixed here,
# and no extra Codex flags are accepted. The role text from ../codex/<role>.md is put
# in front of the brief.
#
# Usage, brief on stdin:
#   codex-run.sh <dispatcher|caliper> <checkout> [--astra]
#   codex-run.sh lens <checkout> [<screenshot>]
#   codex-run.sh <adversary|wrench> <checkout>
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
case $role in
  dispatcher|caliper)
    case $option in
      '') ;;
      --astra) model=gpt-6.2-astra ;;
      *) die "unknown option: $option" ;;
    esac ;;
  lens)
    model=gpt-6.1-terra
    effort=high
    ;;
  adversary)
    [ -z "$option" ] || die "adversary takes no option"
    model=gpt-6.2-astra ;;
  wrench)
    [ -z "$option" ] || die "wrench takes no option"
    sandbox=workspace-write ;;
  *) die "unknown role: $role" ;;
esac

# Only this repository and its worktrees.
common_dir() { git -C "$1" rev-parse --path-format=absolute --git-common-dir; }
[ "$(common_dir "$checkout")" = "$(common_dir "$(dirname "$0")")" ] ||
  die "not a checkout of this repository: $checkout"
root=$(git -C "$checkout" rev-parse --show-toplevel)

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
  -c 'sandbox_workspace_write.writable_roots=[]' \
  -c "shell_environment_policy.set={GIT_CONFIG_COUNT=\"1\",GIT_CONFIG_KEY_0=\"safe.directory\",GIT_CONFIG_VALUE_0=\"$root\"}" \
  - "${image[@]}" 2>"$log" || status=$?
if [ "$status" -ne 0 ]; then
  echo "codex exit $status"
  tail -30 "$log"
fi
rm -f "$log"
exit "$status"
