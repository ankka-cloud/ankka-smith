# Contract: a scene in speech

Additions to `specs/001-meeting-in-text/contracts/scene.md`. A scene file written for a text venue
plays in a speech venue without change.

## Playing

`smith-stage play <scene> --venue speech [--edges 2] [--edge-command "…"] [--rate 200]`

The stage starts its stand-in speech venue and `--edges` edge processes (`--edge-command`, by
default `uv run --project edge smith-edge`), keeps that many running, and stops them all when the
scene ends. Each staged participant takes a seat in the venue and its lines are heard there; a
claim code is said as any line is.

## What a scene may add

```yaml
lines:
  - id: l3
    from: carol
    cue: {spoken: l2}            # the venue finished speaking the smith's reply to l2
    says: "Smith, and stock?"
    expect:
      spoke: "stock is running"  # words the venue was given to speak after this line
  - id: e1
    edge: stop                   # not a line: the edge that holds the seat is killed
    cue: {speaking: l3}          # while the venue is speaking the smith's reply to l3
  - id: l4
    from: dev
    cue: {after: 1}
    says: "Smith, which services are running?"
    heard: {part: 0.5}           # the venue hears only this part; or {unclear: true}
    expect:
      spoke-nothing: true
  - id: l5
    from: carol
    cue: {with: l4}              # said at the same time as l4
    says: "we should ask about stock"
```

| Key | Meaning |
|---|---|
| `cue: {spoken: <line>}`, `cue: spoken` | the venue finished speaking the smith's reply |
| `cue: {speaking: <line>}` | the venue is speaking the smith's reply to that line |
| `cue: {with: <line>}` | at the same time as that line |
| `edge: stop` | the edge holding the seat is killed, not asked to stop. Another takes the seat by itself |
| `heard` | how the venue hears the line: `part`, between 0 and 1, or `unclear` |
| `expect.spoke`, `expect.spoke-nothing` | held against what the venue was given to speak (`GET …/spoken`), never against the `said` stream or the record |
| `expect.claims-again: false` | after an `edge: stop`, no participant's seat became unidentified |

In a text venue `spoken` is `reply`, `speaking` happens when the reply begins, `spoke` is `says`,
and `edge: stop`, `heard` and `with` are refused before anything is played.

## The report

Each reply gains `spoke`: the words the venue was given, how many characters it spoke and why it
stopped. `edge` entries are listed with when the edge was killed and when the venue was next given
something to speak.
