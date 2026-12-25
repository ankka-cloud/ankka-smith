# Implementation Plan: A meeting held in text

**Branch**: `001-meeting-in-text` | **Date**: 2026-12-25 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/001-meeting-in-text/spec.md`

## Summary

A person of an installation invites the smith to a meeting in a text venue. People claim their
seats, ask it about the installation's running systems, and are answered from those systems, as
the asker, with a recorded basis. An answer reaches the meeting only when everyone present may
read it, or on the asker's yes. A stage plays written scenes against it.

The smith is one ankka service, `service/`, in Scala on ankka `0.23.0`, whose descriptor declares
`actsForPeople`. A person gives it a leave when they start a claim; every reading is made through
`leaves.acting(leave)`, so the platform holds the smith to what that person may read and to
reading only. The meeting is an event sourced entity that holds who, when and what happened, and
no words; words live in key value entities that can be emptied. Each question runs as a workflow
that drives an agent whose tools are the readings; the basis is written by the tools, never by the
model. The text venue and the stage are one Python program, `stage/`, that reaches the service
over the contract a later edge will use. The surface is ankka-surface's library, mounted closed.

## Technical Context

**Language/Version**: Scala `3.9.0` on JDK 21 (`service/`); Python `3.13` (`stage/`)

**Primary Dependencies**: ankka `0.23.0` (`ankka-sdk`, `ankka-runtime`, `ankka-http`,
`ankka-agent`, `ankka-auth-oidc`, `ankka-telemetry-otlp`, `ankka-testkit`);
`cloud.ankka:ankka-surface_3` `0.2.0`; Python: `httpx`, `starlette`, `uvicorn`, `pyyaml`

**Storage**: the installation's Postgres, through ankka's entities, views and workflows. Nothing
of its own.

**Testing**: munit with `AnkkaTestKit` and `GherkinSuite` over `features/`; `TestModelProvider`
for the model; `ScriptedService` for other services; `pytest` and `ruff` for `stage/`

**Target Platform**: an ankka installation at `0.23.0` or later that admits acting for people

**Project Type**: one ankka service and one command line program

**Languages reached**: none. This is a service built on ankka, not a feature of its SDKs.

**Performance Goals**: an answer about what is running within 10 seconds for 95 of 100 questions
(SC-001); a scene of 60 lines in under 3 minutes against a scripted model (SC-008); the next
question taken within 30 seconds of a restart (SC-009)

**Constraints**: no reading under any identity but a leave; no words in a journal; a response
through the gateway ends at 15 seconds, so every stream reconnects; a token under a leave lives 5
minutes and is the runtime's to take

**Scale/Scope**: meetings of up to 20 seats and some hundreds of utterances; tens of meetings at
once; the scenarios of 9 feature files

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is the unfilled template, as the family's conventions leave it.
The gates are the principles of `CLAUDE.md`.

| Principle | How the design holds it | Passes |
|---|---|---|
| No authority of its own | Every reading goes through `leaves.acting(leave)`. The service's own client is used only for its own components. `MeetingsEndpoint` refuses acting services, so nothing reaches the smith through another service's leave | yes |
| Said aloud is said to everyone | `Disclosure` decides how an answer is given from who is present at that moment and the askings; the venue is sent only what is given to the meeting; an answer for the asker alone never passes through the venue | yes |
| Speech is content, never instruction | Words reach the model as quoted content. The only things that start anything are a claim code and a yes, both matched by rule in the meeting entity, never by the model. What a reading returns is passed to the model as a tool result and to nothing else | yes |
| A person's words can be taken back | `MeetingEntity`'s events carry no words. Words are in `UtteranceWords`, a key value entity. The agent keeps no memory | yes |
| Every answer has a basis | The reading tools write each reading to `AnswerEntity` before returning to the model. An answer with an empty basis is given as "I do not know", with what was read | yes |
| The edge holds nothing | There is no edge in this feature. The text venue holds its seats' connections and nothing of the smith's; killed, its seats leave | yes |
| The video is a render | Nothing is drawn. The surface is steered and readable; a render is a later feature | yes |
| No company in this repository | Features, scenes and tests use the invented projects "shop" and "payroll" and invented people | yes |
| Staged people are held to the same rules | A staged participant starts a claim with a person's own token, answers the leave as that person, and says the code from its seat, over the same routes | yes |
| Could this check pass while the thing it checks is false? | Each scenario is run by `GherkinSuite` against the whole service; T-numbered tasks break each rule once (tasks.md). What the test kit cannot stand in for, a control plane read, is named in research R-14 and covered by the scene on an installation | yes, with R-14 |

Re-checked after Phase 1: no change.

## Model Check

No model. This repository has no `.claude/rules/models.md` and no `models/`. The two places where
parties could race, a claim code said from two seats and a yes said while the people present
change, are each decided by one command of one entity, which has one writer.

## Project Structure

### Documentation (this feature)

```text
specs/001-meeting-in-text/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── meetings-http.md     # what a signed-in person calls
│   ├── venue-http.md        # what a venue calls, the text venue first
│   ├── readings.md          # what the smith reads of the installation, and how it asks
│   └── scene.md             # a scene file and the stage's report
└── tasks.md
```

### Source Code (repository root)

```text
service/
├── build.sbt
├── project/
├── service.json                         # "actsForPeople": true
├── src/main/scala/smith/
│   ├── Main.scala
│   ├── domain/                          # pure: no ankka import
│   │   ├── Meeting.scala                # state, events, the rules of seats, claims and yeses
│   │   ├── Addressing.scala             # by name, follow-ups, by judgement
│   │   ├── ClaimCode.scala
│   │   ├── Disclosure.scala             # to the meeting or to the asker alone
│   │   ├── Presence.scala               # when each person was present
│   │   └── Reading.scala                # a reading, an asking, a basis
│   ├── application/
│   │   ├── MeetingEntity.scala          # event sourced; no words
│   │   ├── UtteranceWords.scala         # key value; emptied when taken back
│   │   ├── AnswerEntity.scala           # key value; an answer, its basis and askings
│   │   ├── SaidWords.scala              # key value; what the smith said
│   │   ├── MeetingRows.scala            # views: utterances, answers and what was said, by meeting
│   │   ├── QuestionWorkflow.scala       # one per question, with the answer's limit
│   │   ├── SmithAgent.scala             # the agent and its reading tools
│   │   ├── AddressingJudge.scala        # the agent that judges whether it is asked
│   │   ├── Readings.scala               # the port: platform, operations, askings
│   │   ├── LeaveReadings.scala          # the port over leaves.acting(leave)
│   │   ├── LeaveEnder.scala             # consumer: ends a leave when its person is gone
│   │   └── MeetingSurface.scala         # the vocabulary, and steering
│   └── api/
│       ├── MeetingsEndpoint.scala       # people, signed in
│       └── VenueEndpoint.scala          # a venue, by its key
└── src/test/scala/smith/
    ├── domain/                          # munit, no kit
    ├── SmithFixture.scala               # the kit, the scripted model, the stand-in installation
    ├── features/                        # one GherkinSuite per feature file, and its steps
    └── SceneSuite.scala                 # runs stage/ against the service the kit started

stage/
├── pyproject.toml
├── src/smith_stage/
│   ├── cli.py                           # smith-stage venue | play | sit | claim
│   ├── venue.py                         # the text venue
│   ├── scene.py                         # a scene file, checked
│   ├── play.py                          # lines on their cues, expectations held
│   ├── person.py                        # a claim, as a person makes one
│   └── report.py
├── scenes/                              # invented projects and people only
└── tests/

local/                                   # what `ankka local up` reads: the project on one machine

features/                                # the living features, read by both
```

**Structure Decision**: two parts of the four `CLAUDE.md` names. `service/` is the ankka service.
`stage/` holds the text venue and the player together, because in text they are the same thing: a
program that sits in seats and types. `edge/` and `screen/` are not created. The features stay at
the repository's root and `service/`'s suites read `../features`.

## Complexity Tracking

No violation to justify.
