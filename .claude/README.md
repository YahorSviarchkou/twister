# .claude

Configuration and context for Claude Code. The root `CLAUDE.md` stays short; details live here.

| Path | Loaded | Purpose |
|---|---|---|
| `../CLAUDE.md` | Always, at session start | Project summary, map, commands, working agreements |
| `rules/*.md` without `paths` | Always | Short global rules: language, git, TODOs |
| `rules/*.md` with `paths` frontmatter | Only when Claude works on matching files | Conventions per area: Java and comments, Gradle, tests, docs |
| `context/*.md` | Never automatically; read on demand | Reference: modules, architecture, domain |
| `codex/*.md` | By `codex-run.sh` | Role prompts for Codex; when to use each is in `rules/codex.md`. Codex also reads `../AGENTS.md` |
| `agents/*.md` | When Claude starts that subagent | Claude subagents; `auditor` is the Claude half of the auditor pair in `rules/codex.md` |
| `scripts/codex-run.sh` | When Claude calls Codex | Fixed model and sandbox per role; the only Codex command allowed in `settings.json` |
| `settings.json` | Always | No commit/PR attribution; git commands that can lose work prompt, force-push is denied |
| `settings.local.json` | Always, personal, git-ignored | Local overrides |

## Status

Agreed rules: `language.md`, `git.md`, `todo.md`, `comments.md`, `codex.md`. Drafts to review: `java.md`, `gradle.md`, `tests.md`, `docs.md`. Still to design: hooks, slash commands (`commands/`) and further subagents (`agents/`).

## Conventions

- English only (see `tw-docs/adr/0003-english-as-project-language.md`).
- One topic per rule file, a few short bullets each. Long explanations go to `context/` or `tw-docs/`.
- Scope a rule with `paths` whenever it applies only to some files, to keep the always-loaded context small.
