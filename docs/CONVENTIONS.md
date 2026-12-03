# Project conventions

These are the defaults for this project. Change them through a pull request that also updates this document.

## Technical decisions

The web app has three parts: a back end, a front end and an API. Their stack is not chosen yet: each decision is
recorded here, with its reason, in the pull request that introduces it.

| Topic | Decision | Reason |
| --- | --- | --- |
| Back end | To be decided | |
| Front end | To be decided | |
| API | To be decided | |
| Formatting | To be decided, run automatically | Formatting is automatic and never discussed in review |
| Static analysis | To be decided, warnings as errors | Catches code smells early |
| Tests | To be decided | |

## Local checks

Run before each commit, for the parts you changed:

| Check | Command |
| --- | --- |
| Commit messages | `scripts/check-commit-messages.sh origin/main HEAD` |
| Formatting, lint, tests, build | Added with the stack of each part |

Every check run locally also runs in CI ([`.github/workflows/ci.yml`](../.github/workflows/ci.yml)) and is
required by the "Protect main" ruleset.

## Code style

- Formatting is defined by [`.editorconfig`](../.editorconfig) and enforced by the formatter of each part.
  Run the formatter before committing instead of formatting by hand.
- Maximum line length: 120 characters.
- Use trailing commas in multi-line parameter and argument lists, where the language allows them.
- Prefer immutable data.
- No hard-coded user-facing strings: keep them in one place per front end, so they can be reviewed and translated.
- Keep functions small; static analysis flags overly long or complex code.
- Comment *why*, not *what*. Public APIs that are not self-explanatory get a documentation comment.
- Suppressing a lint or static analysis rule requires a comment that explains why.

## Project organization

Code is organized **by feature** within each part, with shared code in dedicated folders:

- UI code does not call the network or storage directly; it goes through a dedicated layer (state, services).
- Business logic lives outside UI components and HTTP handlers, so it can be unit tested on its own.
- Tests mirror the structure of the code they test.

## Tests

- Test logic with unit tests first; use integration or end-to-end tests for the API and the UI.
- Add or update tests with every change.
- Every bug fix comes with a test that fails without the fix, when practical.

## Security

- Never commit credentials, tokens, `.env` files or private keys. Provide a `.env.example` without real values.
- Validate every input received by the API; never trust the front end.
- Personal data of customers is never used in tests, fixtures, screenshots or the user guide: use made-up data.
