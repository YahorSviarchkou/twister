# Git

See `tw-docs/adr/0008-github-issues-as-tracker.md` (supersedes 0007).

## Commands

- Within a task, without asking: create the work branch from `dev` with `git switch -c`, switch branches, `git add`, `git commit` following the conventions below. Commit only on work branches, never on `dev`, `sit`, `prod`.
- Ask first: push, pull, merge, rebase, reset, restore, checkout, stash, tag, cherry-pick, revert, clean, `commit --amend`, deleting or renaming branches.
- Read-only commands are always fine: `status`, `diff`, `log`, `show`, `blame`, `branch` (listing).
- Never force-push.
- "Ask first" means the owner has to request it; one request is enough. A
  permission prompt is a separate safeguard: `.claude/settings.json` prompts
  for commands that can lose work, also when the option comes late
  (`git commit -a --amend`), and allows only listing branches and
  `git branch -d`. Push, pull, merge, cherry-pick, revert, deleting or
  renaming branches (`git branch -D/-m/-M`) and deleting remote branches
  are left unlisted there, so they prompt by default and may be allowed
  without a prompt in `settings.local.json`; an `ask` rule in the shared
  file would win over that local allow.
- List the commits made (hash and header) in the task summary.

## Branches

- Long-lived: `dev` → `sit` → `prod`. Never commit to them directly.
- Work branches start from `dev`: `feature/tw-<issue>-<short-name>`, `bugfix/tw-<issue>-<short-name>`.
- `<issue>` is the GitHub issue number; `<short-name>` is lowercase kebab-case, a few words: `feature/tw-12-intake-form`, `bugfix/tw-7-reject-open-order`.
- No issue for the work yet: propose a title and labels and ask the owner; never invent an issue number.

## Commit messages

```
<type>(<scope>): <description> TW-<issue>

<optional body: why, not what>
```

- `type`: `feat` | `fix` | `refactor` | `test` | `docs` | `chore`.
- `scope`: the Gradle module name (`tw-workflow`, `tw-persistence-api`, …); outside modules use `tw-docs`, `claude` (CLAUDE.md, .claude), `build` (root Gradle files), `ci` (.github).
- One scope per commit: split changes that touch several modules.
- `description`: imperative, lowercase, no trailing period.
- The header ends with the issue key `TW-<issue>` (uppercase, the same number as in the branch name). The whole header, key included, is ≤ 80 characters.
- Body: optional, wrapped at 72 characters, explains why. No `Refs #` footer: the key in the header links the commit to the issue.
- Closing issues: the PR description says `Closes #<issue>` (GitHub closes issues only through `#<issue>`, not through the key).
- Never add `Co-Authored-By`, "Generated with", session links or any other attribution trailers.

Examples:

```
fix(tw-persistence-api): fix specification tests and mapper cycle TW-7

Filters need persisted relations, the order/invoice mapper cycle kept
the context from starting, and Boot downgraded Testcontainers below
what Docker 29 accepts.
```

```
fix(tw-persistence-api): move auto-config imports to META-INF TW-6
docs(tw-docs): record accepted architecture decisions TW-13
```

## Issues

- Tasks live in GitHub Issues of `YahorSviarchkou/twister`.
- Title: short imperative English sentence, no type prefix: `Move auto-configuration imports to META-INF`.
- Type (the issue Type field, not a label): `Feature` for new behaviour, `Bug` for incorrect behaviour, `Spike` for research or investigation whose outcome is a decision or a plan rather than shipped code, `Task` for everything else (refactoring, tests, docs, build, CI).
- Labels: one or more `module:*`; `layer:ui` when the issue changes what users see (screens, dialogs, FXML, CSS, UI texts), `layer:logic` when it changes code with no visible UI change (domain, use cases, persistence, build, CI), both when it does both, neither for documentation only; `needs-discussion` when owner input is required, `blocked` when waiting on another issue.
- Milestone: the phase the issue belongs to (`Phase 1: MVP`, …, see `tw-docs/notes/2026-11-15-product-rethink.md`), exactly one per issue.
- Body: **Context**, **Task** (checklist), **Done when**, **Links** (tw-docs paths, related issues).
