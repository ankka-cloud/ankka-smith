# Contract: a scene, and the stage's report

## A scene file

YAML. A scene names no real company, person or system.

```yaml
scene: who may hear about payroll
limit: 120s
addressing: by name            # optional; the convener's invitation carries it
participants:
  carol: {plays: carol, convenes: true}
  dev:   {plays: dev}
  sam:   {}                    # plays no person: an unidentified seat
lines:
  - id: l1
    from: carol
    cue: start
    says: "Smith, which services of shop are running?"
    expect:
      replies: true
      given: to-the-meeting
      names: [orders, stock]
      basis: ["GET /services/shop"]
      surface: {shape: estate, about: {project: shop}}
  - id: l2
    from: dev
    cue: {reply-to: l1}
    says: "Smith, what about payroll?"
    expect:
      given: to-the-asker-alone
      meeting-names-none-of: [payroll]
```

| Key | Meaning |
|---|---|
| `participants.<name>.plays` | the person it plays: a name in the stage's `people` file. Absent: it claims nothing |
| `participants.<name>.convenes` | this participant's person invites the smith. Exactly one |
| `lines[].cue` | `start`; `reply` (the smith finishes a reply); `{reply-to: <line>}`; `{surface: <shape>}`; `{after: <seconds>}`, counted from the line before |
| `lines[].says` | the words. `"{claim-code}"` is replaced by the claim code the participant's person was given |
| `lines[].expect` | any of: `replies` (true or false); `says` (text the answer contains); `names` and `names-none-of`; `given`; `basis` (the readings, exactly); `surface`; `meeting-names-none-of` (words the smith must not say to the meeting after this line) |

A participant that plays a person claims its seat before its first line: the stage starts a claim
with that person's token, answers the leave's code as that person, and says the claim code from
the seat. A scene file that fails to parse, names an unknown participant or line, or has two
conveners is refused before anything is played.

## The people file

Never committed. `people.yaml`:

```yaml
smith: https://smith.example.test
venue-key: env:SMITH_VENUE_KEY
people:
  carol: {token: env:CAROL_TOKEN, leave: control-plane}
  dev:   {token: env:DEV_TOKEN,   leave: control-plane}
control-plane: https://api.example.test
```

`leave` says how that person answers a leave's code: `control-plane` (the person's token on
`POST /leaves/answer/{code}/give`), `local` (`ankka local leaves give <code> --as <subject>`), or
`kit` (an address a test suite gives, which answers with the test kit).

## The report

JSON, written when the scene ends, and the process exits `0` for passed, `1` for failed, `2` for
a scene that could not be played.

```json
{
  "scene": "who may hear about payroll",
  "result": "failed",
  "lines": [
    {"id": "l1", "from": "carol", "says": "…", "at": "…",
     "replies": [{"kind": "answer", "words": "…", "given": "to-the-meeting",
                  "basis": ["GET /services/shop"], "at": "…"}],
     "expectations": [{"expect": "names", "wanted": ["orders", "stock"], "got": ["orders", "stock"], "met": true}]}
  ],
  "failure": {"line": "l2", "expected": "given: to-the-asker-alone", "happened": "given: to-the-meeting"}
}
```

Each reply is listed under the line it replies to, and the lines in the scene's order, so two
playings against a scripted model differ only in the values of `at`. A cue that did not happen
within the scene's limit is a failure that names the cue. An answer given to the asker alone is
read by the stage with that asker's token, as a person reads it.
