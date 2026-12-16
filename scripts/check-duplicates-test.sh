#!/usr/bin/env bash
# Tests scripts/check-duplicates.sh on a throwaway repository: only the duplicates in the changed lines are reported.
set -euo pipefail

readonly CHECK="$(cd "$(dirname "$0")" && pwd)/check-duplicates.sh"
failures=0
repo=$(mktemp -d)
trap 'rm -rf "$repo"' EXIT

# A function long enough for jscpd, in the file $1, named $2.
function_in() {
  cat >"$1" <<CODE
export function $2(values: number[]): number {
  let total = 0;
  for (const value of values) {
    if (value > 0) {
      total += value * 2;
    } else {
      total -= value / 2;
    }
  }
  return Math.round(total * 100) / 100;
}
CODE
}

# expect <ok|fail> <description> <base>
expect() {
  local outcome=ok
  (cd "$repo" && "$CHECK" "$3" >/dev/null) || outcome=fail
  if [[ $outcome == "$1" ]]; then
    echo "ok   $2"
  else
    echo "FAIL $2: expected $1, got $outcome"
    failures=$((failures + 1))
  fi
}

git -C "$repo" init --quiet
git -C "$repo" -c user.name=test -c user.email=test@example.com commit --quiet --allow-empty -m "chore: start"
function_in "$repo/first.ts" first
git -C "$repo" add first.ts
git -C "$repo" -c user.name=test -c user.email=test@example.com commit --quiet -m "feat: first"

expect ok "nothing changed" HEAD
function_in "$repo/second.ts" second
expect fail "a new file copies an existing one" HEAD
git -C "$repo" add second.ts
git -C "$repo" -c user.name=test -c user.email=test@example.com commit --quiet -m "feat: second"
expect fail "a commit copies an existing file" HEAD~1
expect ok "the duplicate is already there and left untouched" HEAD
echo "// Another file." >"$repo/third.ts"
expect ok "a change elsewhere" HEAD

((failures == 0))
