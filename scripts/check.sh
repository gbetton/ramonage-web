#!/usr/bin/env bash
# Runs the local checks of docs/CONVENTIONS.md, only for the parts that changed.
#
# Usage:
#   scripts/check.sh [--format] [<base>]   checks the changes between <base> (HEAD by default) and the working tree,
#                                          untracked files included; --format runs the formatters first
#   scripts/check.sh --plan                prints the checks for the paths read on stdin, one per line, and runs nothing
#
# Before a commit: scripts/check.sh --format
# Every commit of a branch, for example after a rebase: git rebase --exec 'scripts/check.sh HEAD~1' origin/main
set -euo pipefail

# Prints the checks needed for the paths read on stdin: secrets, duplicates, scripts, hosting, backup, format,
# backend, frontend.
plan() {
  local path secrets=0 scripts=0 hosting=0 backup=0 format=0 backend=0 frontend=0
  while IFS= read -r path; do
    [[ -z $path ]] && continue
    secrets=1
    case $path in
      # Read by ktlint and Prettier, like the API contract by both generators.
      api/* | .editorconfig) backend=1 frontend=1 format=1 ;;
      frontend/*) frontend=1 ;;
      backend/* | config/* | gradle/* | *.gradle.kts | gradle.properties | gradlew*) backend=1 format=1 ;;
      # The hosting configuration, its check, and the deploy workflow that sets the Firebase CLI version.
      firebase.json) hosting=1 format=1 ;;
      scripts/check-hosting.sh) hosting=1 scripts=1 ;;
      .github/workflows/deploy.yml) hosting=1 format=1 ;;
      backup/*) backup=1 format=1 ;;
      scripts/*) scripts=1 ;;
      *) format=1 ;;
    esac
  done
  ((secrets)) && echo secrets
  # Over the whole repository, like the secrets: a copy can come from any file.
  ((secrets)) && echo duplicates
  ((scripts)) && echo scripts
  ((hosting)) && echo hosting
  ((backup)) && echo backup
  # The back end check runs spotlessCheck too.
  ((format && !backend)) && echo format
  ((backend)) && echo backend
  ((frontend)) && echo frontend
  return 0
}

if [[ ${1:-} == --plan ]]; then
  plan
  exit 0
fi

format_first=0
if [[ ${1:-} == --format ]]; then
  format_first=1
  shift
fi
base=${1:-HEAD}

cd "$(git rev-parse --show-toplevel)"
# Without rename detection, a moved file lists its old path too: the part it left is checked as well.
checks=$({ git diff --no-renames --name-only "$base" --; git ls-files --others --exclude-standard; } | sort -u | plan)
if [[ -z $checks ]]; then
  echo "No change since $base: nothing to check."
  exit 0
fi

run() {
  echo "==> $*"
  "$@"
}

for check in $checks; do
  case $check in
    secrets) run scripts/check-secrets.sh ;;
    duplicates) run scripts/check-duplicates.sh "$base" ;;
    scripts)
      for test in scripts/*-test.sh; do
        run "$test"
      done
      ;;
    hosting) run scripts/check-hosting.sh ;;
    backup) run backup/backup-test.sh ;;
    format)
      ((format_first)) && run ./gradlew spotlessApply
      run ./gradlew spotlessCheck
      ;;
    backend)
      ((format_first)) && run ./gradlew spotlessApply
      run ./gradlew spotlessCheck detekt :backend:build
      ;;
    frontend)
      ((format_first)) && run npm --prefix frontend run format
      run npm --prefix frontend run check
      ;;
  esac
done
echo "All checks passed: $(echo "$checks" | paste -sd ' ' -)."
