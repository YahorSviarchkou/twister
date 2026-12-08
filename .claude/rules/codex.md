# Codex

Claude delegates to the local Codex CLI by calling the script itself, from the
repository root, as a single command with the brief on stdin. No subagent
wrappers and no direct `codex exec`.

```bash
bash .claude/scripts/codex-run.sh <role> <checkout> [option] <<'BRIEF'
<brief>
BRIEF
```

| Role | Use for | Model, effort | Option |
|---|---|---|---|
| `dispatcher` | Issue intake, triage, a brief for an unplanned task | `gpt-6.2-sol`, high | `--astra` |
| `caliper` | Independent review of a plan or diff (business rules, persistence, module boundaries) | `gpt-6.2-sol`, high | `--astra` |
| `adversary` | Challenge review of a finished task before the PR: is the approach right, where does it fail | `gpt-6.2-astra`, high | none |
| `lens` | JavaFX layout, FXML, CSS, long translated labels | `gpt-6.1-terra`, high | screenshot path |
| `wrench` | Implementing a task that is already planned | `gpt-6.2-sol`, high | none |

`--astra` switches the model to `gpt-6.2-astra`. `codex-run.sh` sets these
values; change them there and in this table together.

- `--astra` is for substantial architectural or data integrity risk.
- Set a 600000 ms timeout, or run in the background.
- `wrench` cannot run Gradle: a Claude agent runs the module `check`
  afterwards, fixes trivial failures (Spotless, imports, obvious slips) and
  reports back; anything non-trivial goes back to Claude. Claude reviews the
  final diff, including any change under `.claude/`.
- The allow rule matches the command text, so check changes to
  `codex-run.sh` before the next call, including after switching branches.
- The sandbox does not limit MCP connectors: that `dispatcher` only reads
  GitHub rests on its prompt.

## One way to work with Codex

An option, not a requirement: pick the steps that fit the task, or follow what
the owner asks for. Small fixes and documentation usually need no Codex.

When Claude leads agents on a task, it asks the owner at delegation time who
implements: Codex only, Codex with Claude agents, or Claude agents only. Once
per task, with Claude's recommendation first.

1. Plan the task and split it into pieces; `dispatcher` helps when it is not
   analysed yet, `caliper` when the plan touches business rules, persistence or
   module boundaries.
2. Implement: `wrench` for pieces with a clear brief, a Claude agent when the
   work needs a run-and-fix loop, Claude itself for design decisions and
   integration. Parallel writers get separate worktrees and separate files.
3. A Claude agent runs the module `check` and fixes what is trivial. A
   follow-up `wrench` run starts from scratch, so its brief carries the error.
4. For UI changes, `lens` with a screenshot.
5. For code changes, one `adversary` round before the PR; repeat it only after
   serious fixes. Claude judges the findings and takes disputed ones to the
   owner.
6. Commit; push and merge follow `git.md`.
