# Implementation Plan: A meeting held in speech

**Branch**: `002-meeting-in-speech` | **Date**: 2026-12-27 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/002-meeting-in-speech/spec.md`

## Summary

A convener invites the smith to a meeting in a speech venue: a conferencing system of the ankka
family, not built yet, that hears what each seat says and speaks what a participant gives it. The
smith is told words and gives words marked for how they are spoken; no sound reaches it. The rules
of the meeting held in text hold unchanged.

Three things are built. The **service** learns a second kind of venue: which edge holds the
smith's seat, what was spoken and how far, an answer withheld when a seat joins mid-speech, words
made plain before a claim code or a yes is matched, and marks added to what it says. The **edge**,
`edge/`, is a new Python process that holds one meeting's stream to the venue and passes it to and
from the service over `VenueEndpoint`; it holds nothing, several run, and a meeting whose edge is
lost is taken by the next. The **stage** gains a stand-in speech venue that keeps the interface
and carries no sound, scenes played in it, and `check-venue`, which checks any venue against the
interface rule by rule. The interface itself is `contracts/venue-interface.md`.

## Technical Context

**Language/Version**: Scala `3.9.0` on JDK 21 (`service/`); Python `3.13` (`edge/`, `stage/`)

**Primary Dependencies**: as spec 001 for `service/` (ankka `0.23.0`, ankka-surface `0.2.0`);
`edge/`: `httpx`, `websockets`; `stage/`: adds `websockets`

**Storage**: the installation's Postgres through ankka's entities, views, workflows and timers.
The edge stores nothing and runs on a read-only file system.

**Testing**: munit with `AnkkaTestKit` and `GherkinSuite` over `features/`, each new scenario
against the service, the stand-in venue and two edges (`SpeechFixture`); `pytest` and `ruff` for
`edge/` and `stage/`

**Target Platform**: an ankka installation at `0.23.0` or later; the edge as a container beside it

**Project Type**: one ankka service, one worker process, one command line program

**Languages reached**: none. This is a service built on ankka, not a feature of its SDKs.

**Performance Goals**: the venue is given an answer within 10 seconds for 95 of 100 questions and
something within 4 seconds always (SC-001); `stop` sent within 1 second of `speech.began` (SC-006);
the next question taken within 30 seconds of an edge being killed (SC-005); a scene of 60 lines in
under 5 minutes (SC-008)

**Constraints**: no sound anywhere; no words in a journal; nothing of a meeting in the edge; a
response through the gateway ends at 15 seconds, so `wanted` waits at most 10 and `said` reconnects;
a consumer or view is up to 300 ms behind

**Scale/Scope**: as spec 001; one edge process a meeting; 46 scenarios added across 8 feature files

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

`.specify/memory/constitution.md` is the unfilled template. The gates are the principles of
`CLAUDE.md`.

| Principle | How the design holds it | Passes |
|---|---|---|
| No authority of its own | Nothing new reads the installation. The edge has the venue key and no leave; it cannot make a reading | yes |
| Said aloud is said to everyone | `Disclosure` decides as before, and is asked again when an edge returns. An answer whose speaking began is withheld when a seat joins. The edge is sent only what is said to the meeting | yes |
| Speech is content, never instruction | A claim code and a yes are matched by rule on plain words, whole. Marks are made by a pure function after the words are escaped; the model never writes one. What the venue heard back of the smith's own speech is dropped | yes |
| A person's words can be taken back | Words heard go where typed words go, `UtteranceWords`. No event gains words. There is no sound to take back | yes |
| Every answer has a basis | Unchanged. The basis is kept and never spoken | yes |
| The edge holds nothing | No file, no store. What it needs it is told by the service at the take and by the venue's `hello`. A test kills it at 10 moments and looks where it ran | yes |
| The video is a render | Nothing is drawn. The smith has no picture in this feature | yes |
| No company in this repository | The features and scenes use "shop", "payroll" and invented people. The venue is named by what it is | yes |
| Staged people are held to the same rules | A staged participant's claim code is heard from its seat in the venue, as a person's is. The stand-in venue has no route that puts words into a meeting except as heard from a seat | yes |
| Could this check pass while the thing it checks is false? | Scenarios run with real edges and a venue in which speech takes time. `check-venue` is run against a venue that breaks each rule once. Tasks marked "break it once" name the behaviour to break | yes, with R-15: nothing is shown about a venue that carries sound |

Re-checked after Phase 1: no change.

## Model Check

No model. This repository has no `.claude/rules/models.md` and no `models/`. The one place where
parties race, two edges asking for one meeting's seat, is decided by one command of one entity,
which has one writer; the venue refuses a second seat besides (V-15).

## Project Structure

### Documentation (this feature)

```text
specs/002-meeting-in-speech/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── venue-interface.md   # the speech venue and the smith: ankka.venue.v1
│   ├── edge-http.md         # what an edge calls on the service
│   ├── meetings-http.md     # what a signed-in person calls, added
│   ├── stand-in-venue.md    # the stage's venue, and check-venue
│   └── scene.md             # a scene in speech
└── tasks.md
```

### Source Code (repository root)

```text
service/src/main/scala/smith/
├── domain/
│   ├── Meeting.scala                # venue, edge, away, speaking, withheld; the rules of data-model.md
│   ├── Plain.scala                  # new: words made plain before a rule reads them
│   ├── Marks.scala                  # new: mark and plain, pure
│   ├── Echo.scala                   # new: whether words heard are the smith's own
│   └── ClaimCode.scala              # matched on plain words
├── application/
│   ├── MeetingEntity.scala          # the new commands and events
│   ├── EdgeHold.scala               # new: key value, who holds the seat until when
│   ├── EdgeWatch.scala              # new: timers EdgeWatch, EdgeLimit, ReadingNotice
│   ├── Returning.scala              # new: what follows an edge's return, after the seats are reported
│   ├── Sayings.scala                # arrival in speech, claimed, reading, heard-nothing, rest-alone
│   ├── Words.scala                  # SaidWords gains marked and spoken; UtteranceWords gains Unclear
│   ├── Disclosing.scala             # asked again on return and on a seat joining mid-speech
│   ├── Waker.scala                  # calls the new timers after a restart
│   └── Wiring.scala                 # the new settings
├── api/
│   ├── VenueEndpoint.scala          # wanted, edge, seats, spoken, speaking; echo before Hear
│   └── MeetingsEndpoint.scala       # venue "speech", edge and cannotSit, withheld
└── resources/claim-words.txt        # words that are told apart when heard

