#!/usr/bin/env bash
# Tests for check-commit-messages.sh. Run: scripts/check-commit-messages-test.sh
set -uo pipefail
check="$(dirname "$0")/check-commit-messages.sh"
failures=0

expect() {
  local expected=$1 summary=$2 author=${3:-}
  if "$check" --message "$summary" "$author" > /dev/null; then actual=valid; else actual=invalid; fi
  if [[ $actual != "$expected" ]]; then
    echo "FAIL: expected $expected, got $actual: $summary${author:+ (by $author)}"
    failures=$((failures + 1))
  fi
}

expect valid 'feat(booking): add the sweeping booking form (#2)'
expect valid 'fix(api): reject bookings in the past (#3)'
expect valid 'build(deps): upgrade the web framework (#9)'
expect valid 'docs: describe the issue templates'
expect valid 'feat(api)!: remove the v1 endpoints'
expect valid 'refactor(core-network): rename helpers'
expect valid 'ci: check commit messages'

expect invalid 'Add the sweeping booking form (#2)'
expect invalid 'feature(login): add form'
expect invalid 'Feat(login): add form'
expect invalid 'feat(Login): add form'
expect invalid 'feat(login) add form'
expect invalid 'feat(login):add form'
expect invalid 'feat(login): Add form'
expect invalid 'feat: add form.'
expect invalid 'feat: add form. (#2)'
expect invalid 'fixup! feat: add form'
expect invalid 'feat: add a description that is far too long to fit on a single summary line (#2)'
expect invalid ''

dependabot='49699333+dependabot[bot]@users.noreply.github.com'
expect valid 'build(deps): Bump actions/setup-node from 6 to 7' "$dependabot"
expect valid 'build(deps-dev): Bump vitest from 4.1.0 to 4.2.0 in /frontend' "$dependabot"
expect valid 'build(deps): bump the gradle-minor group with 2 updates' "$dependabot"
expect invalid 'build(deps): Bump actions/setup-node from 6 to 7' 'someone@example.com'
expect invalid 'feat(deps): Bump actions/setup-node from 6 to 7' "$dependabot"
expect invalid 'build(deps): Add a library' "$dependabot"
expect invalid 'build(deps): Bump the npm-minor group in /frontend with 6 updates and far too many words' "$dependabot"

if ((failures)); then
  echo "$failures test(s) failed"
  exit 1
fi
echo "All commit message tests passed"
