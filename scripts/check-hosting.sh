#!/usr/bin/env bash
# Checks the headers that Firebase Hosting sends with the configuration of firebase.json: it serves a throwaway
# front end with the hosting emulator, then requests the entry page, app routes and a built file.
#
# Usage: scripts/check-hosting.sh
# Needs Node.js (npx) and jq. The Firebase CLI runs at the version of the deploy workflow.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
# Only the version number, without quotes or a trailing comment.
version=$(sed -nE 's/^ *FIREBASE_TOOLS_VERSION: *"?([0-9][^" #]*).*/\1/p' .github/workflows/deploy.yml)
if [[ -z $version ]]; then
  echo "FIREBASE_TOOLS_VERSION not found in .github/workflows/deploy.yml" >&2
  exit 1
fi

work=$(mktemp -d)
emulator=
# Stops the emulator with the processes npx started for it (its process group), whatever their exit status.
cleanup() {
  if [[ -n $emulator ]]; then
    kill -- "-$emulator" 2>/dev/null || true
    wait "$emulator" 2>/dev/null || true
  fi
  rm -rf "$work"
}
trap cleanup EXIT

# The front end as Vite builds it: an entry page and hashed files under assets/.
mkdir -p "$work/public/assets"
echo '<!doctype html><title>app</title>' >"$work/public/index.html"
echo 'console.log("app")' >"$work/public/assets/index-abc123.js"

# Prints a port that is free now: each emulator gets its own, so that another run or server cannot answer instead.
free_port() {
  node -e 'const s = require("net").createServer().listen(0, "127.0.0.1", () => { process.stdout.write(`${s.address().port}`); s.close() })'
}

# The real hosting configuration, served from the throwaway front end.
jq --argjson hosting "$(free_port)" --argjson hub "$(free_port)" --argjson logging "$(free_port)" '
  .hosting.public = "public"
  | .emulators = { hosting: { host: "127.0.0.1", port: $hosting }, hub: { host: "127.0.0.1", port: $hub },
      logging: { host: "127.0.0.1", port: $logging }, ui: { enabled: false } }' \
  firebase.json >"$work/firebase.json"

# In a process group of its own (job control), so that the cleanup stops all of it.
set -m
(cd "$work" && exec npx --yes "firebase-tools@$version" emulators:start --only hosting --project demo-hosting-check \
  --config firebase.json) >"$work/emulator.log" 2>&1 &
emulator=$!
set +m
for _ in $(seq 1 120); do
  grep -q "All emulators ready" "$work/emulator.log" && break
  if ! kill -0 "$emulator" 2>/dev/null; then
    cat "$work/emulator.log" >&2
    exit 1
  fi
  sleep 1
done
# The address the emulator reports: it moves to another port when the one asked for is taken. Only its host and
# port are kept, as the log may wrap the address in color codes.
url=$(grep "Local server:" "$work/emulator.log" | grep -oE 'http://[0-9.]+:[0-9]+' | head -n 1 || true)
if [[ -z $url ]]; then
  cat "$work/emulator.log" >&2
  exit 1
fi

failures=0

# expect <path> <header name> <expected value>
expect() {
  local path=$1 name=$2 expected=$3 actual
  # A request that fails or hangs shows up as a missing header.
  actual=$(curl --silent --head --max-time 10 "$url$path" |
    tr -d '\r' | awk -v name="$name" 'tolower($1) == tolower(name) ":" { sub(/^[^:]*: */, ""); print }' || true)
  if [[ $actual == "$expected" ]]; then
    echo "ok   $path $name: $expected"
  else
    echo "FAIL $path $name: expected '$expected', got '$actual'"
    failures=$((failures + 1))
  fi
}

# The entry page, whatever URL it is opened at: a browser always checks for a new version after a deployment.
for path in / /index.html /clients /calendar/2026-12-16; do
  expect "$path" Cache-Control no-cache
  expect "$path" X-Robots-Tag "noindex, nofollow"
done
# The built files have a hash in their name: they never change, so they are cached for a year.
expect /assets/index-abc123.js Cache-Control "public, max-age=31536000, immutable"
expect /assets/index-abc123.js X-Robots-Tag "noindex, nofollow"

((failures == 0))