service/src/test/scala/smith/
├── domain/                          # PlainSuite, MarksSuite, EchoSuite, MeetingSuite added to
├── SpeechFixture.scala              # new: the kit's service, the stand-in venue, two edges
├── features/                        # HearingFeatures, SpeakingFeatures, EdgeFeatures; the others added to
└── SpeechCriteriaSuite.scala        # new: SC-001 to SC-009

edge/                                # new
├── pyproject.toml
├── Dockerfile
├── src/smith_edge/
│   ├── cli.py                       # smith-edge: wait for a meeting, hold it, exit when it ends
│   ├── service.py                   # edge-http.md: wanted, the hold, seats, utterances, said, spoken
│   ├── venue.py                     # venue-interface.md: the stream, its frames
│   └── passing.py                   # venue to service, service to venue; the stop
└── tests/                           # against a fake service and the stage's stand-in venue

stage/src/smith_stage/
├── speech_venue.py                  # new: the stand-in venue, its clock, its switches, --break
├── check_venue.py                   # new: one check a rule, V-01 to V-17
├── frames.py                        # new: the interface's frames, checked; used by venue and checks
├── play.py, scene.py, report.py     # --venue speech; spoken, speaking, with, heard, edge: stop
└── cli.py                           # speech-venue, check-venue; sit and play take --venue
stage/scenes/                        # speech scenes: two-people, restart, arrivals-mid-answer, forty-questions

local/                               # the edge and the stand-in venue on one machine
docs/limitations.md, README.md, CLAUDE.md, notes/sibling-requests.md
Justfile, .github/workflows/         # just edge; a job on edge/**
```

**Structure Decision**: three of the four parts `CLAUDE.md` names. `edge/` is created, as a
process that passes words and never sound. `stage/` keeps the stand-in venue beside the text venue
because both are programs that sit in seats. `screen/` is not created. `frames.py` lives in
`stage/` and the edge has its own reading of the frames in `venue.py`: two readings of one page,
so that a mistake in one is caught by the other.

## Complexity Tracking

No violation to justify.
