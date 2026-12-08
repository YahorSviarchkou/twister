# Twister instructions for Codex

Read [CLAUDE.md](CLAUDE.md) at the start of each task for the project map,
build commands, and working agreements.

- Apply rules in [.claude/rules/](.claude/rules/) without `paths` to every task.
- Read and apply rules with `paths` when their patterns match files you work on.
- Read [.claude/context/](.claude/context/) when the task needs background on
  architecture, modules, or the domain. Check [ADRs](tw-docs/adr/) before
  changing architecture.
- Treat `.claude/settings.json` as Claude Code configuration. Use the Git
  working agreements in `.claude/rules/git.md` for project conventions.