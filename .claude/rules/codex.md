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
- `wrench` cannot run Gradle: run the module `check` yourself afterwards and
  review its diff, including any change under `.claude/`.
- The allow rule matches the command text, so check changes to
  `codex-run.sh` before the next call, including after switching branches.
- The sandbox does not limit MCP connectors: that `dispatcher` only reads
  GitHub rests on its prompt.
