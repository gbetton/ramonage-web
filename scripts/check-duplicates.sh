#!/usr/bin/env bash
# Finds duplicated code with jscpd, over the whole repository, with the options of the review in CI.
#
# Usage:
#   scripts/check-duplicates.sh [<base>]        lists the duplicates that touch a line changed since <base> (HEAD by
#                                               default), in the working tree, untracked files included; the
#                                               duplicates already there and left untouched are not listed
#   scripts/check-duplicates.sh --report <dir>  writes the JSON report of every duplicate in <dir>
#
# A report only: it never fails on duplicates. jscpd compares text, so it also finds the lines that are alike by
# nature, such as imports and the set-up of tests; sharing the code is left to judgment.
set -euo pipefail

readonly JSCPD_VERSION=5.4.3

# Writes the JSON report of jscpd for the repository in the directory $1.
report() {
  npx --yes "jscpd@$JSCPD_VERSION" . \
    --reporters json \
    --output "$1" \
    --min-lines 5 --min-tokens 50 \
    --ignore "**/node_modules/**,**/dist/**,**/build/**,**/coverage/**,**/.git/**" \
    --silent >/dev/null
}

# Prints the lines changed since the base $1, one range per line: "<path> <first> <last>".
changed_lines() {
  git diff --no-renames --unified=0 "$1" -- | awk '
    /^\+\+\+ / { path = substr($0, 7); next }
    /^@@ / {
      split($3, added, ",")
      first = substr(added[1], 2)
      count = (2 in added) ? added[2] : 1
      # No line added, for a removal only.
      if (count > 0) print path, first, first + count - 1
    }'
  # A new file not yet added: every line is new.
  git ls-files --others --exclude-standard | while IFS= read -r path; do
    echo "$path 1 999999"
  done
}

cd "$(git rev-parse --show-toplevel)"

if [[ ${1:-} == --report ]]; then
  report "${2:?usage: $0 --report <dir>}"
  exit 0
fi
base=${1:-HEAD}

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
report "$work"
changed_lines "$base" >"$work/changed.txt"

# Lists each duplicate with a side over a changed line, as "<path>:<first>-<last> duplicates <path>:<first>-<last>".
node - "$work/jscpd-report.json" "$work/changed.txt" <<'EOF'
const fs = require('node:fs');
const [reportPath, changedPath] = process.argv.slice(2);
const changed = fs
  .readFileSync(changedPath, 'utf8')
  .split('\n')
  .filter(Boolean)
  .map((line) => line.match(/^(.*) (\d+) (\d+)$/))
  .map(([, path, first, last]) => ({ path, first: Number(first), last: Number(last) }));
const touched = (side) =>
  changed.some((range) => range.path === side.name && range.first <= side.end && side.start <= range.last);
const found = JSON.parse(fs.readFileSync(reportPath, 'utf8')).duplicates.filter(
  (duplicate) => touched(duplicate.firstFile) || touched(duplicate.secondFile),
);
const where = (side) => `${side.name}:${side.start}-${side.end}`;
for (const duplicate of found) {
  console.log(`${where(duplicate.firstFile)} duplicates ${where(duplicate.secondFile)}`);
}
if (found.length > 0) {
  console.log(`${found.length} duplicated block(s) in the changed lines: share the code where it is really copied.`);
}
EOF
