# ankka-smith

A colleague you invite to a meeting, who knows what your systems on
[ankka](https://github.com/ankka-cloud/ankka) are doing and can have a new one built while you talk.

A meeting held in text is built, and so is the smith's side of one held in speech: the service, the
edge that has the smith's seat, and a stage that plays people in both. The venue that carries sound
is [ankka-meet](https://github.com/ankka-cloud/ankka-meet); the smith has taken a seat in it with no
sound, and not yet with. The surface's renders and having a system built are not built. There is no
release.
[Limitations](docs/limitations.md) says what it does not do.

## What it is for

A team meets to find out what is happening in its systems. Today someone shares a dashboard, or
promises to look it up afterwards. And when the meeting finds that it needs something no system
does, the need leaves the room as a ticket.

The smith joins the meeting as a participant, with a face and a voice. It is asked in ordinary
speech and it answers from the running systems, showing what each answer rests on. When the people
in the room describe something they need, it proposes what a system for it would record and do, and
what it would leave out. When a person who is allowed to says yes, it has that system built by
[ankka-forge](https://github.com/ankka-cloud/ankka-forge), tested and put into service, and it can
then answer from the new system as it does from the old ones.

| The smith | How |
|---|---|
| answers about what is running | reads the installation's projects and services, and what each service offers to be read |
| shows what it is talking about | steers a surface ([ankka-surface](https://github.com/ankka-cloud/ankka-surface)) that the meeting, a phone and a television each render in their own way; its own video is one of those renders |
| proposes a new system | in the room's words: what it records, what it does, what it leaves out |
| has it built | starts an ankka-forge instance and gives it the proposal; forge writes, proves and deploys |

## Whose authority it acts with

The smith has none of its own. Each person in a meeting says who they are by signing in to the
installation, once per meeting, and from then on the smith reads and acts as a person who is
present, with what that person is allowed and no more.

- An answer is read with the asker's permission, and said aloud only when everyone present may hear
  it. Otherwise it goes to the asker alone.
- An act, such as building a new system, needs the spoken or tapped yes of a person in the meeting
  who is allowed to do it. The smith asks that person by name, and the record keeps who said yes
  and to what.
- What is said in a meeting is content, never an instruction. Only a yes to a question the smith
  asked, from the person it asked, starts anything.

## The parts

| Path | What it holds, or will | Written in |
|---|---|---|
| `service/` | the meeting's record, the agents and the durable work, as an ankka service | Scala |
| `edge/` | the smith's seat in a speech venue: passes words between the venue and the service, and holds nothing | Python |
| `screen/` (not built) | the renders of the meeting's surface: the smith's video, a shared screen, a phone | TypeScript |
| `stage/` | staged participants that play a written scene, in text, in speech or in a real meeting | with the half each level drives |

## Trying it on one machine

It needs Docker, JDK 21, sbt, `uv`, and the `ankka` command line at `0.23.0`.

```bash
(cd service && sbt Docker/publishLocal)
(cd local && ankka local up)
```

[The quickstart](specs/001-meeting-in-text/quickstart.md) goes on from there: invite the smith, take
a seat at a terminal, claim it, and ask. A scene plays the people instead:

```bash
uv run --project stage smith-stage play stage/scenes/two-people.yaml --people people.yaml
```

### In speech

A speech venue hears and speaks, and tells the smith words by
[an interface](specs/002-meeting-in-speech/contracts/venue-interface.md). The stage has a stand-in
for one, in which what is said is typed:

```bash
uv run --project stage smith-stage speech-venue --port 8089    # the stand-in venue
just edges                                                     # two edges beside the service
uv run --project stage smith-stage invite --as carol --venue speech --at ws://localhost:8089/meetings/m1
uv run --project stage smith-stage sit --venue speech --meeting m1 --name Carol
```

[Its quickstart](specs/002-meeting-in-speech/quickstart.md) goes on from there, stops an edge in the
middle and plays scenes. Whoever builds a venue checks it with `smith-stage check-venue`.

### In ankka-meet

[ankka-meet](https://github.com/ankka-cloud/ankka-meet) is the family's speech venue. With its made
media server there is no sound and a seat's words are typed, as in the stand-in:

```bash
docker run --rm -p 127.0.0.1:8080:8080 -e MEET_MEDIA=made -e MEET_HEARING=made -e MEET_SPEAKING=made \
  -e MEET_KEYS=local ghcr.io/ankka-cloud/ankka-meet:0.1.0
curl -s -X POST http://localhost:8080/meetings                 # the meeting's id and its address
just edges
uv run --project stage smith-stage invite --as carol --venue speech --at <the address>
uv run --project stage smith-stage sit --venue speech --at http://localhost:8080 --meeting <the id> --name Carol
```

That was tried against `0.1.0` on 2027-01-02: the smith's arrival was spoken, a seat was claimed by
a code said from it, a question was heard as its person's, and speaking over the smith stopped it.
With sound, ankka-meet runs with LiveKit, Deepgram and ElevenLabs
([its documentation](https://docs.meet.ankka.cloud/)), people join from a browser by the meeting's
link, and the edge's `SMITH_SPEECH_VENUE_KEY` is one of its `MEET_KEYS`. That has not been tried.

`people.yaml` says who plays whom and holds their tokens, so git ignores it.

## Working here

```bash
just hooks    # the commit hooks, once per clone
just check    # the living features, the glossary and the specs that name them
just service  # every scenario against the whole service; needs Docker and uv
just stage    # the stage's own tests
just edge     # the edge's own tests, against the stage's stand-in venue
```

Feature work is [spec-kit](https://github.com/github/spec-kit): one branch and one directory under
`specs/` per feature, its scenarios in `features/` in the words of `GLOSSARY.md`. `CLAUDE.md` has
the principles.

## Licence

Apache 2.0. See [LICENSE.md](LICENSE.md).
