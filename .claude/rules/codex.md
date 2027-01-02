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
| `adversary` | Challenge review of a finished task before the PR: is the approach right, where does it fail | `gpt-6.2-sol`, high | `--astra` |
| `auditor` | Review of the whole system on one topic, or one side of a debate about a finding, when the owner asks for it; always paired with the Claude `auditor`, see below | `gpt-6.3-astra`, high | none |
| `lens` | JavaFX layout, FXML, CSS, long translated labels | `gpt-6.1-terra`, high | screenshot path |
| `wrench` | Implementing a task that is already planned | `gpt-6.2-sol`, high | none |

`--astra` switches the model to `gpt-6.2-astra`. `codex-run.sh` sets these
values; change them there and in this table together.

- `--astra` is only for large planning (`dispatcher` composing, or `caliper`
  validating, a big plan) and for an `adversary` round on a large feature
  with complex or non-obvious logic: several modules at once, the order state
  machines, money calculations, concurrency, schema migrations or JPA
  mappings, implicit contracts between modules. Every other run, ordinary
  diff reviews included, stays on `gpt-6.2-sol`. At 75% usage or more no run
  uses `--astra`. When Claude uses it, the task summary says so and why.
- Set a 600000 ms timeout, or run in the background.
- `wrench` runs the module `check` itself with `gradlew.bat --offline`, using
  the sandbox Gradle setup below. When the check fails for want of a cached
  dependency, a Claude agent reviews and commits the work, runs
  `codex-gradle-fill.sh` and the check, fixes trivial failures (Spotless,
  imports, obvious slips) and reports back;
  anything non-trivial goes back to Claude. Claude reviews the final diff,
  including any change under `.claude/`.
- The allow rule matches the command text, so check changes to
  `codex-run.sh` before the next call, including after switching branches.
- The sandbox does not limit MCP connectors: that `dispatcher` only reads
  GitHub rests on its prompt.
- Whenever Claude tells the owner about a Codex run (start, status, summary),
  it names the role together with its model and effort as `codex-run.sh` sets
  them, for example "`caliper` (gpt-6.2-sol, high)", including the `--astra`
  switch.

## Auditor pair

An audit topic always gets two independent sessions at the same time: the
Codex `auditor` and the Claude agent `auditor` (`.claude/agents/auditor.md`,
Opus 5.6, high). Both follow the role text in `.claude/codex/auditor.md`.

- One topic per pair, the same brief for both, started in parallel on the same
  commit. Neither sees the other's report.
- Each report is its own file, `<topic>-codex.md` and `<topic>-claude.md`, in
  one folder outside the repository: it is public, and reports may describe
  vulnerabilities.
- Claude compares the two reports and checks the serious findings in the code.
  Agreement is not proof. When they contradict each other on a serious
  finding, or only one has it and the code does not settle it, run a debate:
  one auditor defends it, the other refutes it.
- From 75% usage, or when a Codex run fails on the limit, a second Claude
  `auditor` session takes the Codex half, and the summary says that both
  halves ran on the same model. The owner may raise the threshold for one
  audit.

## Usage limits

Before starting a Codex role, run `bash .claude/scripts/codex-usage.sh` from
the repository root. It prints the used percent of each Codex window and the
max.

- At 90% or more in any window, use Claude agents instead of Codex.
- From 75% to 90%, keep Codex for the short roles (`dispatcher`, `caliper`,
  `lens`, `adversary`) and give `wrench` and `auditor` work to Claude agents.
- `unknown` means go ahead with Codex.
- When a run fails on the usage limit (`codex exit` with a rate or usage
  limit message), give the same brief to a Claude agent.
- At 75% or more, and when a run fails on the limit, warn the owner in one
  line: the window, the percent, when it resets and what Claude does instead.

The snapshot is only as fresh as the last local Codex session; use from the
IDE, the web or other machines is not counted, so it can understate usage.

## Sandbox Gradle setup

`wrench` runs as a separate Windows user without network that may not list
the owner's profile, where JDK 25 and javac fail to resolve real paths. Its
JDK, Gradle home, mavenLocal and temp files therefore live in one folder
outside the profile: `CODEX_SANDBOX_HOME`, by default `codex-sandbox` next to
the main checkout (`D:\Twister\codex-sandbox` for `D:\Twister\twister`).
`codex-run.sh` refuses to start `wrench` until it is prepared, once per
machine:

1. Copy a JDK 25 to `<home>/jdk`, so that `<home>/jdk/bin/java.exe` exists.
2. Optional, to download less: copy `~/.gradle/wrapper/dists` and
   `~/.gradle/caches/modules-2` to `<home>/gradle-owner/wrapper/dists` and
   `<home>/gradle-owner/caches/modules-2`.
3. Run `bash .claude/scripts/codex-gradle-fill.sh` from the root of a clean
   checkout or worktree.

The script runs Gradle as the owner on `<home>/gradle-owner`, which the sandbox
cannot write, and puts a copy of it in the place of `<home>/gradle-home`, the
home `wrench` uses. It needs a clean checkout and changes nothing when the
check fails.
Never run Gradle as the owner on `gradle-home`: the sandbox may have changed it.
For the same reason review what `wrench` wrote, build files first, before you
run the fill script or any Gradle task on that checkout.

Run the fill script again after dependency or plugin changes. mavenLocal
points at the empty `<home>/m2-empty`, so artifacts the build would take from
`~/.m2` come from the Gradle cache instead.

## One way to work with Codex

An option, not a requirement: pick the steps that fit the task, or follow what
the owner asks for. Small fixes and documentation usually need no Codex.

When Claude leads agents on a task, it asks the owner at delegation time who
implements: Codex only, Codex with Claude agents, or Claude agents only. Once
per task, with Claude's recommendation first, which follows the usage limits
above.

1. Plan the task and split it into pieces; `dispatcher` helps when it is not
   analysed yet, `caliper` when the plan touches business rules, persistence or
   module boundaries.
2. Implement: `wrench` for pieces with a clear brief, a Claude agent when the
   work needs a run-and-fix loop, Claude itself for design decisions and
   integration. Parallel writers get separate worktrees and separate files.
3. `wrench` runs the module `check` offline; a missing dependency goes to a
   Claude agent as above. A follow-up `wrench` run starts from scratch, so its
   brief carries the error.
4. For UI changes, `lens` with a screenshot.
5. For code changes, one `adversary` round before the PR; repeat it only after
   serious fixes. Claude judges the findings and takes disputed ones to the
   owner.
6. Commit; push and merge follow `git.md`.
