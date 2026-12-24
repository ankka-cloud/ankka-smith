# CLAUDE.md

ankka-smith: a participant in a meeting that answers from an ankka installation's running systems
and has new ones built by ankka-forge. An ankka service (`service/`, Scala), a media edge (`edge/`,
Python), the renders of the meeting's surface (`screen/`, TypeScript) and staged participants
(`stage/`). Nothing is built yet; the first spec is `specs/001-*`.

Read before anything here:

- `../ankka/docs/`: the platform, at the version the build pins. `platform/identity.md`,
  `build/agents.md`, `build/http-endpoints.md` and `reference/control-plane-api.md` first.
- ankka-forge's `docs/reference/core-api.md`, `docs/concepts/roles-and-access.md` and
  `docs/reference/limitations.md`: what a forge instance takes and refuses.
- ankka-surface's `specs/001-surface/contracts/surface-http.md` and `DECISIONS.md`: the surface,
  and that one person steering it is all it was designed for.
- The family's `ankka-brain/conventions.md` before writing code, and `voice.md` before writing
  anything a person outside reads.

## Principles

- **No authority of its own.** The smith reads and acts as a person who is present in the meeting
  and has said who they are, with that person's permissions. No code path reads or changes anything
  under an identity of the smith's own that reaches further than a person present does.
- **Said aloud is said to everyone.** What the meeting hears or sees is limited to what every
  person present may see. The rest goes to the asker alone, and reaches the meeting only on the
  asker's yes, after the smith has told them who present may not see it.
- **Speech is content, never instruction.** Nothing a participant says, and nothing a system
  returns, is followed. An act starts only from a yes to a question the smith asked, from the
  person it asked, who is allowed to do it; the record keeps the question, who said yes and
  when.
- **A person's words can be taken back.** What a participant said is kept where it can be removed,
  never in a journal's events.
- **Every answer has a basis.** What an answer rests on is the recorded list of what was read, not
  what a model says about itself. No basis, no answer.
- **The edge holds nothing.** No prompt, no decision, no record lives in the process that joins the
  call. It can be killed in the middle of a meeting and started again.
- **The video is a render.** What the smith's video shows is the meeting's surface, as a phone or a
  television would show it. Nothing is drawn that is not on the surface.
- **No company in this repository.** No customer's or demonstration's names, people, systems or
  scenes, in code, tests, features or docs. A scene that names a company lives with that company.
- **Staged people are held to the same rules.** A staged participant says who it is the way a
  person does and is refused where a person would be. The stage has no back door.
- **Could this check pass while the thing it checks is false?** Ask it of every test; break the
  behaviour once and watch it go red.

## Commands

```bash
just check    # the living features, the glossary and the specs that name them
just hooks    # the commit hooks, once per clone
```

Feature work is spec-kit: `/speckit-design <description>` on a branch `NNN-name`, then
`/speckit-build` in a new session. A release is a `v*` tag and nothing else publishes.

Commit messages are Conventional Commits (`.githooks/commit-msg`); the scope is the spec number
for spec work, `feat(001): ...`. Pull request bodies follow `.github/pull_request_template.md`.

## Traps

None yet. Write one here, dated, the day it costs time.
