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
# Outside the folder of a linked worktree, which only has a file with the path of the Git directory of its repository.
git_directory=$(git -C "$repository" rev-parse --path-format=absolute --git-common-dir)

# Both folders keep their paths in the container, as a worktree and its repository refer to each other by path.
run_gitleaks() {
  local output status=0
  output=$(docker run --rm --volume "$repository:$repository" --volume "$git_directory:$git_directory" \
    --workdir "$repository" "$IMAGE" git --redact --no-banner --no-color "$@" "$repository" 2>&1) || status=$?
  echo "$output"
  # Gitleaks succeeds even if Git fails, after checking only a part of the commits, or none.
  if ((status == 0)) && [[ $output == *" ERR "* ]]; then
    echo "Gitleaks could not read everything: see the errors above." >&2
    status=1
  fi
  return "$status"
}

# Every commit of the history, then what is about to be committed.
run_gitleaks
run_gitleaks --pre-commit --staged
