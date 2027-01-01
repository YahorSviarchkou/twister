# Twister docs

Twister manages repairs for bikes, kick scooters and e-scooters. [Twister today](overview.md) describes the current desktop app and links to the architecture decisions and diagrams. The archive holds earlier research and design snapshots.

## Open the viewer

Use the **EN / RU** selector to switch the interface and the current document. The viewer remembers your choice. To share a link in a specific language, include `?lang=en` or `?lang=ru` before its document hash.

For local preview, start a web server from the list below. The viewer loads documents over HTTP.

| Option | Command |
|---|---|
| Windows | run `tw-docs\serve.cmd` |
| macOS / Linux | run `tw-docs/serve.sh` |
| Any JDK 18+ | `cd tw-docs` then `jwebserver -p 8765` |
| Python | `cd tw-docs` then `python -m http.server 8765` |

Then open <http://127.0.0.1:8765/>. Everything works offline: Mermaid and marked are vendored in `vendor/`.

## What is where

| Folder | Content | Format |
|---|---|---|
| `notes/` | Analysis, ideas, meeting and design notes | Markdown, `YYYY-MM-DD-slug.md` |
| `adr/` | Architecture decision records | Markdown, `NNNN-slug.md`, see [ADR index](adr/README.md) |
| `diagrams/` | C4, sequence, state and module diagrams | Mermaid `.mmd` |
| `artifacts/` | Exported Claude artifacts, kept as they were | One folder per artifact, `YYYY-MM-DD-slug/` |
| `research/` | Research briefs, discussion and agreed plans | Markdown grouped by issue |
| `app/` | Viewer code | Vanilla JS, no build step |
| `i18n/` | UI messages, Russian catalog and translations | JSON, Markdown and Mermaid |
| `vendor/` | Third-party libraries for the viewer | Pinned versions with licenses |
| `manifest.json` | List of documents shown in the viewer | JSON |

## Adding a document

1. Put the file in the right folder, named by the convention above.
2. Add an English entry to `manifest.json`:

```json
{ "id": "note-my-topic", "title": "My topic", "type": "md", "section": "notes",
  "path": "notes/2026-12-01-my-topic.md", "date": "2026-12-01", "tags": ["domain"] }
```

`type` is one of `md`, `mermaid`, `html`, `board`. Optional fields: `description`, `status`, `lang` (when not English), `source` (link to a live original).

3. Add the Russian file under `i18n/ru/` with the same relative path. In `i18n/messages.ru.json`, add the same document ID to `documents` with its Russian `title`, translated `path` and, when present, `description`. Keep one document ID for both languages.
4. Use relative links between documents. The viewer opens registered documents in the selected language and labels archive versions as originals or translations.

## Rules

- **English source, Russian translation.** Update the Russian version when you change a published source document. For an archived snapshot, mark its original language with `lang` in the manifest and put its translated copy under `i18n/<language>/artifacts/`. Register the copy's `path` under the same document ID in `i18n/messages.<language>.json`.
- **Text over pictures.** Diagrams that live with the code are Mermaid sources in `diagrams/`, so changes show up in diffs and code review.
- **Artifacts are snapshots.** Do not edit files under `artifacts/`; write a note or an ADR instead.
- **Decisions go to ADRs.** A note can propose; only an ADR records what was decided.

## Start here

- [Twister today](overview.md)
- [Set up and update Twister in a workshop](workshop-guide.md)
- [Product phases](notes/2026-11-15-product-rethink.md#phases)
- [Current module graph](diagrams/modules-current.mmd)
- [ADR index](adr/README.md)
