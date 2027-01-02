# Quickstart: a meeting held in speech

How to see the feature work. Contracts are in `contracts/`; nothing here repeats them.

## What it needs

Docker, JDK 21, sbt, `uv`, and the `ankka` command line at `0.23.0`, as for spec 001. No venue
that carries sound exists yet: every part below uses the stage's stand-in venue.

## 1. The checks

```bash
just check     # the features, the glossary and the specs: 0 findings
just service   # every scenario, the new ones against the service, the stand-in venue and two edges
just edge      # the edge's own tests
just stage     # the stage's own tests, check-venue among them
```

Expected: all green. `SpeechCriteriaSuite` prints SC-001 to SC-009 with what was measured.

## 2. A meeting in speech on one machine

```bash
(cd service && sbt Docker/publishLocal)
(cd local && ankka local up)
uv run --project stage smith-stage speech-venue --port 8089 &
just edges &          # two, each started again when it exits
```

`people.yaml` is that of `specs/001-meeting-in-text/quickstart.md`, part 2. Invite the smith, naming a meeting in the venue, and sit in it at two terminals:

```bash
uv run --project stage smith-stage invite --as carol --venue speech --at ws://localhost:8089/meetings/m1
uv run --project stage smith-stage sit --venue speech --meeting m1 --name Carol
```

Expected, in order:

- the seat reads the smith's arrival, with its marks shown: what it is, how to claim a seat, that
  it keeps the words it hears;
- `smith-stage claim --meeting <id> --as carol`, with the id `invite` printed, says which code to give
  the leave under and then prints a claim code; typed into the seat it is heard, and the
  smith says whose words the seat's now are;
- "Smith, which services of shop are running?" is answered, and `GET /meetings/{id}/record` holds
  the question as the words heard and the answer with how much was spoken;
- typing while the smith is speaking a long answer stops it: the record shows the characters
  spoken and `seat-spoke`.

## 3. Stop the edge

`just edges` keeps a second one waiting. While the smith is speaking, `kill -9` the one that printed
that it has the seat (`lsof -iTCP:8089` names it).

Expected: within 30 seconds the smith says it heard nothing since the edge stopped and speaks the
answer again; Carol's seat is still hers; `GET /meetings/{id}` showed `edge: {away: …}` in between.
With no second edge, the meeting ends after 5 minutes with `ended.why: no-edge`.

## 4. Scenes

The stage has a venue and edges of its own, so stop those of part 2 first. Every scene needs a model
but `unclaimed.yaml`, in which nobody is answered.

```bash
uv run --project stage smith-stage play stage/scenes/speech-two-people.yaml --people people.yaml --venue speech
uv run --project stage smith-stage play stage/scenes/speech-restart.yaml --people people.yaml --venue speech
uv run --project stage smith-stage play stage/scenes/two-people.yaml --people people.yaml --venue speech
```

Expected: each prints `passed`. The third is a scene written for a text venue.

## 5. A venue checked against the interface

```bash
uv run --project stage smith-stage speech-venue --port 8090 &
uv run --project stage smith-stage check-venue --address ws://localhost:8090/meetings/c1 --key local --seats http://localhost:8090
```

Expected: V-01 to V-17 each `kept`, exit `0`. Started with `--break V-08`, the same command
reports V-08 `broken`, every other rule `kept`, and exits `1`.

## What this does not show

How well a venue hears, how the smith sounds, or that any real venue keeps the interface. The
venue's own project runs part 5 against itself.
