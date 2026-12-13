<#
  Creates or updates the issue labels for Twister with colours and descriptions, and the phase milestones (ADR 0008).
  Optional: labels are also created automatically on first use, but grey and without descriptions.
  Safe to run again: existing labels are updated in place.

  Requirements: GitHub CLI (gh) logged in with access to the repository (`gh auth login`).
  Usage (from the repository root):  powershell -ExecutionPolicy Bypass -File .github\scripts\setup-github.ps1
#>
param(
    [string]$Repo = "YahorSviarchkou/twister"
)

$ErrorActionPreference = "Stop"

gh auth status *> $null
if ($LASTEXITCODE -ne 0) { throw "gh is not logged in. Run 'gh auth login' first." }

# ---------------------------------------------------------------- labels
$labels = @(
    @{ n = "module:tw-core";              c = "1d4ed8"; d = "Domain model" },
    @{ n = "module:tw-workflow";          c = "7c3aed"; d = "Use cases, services, ports" },
    @{ n = "module:tw-persistence-api";   c = "15803d"; d = "JPA entities, repositories, adapters, migrations" },
    @{ n = "module:tw-fx-javafx-starter"; c = "0d9488"; d = "JavaFX Spring Boot starter" },
    @{ n = "module:tw-app-desktop";       c = "0284c7"; d = "Desktop assembly" },
    @{ n = "module:tw-docs";              c = "b45309"; d = "Documentation and viewer" },
    @{ n = "module:build";                c = "475569"; d = "Root Gradle build, repository setup" },
    @{ n = "module:ci";                   c = "64748b"; d = "GitHub Actions, packaging" },
    @{ n = "module:claude";               c = "c2410c"; d = "CLAUDE.md and .claude" },

    @{ n = "layer:ui";    c = "DB2777"; d = "Visible UI: screens, dialogs, FXML, CSS, UI texts" },
    @{ n = "layer:logic"; c = "1F2937"; d = "No visible UI change: domain, use cases, persistence, build" },

    @{ n = "needs-discussion"; c = "eab308"; d = "Needs a decision from the owner" },
    @{ n = "blocked";          c = "b91c1c"; d = "Waiting on another issue" }
)

foreach ($l in $labels) {
    gh label create $l.n --repo $Repo --color $l.c --description $l.d --force | Out-Null
    Write-Host "label  $($l.n)"
}

# GitHub's default labels are not used: the issue Type field covers them (ADR 0008).
$defaults = @("bug", "documentation", "duplicate", "enhancement", "good first issue", "help wanted", "invalid", "question", "wontfix")
$current = gh label list --repo $Repo --limit 200 --json name --jq '.[].name'
foreach ($d in $defaults) {
    if ($current -contains $d) {
        gh label delete $d --repo $Repo --yes | Out-Null
        Write-Host "label  $d (deleted)"
    }
}

# ------------------------------------------------------------ milestones
# One per phase of tw-docs/notes/2026-11-15-product-rethink.md; add later phases when they start.
$milestones = @(
    @{ t = "Phase 0: Decisions and cleanup"; d = "A green build and recorded decisions." },
    @{ t = "Phase 1: MVP";                   d = "Accept, repair, hand over: a real workshop runs a season in Twister." },
    @{ t = "Phase 2: Mechanic and customer"; d = "Tablet mode, assignment, notifications, status by QR, approval by link." },
    @{ t = "Phase 3: Stock and money";       d = "Suppliers, counter sales, prepayment, fiscal register, mechanic pay, reports." }
)

$existing = gh api "repos/$Repo/milestones?state=all&per_page=100" --jq '.[].title'
foreach ($m in $milestones) {
    if ($existing -contains $m.t) { Write-Host "milestone  $($m.t) (exists)"; continue }
    gh api "repos/$Repo/milestones" -f title="$($m.t)" -f description="$($m.d)" | Out-Null
    Write-Host "milestone  $($m.t)"
}

Write-Host "Done."
