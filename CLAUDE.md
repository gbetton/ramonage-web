# Instructions for Claude

Web app (back end, front end and API) for chimney sweeping.
The full rules are in [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/CONVENTIONS.md](docs/CONVENTIONS.md);
follow them on every change. The customer interface (epic #148) also follows
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). The essentials:

## Working with the user

- Write chat replies in French. Code, commits, pull requests, issues and the README stay in English.
- As soon as an issue is taken, whether the user gave its number or typed "next", and before any other work on it, give
  the user the line to paste, filled in with the exact title of the issue, in a code block of its own:
  `/rename <issue title>`. The session's title must be the issue's, and Claude cannot rename its own session.
- Words the user uses as commands:
  - "next": take the ramonage-web issue that is highest among the "Ready" ones on the board of the "Ramonage"
    project. Read the order live (issues are added and moved between two "next") with `gh api graphql`, as
    `gh issue list` does not give it: sort the project's items by their "Priority" field (P0, P1, P2, then none), like
    the board, and by `POSITION` within the same priority. Skip Renovate's "Dependency Dashboard", which is not an
    issue to work on. Never start a ramonage-android issue on your own; if no web issue is Ready, say so.
  - "comment": handle the review threads of the open pull request (step 7 below), then reply to each and resolve it.
  - "relance": restart the local back end: stop the one running, then `./gradlew :backend:bootRun` again.
- Each issue starts from a fresh context, to save tokens: Claude cannot clear its own context, so once the pull
  request of an issue is merged, end the reply by asking the user to type `/clear`, then "next". Everything a new
  session needs is in this repository and the issues, never only in the conversation.
- Put every link (mockups, pull request...) in a chat message. Never ask a question that needs a link in a question
  dialog: the dialog hides the text written before it. Ask in plain text, with the link, and wait for the answer.
- No workarounds: fix the cause of a problem. When it comes from outside (a hosted service, a rate limit, a tool's
  quirk), do not patch around it in the code or the configuration: wait, or propose a clean, lasting option and let
  the user choose.
- Commands the user runs by hand must work in zsh (`read -rs "v?Prompt: "`, not the bash-only `read -rsp`). Say
  plainly which `<placeholders>` to replace.
- Never trigger a real email yourself, on any instance (local, test or production): no link request, form or API call
  that sends one. Emails only go out when the user asks for them from the app. Get the app ready, say which screen and
  address to use, then only read the log to check the result.
- Never ask the user to paste a secret (OAuth client secret, connection string, key) in the chat: they enter it
  themselves, for example into Secret Manager. When reading `config/application-local.yaml`, mask its values.

## Workflow for every change

A change that affects features (new or changed user-visible behavior, a bug fix, or a dependency or toolchain
upgrade, which can break features) needs a GitHub issue. Other changes (refactoring, tooling, documentation,
tests) may be made without an issue: skip the issue-related steps below.

1. If there is an issue, read it live with `gh issue view <n>`. Never save issues to local files: they can change.
   When you create one with `gh issue create`, read the matching template in `.github/ISSUE_TEMPLATE/` first and add
   the issue to the "Ramonage" project: `gh` does not apply issue forms. Use exactly the sections of the template, in
   its order: never add one, even if older issues have some (`### Context`, `### Technical decision`). Context and
   decisions still to make are points of the requested behavior (for a feature). Only `## User interface choices` is
   added, during the implementation.
   A feature's summary is a user story: "As <user>, I want to <action>, in order to <goal>".
2. Start from an up-to-date `main`: `git fetch origin && git switch -c <type>/<n>-<short-description> origin/main`
   (`type`: feature, fix, chore, docs, refactor, test; drop `<n>-` without an issue). Never commit on `main`.
   Set the issue's status to "In progress" in the "Ramonage" project (`gh project item-edit`).
3. Make small, focused commits. Each one must build and pass the checks on its own. Its message follows
   [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/), as detailed in CONTRIBUTING.md:
   `<type>[(<scope>)][!]: <description>` (`feat`, `fix`, `docs`, `refactor`, `test`, `build`, `ci`, `chore`...),
   and with an issue, its summary line ends with `(#<n>)`.
