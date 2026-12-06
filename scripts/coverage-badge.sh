#!/usr/bin/env bash
# Writes the shields.io endpoint file of a coverage badge, read by the badges of README.md.
#
# Usage:
#   scripts/coverage-badge.sh <label> <percent> <output.json>   for example: "back end coverage" 98.2382 backend.json
set -euo pipefail
export LC_ALL=C

if (($# != 3)) || [[ ! $2 =~ ^[0-9]+(\.[0-9]+)?$ ]]; then
  echo "usage: $0 <label> <percent> <output.json>" >&2
  exit 2
fi
label=$1
percent=$(printf '%.1f' "$2")
output=$3

# The usual coverage colors of shields.io, by steps of 10 %: they do not depend on the minimum that CI enforces.
color=red
for step in 50:orange 60:yellow 70:yellowgreen 80:green 90:brightgreen; do
  if awk "BEGIN { exit !($percent >= ${step%%:*}) }"; then
    color=${step#*:}
  fi
done

printf '{"schemaVersion":1,"label":"%s","message":"%s%%","color":"%s"}\n' "$label" "$percent" "$color" >"$output"
