# 0008. GitHub Issues as the task tracker

- **Status:** Accepted
- **Date:** 2026-11-21
- **Deciders:** project owner
- **Supersedes:** [0007](0007-git-workflow-and-commit-conventions.md)
- **Amended:** 2026-12-12 by the owner: commit headers may be up to 80 characters (was 72), because module scopes and the issue key leave little room; the body still wraps at 72.
- **Amended:** 2026-12-12 by the owner: issue type `Spike` for research and investigation, so they are not filed as `Task`.
- **Amended:** 2026-12-12 by the owner: phases are GitHub milestones instead of `phase:*` labels, so an issue has exactly one phase and each phase shows its progress.
- **Amended:** 2026-12-13 by the owner: labels `layer:ui` and `layer:logic`, so UI work and work with no visible UI change are told apart on the board.

## Context

ADR 0007 set branch and commit conventions without a task tracker. The owner does not want a separate Jira. The repository is on GitHub (`YahorSviarchkou/twister`).

## Decision

We will track tasks in **GitHub Issues** with a **GitHub Projects** board. Everything from ADR 0007 stays, with these changes:

- **Branches:** `feature/tw-<issue>-<short-name>`, `bugfix/tw-<issue>-<short-name>`, created from `dev`. Long-lived `dev` → `sit` → `prod`; `main` becomes `prod`, `exp` is merged into `dev`, `dev` becomes the default branch so that `Closes #N` closes issues on merge.
- **Commits:** `<type>(<scope>): <description> TW-12`: the header ends with the issue key, and the whole header is at most 80 characters. The body is optional and explains why. The PR that completes an issue says `Closes #12` in its description. Types `feat`, `fix`, `refactor`, `test`, `docs`, `chore`; scope is the Gradle module, or `tw-docs`, `claude`, `build`, `ci`. No attribution trailers.
- **TODOs:** `// TODO(tw-<issue>): …` inside an existing issue's scope, `// TODO(discuss): …` for new doubts; agents list both in the task summary.
- **Issue type:** the built-in Type field: `Feature`, `Bug`, `Spike` (research or investigation that ends in a decision or a plan), `Task` (refactoring, tests, docs, build, CI). The finer commit types stay in commit messages only.
- **Labels:**
  - `module:tw-core`, `module:tw-workflow`, `module:tw-persistence-api`, `module:tw-fx-javafx-starter`, `module:tw-app-desktop`, `module:tw-docs`, `module:build`, `module:ci`, `module:claude`
  - `layer:ui` (screens, dialogs, FXML, CSS, UI texts), `layer:logic` (domain, use cases, persistence, build, CI with no visible UI change): both when an issue does both, neither for documentation only
  - `needs-discussion`, `blocked`
- **Milestones:** one per phase of the [product rethink](../notes/2026-11-15-product-rethink.md) (`Phase 0: Decisions and cleanup`, `Phase 1: MVP`, `Phase 2: Mechanic and customer`, `Phase 3: Stock and money`, later ones when they start); every issue has exactly one.
- **Issue forms:** `.github/ISSUE_TEMPLATE/` (feature, bug, task). Labels are created on first use when an issue gets them (grey, no description); `.github/scripts/setup-github.ps1` optionally sets colours and descriptions and creates the milestones. Phase-0 issues: #2-#10.

## Options considered

- **GitHub Issues + Projects** — chosen: free, next to the code, `Closes #N`, usable by agents through `gh` or the GitHub MCP server.
- **Linear, YouTrack** — better UX, but another service and account.
- **Markdown backlog in `tw-docs/`** — no extra tool, but no board, notifications or auto-close.

## Consequences

- Every branch starts from an issue; agents ask for an issue instead of inventing a number.
- Labels are the shared vocabulary between issues, commits and the board.