4. Before each commit, run `scripts/check.sh --format`: it formats, then runs only the checks of the parts you
   changed, as listed in [docs/CONVENTIONS.md](docs/CONVENTIONS.md#local-checks).
   An API change starts with `api/openapi.yaml`: the back end and front end code is generated from it.
5. Before opening a pull request that changes the app, have the user test it: start the app locally (or reuse the
   running one), then ask the user to test the change and say what to check. Open the pull request only once the
   user confirms it works; if they report a problem, fix it in the relevant commit and ask again.
6. Rebase on `origin/main` before pushing, then open a pull request with `gh pr create` that fills in
   `.github/pull_request_template.md`: `Closes #<n>` (or `None` without an issue), what changed, and how to test it.
   Then set the issue's status to "In review" in the project.
7. Review comments (read them with `gh api`, including pending reviews): never add new commits for them.
   Fold each change into the commit it belongs to (`git commit --fixup=<sha>` + `git rebase -i --autosquash
   origin/main`, or `edit` in an interactive rebase), rerun the checks on every rewritten commit
   (`git rebase --exec 'scripts/check.sh HEAD~1' origin/main`), then
   `git push --force-with-lease` (never a plain `--force`, never on `main`). In a linked git worktree, do not use
   `git rebase --exec`: the script tests would write to the shared `.git/config`; check each commit with
   `git switch --detach <sha> && scripts/check.sh HEAD~1` instead.
   After opening a pull request or pushing to one, wait 3 minutes, then read the unresolved review threads and the
   last review comment and handle them without being asked; repeat after each push until no new thread comes.
8. Never merge a pull request yourself: the user merges it with "Rebase and merge" (never squash or merge
   commit) once CI passes and it has been reviewed, possibly by its author. After a base pull request is merged,
   move stacked branches onto `origin/main` with `git rebase --onto` and force-push them with lease.

## User interface choices

For every new screen, component or visual element, and for every change to an existing one (icon, colors, layout,
wording, images, and so on), propose several options to the user before implementing it, and wait for their choice.
Do not pick a design on your own, even for a small change. Show the options as real mockups, not ASCII drawings: a
Design canvas artifact on claude.ai, with the app's colors and fonts and one artboard per option, linked in a chat
message as above.

When the user chooses between user interface options (icon, colors, layout, wording, images, and so on), record
the decision in the description of the related GitHub issue, in a dedicated `## User interface choices` section:
read the current description live (`gh issue view <n> --json body`), add the section or extend it, then save it
with `gh issue edit <n> --body-file <file>`. Do not post the decision as a comment. For each choice, say which
option was chosen and describe it, list the rejected alternatives, and link the proposals. The issue then keeps
the reason for the design, even after review threads are resolved.

## User guide

The [user guide](README.md#user-guide) in README.md describes the main features, with screenshots and without
the error cases. Keep it up to date in the same pull request as any change to a feature or to the user interface:

- update its text: new or changed features, labels, behaviors;
- update the screenshots, always at the same window size so the images stay comparable, and look at them before
  committing;
- use made-up data only, never a real customer or account.

## Outdated versions

When a build, CI run or tool reports an outdated version (runtimes, frameworks, GitHub Actions, libraries,
tools), do not just mention it: create a GitHub issue for the upgrade with `gh issue create`, then implement it on
its own branch and pull request, following the workflow above.

## Technical decisions

The stack is recorded in [docs/CONVENTIONS.md](docs/CONVENTIONS.md#technical-decisions): Kotlin with Spring Boot and
PostgreSQL for the back end, a REST API described by OpenAPI, React with strict TypeScript for the front end; the native
Kotlin Android app lives in its own repository, ramonage-android. For any decision not recorded there (libraries, tools,
formatting, tests...), do not pick on your own: propose options with their trade-offs and wait for the user's choice,
then record it there.

## Architecture of the customer interface

For every sub-issue of the epic #148, before writing code: read the sections of
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) that concern it (area of the front end, features, tables, routes), and
build it there. When the architecture does not fit, do not work around it: propose the change to the user, and once
approved, update the page in the same pull request. Never loosen `FeatureDependenciesTest` without the matching
change in that page.

## Code

- Organize code by feature, within each part (back end, front end, API).
- No hard-coded user-facing strings, and a comment explaining every suppressed rule.
- Add or update tests with every change.
- Never commit secrets or `.env` files.
