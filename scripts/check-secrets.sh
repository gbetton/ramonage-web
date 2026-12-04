#!/usr/bin/env bash
# Checks with Gitleaks that no secret (password, token, private key...) is in the Git history or in the staged
# changes. Gitleaks runs from its Docker image, so only Docker is needed, locally and in CI.
#
# Usage:
#   scripts/check-secrets.sh [<repository>]   checks the given Git repository, the current one by default
#
# A false positive is ignored with a `gitleaks:allow` comment on its line, explained by another comment.
set -euo pipefail

readonly IMAGE=ghcr.io/gitleaks/gitleaks:v8.30.1

repository=$(cd "${1:-.}" && git rev-parse --show-toplevel)

run_gitleaks() {
  docker run --rm --volume "$repository:/repo" --workdir /repo "$IMAGE" git --redact --no-banner "$@" /repo
}

# Every commit of the history, then what is about to be committed.
run_gitleaks
run_gitleaks --pre-commit --staged
