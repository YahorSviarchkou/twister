#!/usr/bin/env bash
# Prints the Codex usage limits from the newest local session log, so Claude
# can pick Claude agents before a Codex role runs into the limit. Read-only.
# The log format is internal to Codex and may change, so anything missing is
# reported as unknown with exit 0: the check is a hint, not a gate.
#
# Usage: codex-usage.sh
set -euo pipefail

unknown() { echo "codex usage: unknown ($*)"; exit 0; }

[ $# -eq 0 ] || unknown "no arguments expected"

sessions="${CODEX_HOME:-$HOME/.codex}/sessions"
[ -d "$sessions" ] || unknown "no sessions folder: $sessions"

# Newest files first; a bounded number keeps the check fast.
mapfile -t files < <(find "$sessions" -type f -name 'rollout-*.jsonl' -printf '%T@ %p\n' 2>/dev/null |
  sort -rn | head -20 | cut -d' ' -f2-)
[ ${#files[@]} -gt 0 ] || unknown "no session files in $sessions"

# Unescaped quotes before the colon: a brief that quotes a snapshot is a JSON
# string with escaped quotes and does not match.
line=''
file=''
for f in "${files[@]}"; do
  line=$(grep -h '"rate_limits":{' "$f" 2>/dev/null | tail -1 || true)
  if [ -n "$line" ]; then file=$f; break; fi
done
[ -n "$line" ] || unknown "no rate limit snapshot in the newest ${#files[@]} session files"
limits=${line#*\"rate_limits\":\{}

if [[ $line =~ ^\{\"timestamp\":\"([^\"]+)\" ]] && snapshot=$(date -d "${BASH_REMATCH[1]}" '+%Y-%m-%d %H:%M' 2>/dev/null); then
  :
else
  snapshot=$(date -r "$file" '+%Y-%m-%d %H:%M')
fi

window_name() {
  local m=$1
  if [ $((m % 1440)) -eq 0 ]; then echo "$((m / 1440))d"
  elif [ $((m % 60)) -eq 0 ]; then echo "$((m / 60))h"
  else echo "${m}m"
  fi
}

now=$(date +%s)
max=0
out=()
for key in primary secondary; do
  rest=${limits#*\"$key\":\{}
  # Unchanged means the window is absent or null.
  [ "$rest" != "$limits" ] || continue
  window=${rest%%\}*}
  [[ $window =~ \"used_percent\":([0-9.]+) ]] || unknown "no used_percent in $key"
  used=$(awk -v p="${BASH_REMATCH[1]}" 'BEGIN { printf "%d", p + 0.5 }')
  [[ $window =~ \"window_minutes\":([0-9]+) ]] || unknown "no window_minutes in $key"
  name=$(window_name "${BASH_REMATCH[1]}")
  [[ $window =~ \"resets_at\":([0-9]+) ]] || unknown "no resets_at in $key"
  resets=${BASH_REMATCH[1]}
  at=$(date -d "@$resets" '+%Y-%m-%d %H:%M')
  if [ "$resets" -le "$now" ]; then
    out+=("  $name window: 0% used (reset at $at passed)")
    used=0
  else
    out+=("  $name window: $used% used, resets $at")
  fi
  [ "$used" -le "$max" ] || max=$used
done
[ ${#out[@]} -gt 0 ] || unknown "no usage windows in the snapshot"

echo "codex usage: snapshot $snapshot (local time)"
printf '%s\n' "${out[@]}"
echo "  max: $max%"
