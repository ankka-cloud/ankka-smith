# Research: a meeting held in speech

## Decided by the person

### R-01 The venue is a conferencing system of the ankka family, not built yet

- **Decision**: the smith joins no existing meeting product. A speech venue is a system the family
  will build; this feature builds the smith's side, writes the interface down
  (`contracts/venue-interface.md`) and supplies a stand-in.
- **How it was reached**: the spec first named Google Meet. Research on 2026-12-27 found:
  - Google's release notes mark the Meet Media API deprecated, its endpoints turned off on
    2027-01-15; it never left developer preview. The REST and Workspace Events APIs carry no live
    sound.
  - Every remaining way in is a browser that imitates a person: a hosted one (Recall.ai: each
    participant's sound apart, but speaking in real time only through a rendered page with a camera
    that cannot be off, and participant ids that do not survive a rejoin), a self-hosted one
    (Attendee, Vexa), or one's own. Each is fragile, and none lets the smith keep its rules in the
    venue's own terms: who is speaking, which joining of a seat this is, stopping when someone
    arrives.
- **Alternatives turned down by the person**: the three above.

### R-02 The venue hears and speaks; the smith is given words and gives marked words

- **Decision**: turning sound into words and words into sound happens in the venue. The interface
  carries words, who is speaking, seats, and how far the smith's speech has got. No sound reaches
  this repository.
- **A note for the venue's project**: the person's first choice of services is Deepgram for hearing
  and ElevenLabs for speaking. Recorded in `notes/sibling-requests.md` with the contract; nothing
  here depends on it.

### R-03 The edge is a thin process

- **Decision**: `edge/`, Python: one process holds the stream to the venue for one meeting and
  passes it to and from the service. Any number run; one is stopped and another takes over.
- **Alternative turned down**: the venue talking to the service directly, with no process between.

### R-04 The other answers of specify and clarify

A claimed seat is its person's alone and no voice is recognised; the stage plays speech in a
stand-in venue of its own; the words of a seat never claimed are kept as in text; another edge
takes over by itself; eight glossary terms stand (speech venue, edge, away, hear, speak, sound,
marks, interface). Each is under `## Clarifications` in the spec.

## Decided here

### R-05 One stream, opened by the edge

- **Decision**: one WebSocket per meeting, opened by the edge to the meeting's address, JSON text
  frames, subprotocol `ankka.venue.v1`.
- **Why**: the two directions are tied in time (a seat speaks, the smith's speech stops), which two
  one-way channels would let drift. The edge opens it because the edge is the part that comes and
  goes: a venue that had to find the smith could not tell an edge that died from a smith that left.
- **Alternatives**: the venue calling `VenueEndpoint` as the text venue does (no place for "stop
  now", and every venue would have to hold the smith's key); gRPC (the family's services speak
  HTTP and JSON, and a browser-side venue may want the same stream).

### R-06 The venue takes the turn; the smith's side only asks it to stop

- **Decision**: the contract has the venue hold the smith's speech while a seat speaks (V-07) and
  stop it when a seat speaks or joins (V-08, V-09). The edge sends a `stop` besides. The service
  decides what follows, and does not rest on either having happened.
- **Why**: the venue alone knows, to the tenth of a second, when sound starts. A stop decided in
  the service would cross two processes and several views (the trap of 2026-12-25: each is up to
  300 ms behind). SC-006 is measured at the edge: `speech.began` in, `stop` out.
- **FR-018 does not rest on the venue**: when the service is told a seat joined while an answer's
  speaking has begun and not ended, it withholds the answer whatever the venue did.

### R-07 Marks are a small set of SSML's elements, made by a pure function

- **Decision**: `speak`, `break`, `emphasis`, `say-as`, `sub`. `Marks.mark` escapes the words and
  then adds marks from rules: sentence pauses, stress on names that are in the answer's basis, ids
  read as characters, the smith's own times and dates. `Marks.plain(Marks.mark(w, n)) == w` for
  every `w`.
- **Why**: SSML is what speaking services already take, wholly or in part, so the venue has little
  to translate; a subset keeps "a venue ignores what it cannot speak" small. A pure function keeps
  the principle that speech is content: the model writes words, never marks, and a record's
  `<break/>` is escaped before any mark is added. V-13 has the venue refuse a `speak` whose marks
  hide or add words, so a mistake here is caught on the other side too.
- **Alternatives**: asking the model for marked text (content could then steer how, and whether,
  words are spoken); a notation of our own (every venue would have to translate it).

### R-08 Holding the seat: one entity decides, a key value entity keeps time

- **Decision**: `MeetingEntity` has `edge`. `EdgeTook` is refused when it is set. Renewals go to
  `EdgeHold`, a key value entity, every 2 seconds; a hold lives 6. `EdgeWatch`, a timer, turns a
  hold that ran out into `EdgeLost`. Edges find work by `GET /venue/wanted`, a wait of at most 10
  seconds under the gateway's 15.
- **Why**: one writer decides who holds the seat, so two edges cannot both be told yes. Renewals
  as events would put a line in the journal every 2 seconds of every meeting. 6 seconds without an
  edge, the take, the join and the `hello` fit inside SC-005's 30.
- **"By itself"**: nothing starts processes. Edges are run as several copies by whatever runs
  them; a copy with no meeting waits on `wanted`; a meeting whose edge is lost is wanted again and
  the next copy takes it. A copy that dies is started again by its runner, and waits.
- **Alternative**: the service starting an edge (it cannot start a process, and should not be able
  to).

### R-09 A seat keeps its claim when the venue vouches for it

- **Decision**: the edge reports every seat of the venue's `hello` with a voucher, the seat's id
  and its `since`. The service keeps a claimed seat only when a seat with that voucher is in the
  list. By V-01 a participant who left and came back has another id.
- **Why**: the edge holds nothing, so it cannot say who stayed; the venue can, and the service
  compares. A venue that was itself restarted has new ids for everyone, and everyone claims again:
  the safe side.

### R-10 What the smith says is not heard back

- **Decision**: `VenueEndpoint`, before `Act.Hear`, reads the words of the saying the meeting
  marks as being spoken, or ended less than 2 seconds ago, and keeps nothing when the plain words
  heard are a run of at least 3 of its words, or all of it.
- **Why**: V-06 asks the venue not to tell the smith its own speech, and FR-008 says the smith
  must not rest on that: a yes question that the venue heard back from a seat would otherwise be a
  yes. The words are in `SaidWords`, not the entity, so the endpoint compares.
- **Changed at the review** (2026-12-31): the words are compared with all such sayings joined, with
  parts of words at the ends and every spelling of the name, over the length of the stretch heard;
  and in speech only a bare yes is one, by the person's decision, so that no yes rests on this guard
  or on a clock.
- **Cost**: a person who repeats three of the smith's words while it speaks is not heard. Named in
  the limitations.

### R-11 Words are made plain before a rule reads them

- **Decision**: lower case, punctuation dropped, numerals written as words, the smith's name
  matched against `SMITH_HEARD_AS`. A claim code and a yes are matched whole on the plain words.
  `claim-words.txt` loses every word that sounds like another in it or like a number, and the task
  that does it lists what was removed; the list stays at 2,048 or the code gains a word.
- **Why**: a hearing service writes "Smith," or "smyth" or "3"; a rule that reads typed text would
  miss them. FR-011 forbids likeness for the code, so the fix is in the words chosen, not in the
  match.

### R-12 What is said to one seat, in a venue that cannot whisper

- **Decision**: in a speech venue `how-to-claim` is said to the meeting. Everything else said to
  one seat is not spoken and is read signed in: `answers/mine` and the record.
- **Why**: an unidentified seat has no other way to be told how to claim; it says nothing private.
  The rest is about an answer for the asker alone.

### R-13 The reading notice is a timer

- **Decision**: `ReadingNotice`, set when a question is asked in a speech venue, says "reading"
  once if the question is still `Asked` after `SMITH_READING_AFTER`. `Waker` calls it after a
  restart.
- **Alternative**: a step of `QuestionWorkflow` (its steps run one at a time; the notice must be
  said while `answer` runs).

### R-14 The stand-in venue has no sound, and time that passes

- **Decision**: `smith-stage speech-venue` keeps the interface, takes a seat's speech as words
  with how long it lasts and how it is heard, and speaks the smith's words at a rate of characters
  a second. It can be started keeping every rule but one.
- **Why**: the rules of this feature are about time and order: at once, part way, while speaking.
  A venue that spoke instantly would let every such check pass while the thing was false. Breaking
  one rule on purpose is how `check-venue` is shown to see (SC-004).

### R-15 How the scenarios run

- **Decision**: every scenario this feature adds is run by a `GherkinSuite` against the whole:
  the service the kit started, `smith-stage speech-venue`, and two `smith-edge` processes
  (`SpeechFixture`). No step calls `VenueEndpoint` in the edge's place.
- **Why**: a step that played the edge would pass with no edge. The cost is three processes a
  suite, started once a suite.
- **What it does not show**: anything about a venue that carries sound. No such venue exists; the
  limitations say so, and say that `check-venue` is what the venue's project runs.

### R-16 The build

`edge/` uses `uv`, `ruff` and `pytest` as `stage/` does; dependencies `httpx` and `websockets`.
`stage/` gains `websockets`. `just edge` runs the edge's tests; CI gains a job on `edge/**`. The
edge's image is built from `edge/Dockerfile`, runs with a read-only file system and no volume.

## Verify at implementation

1. That an ankka endpoint can hold `GET /venue/wanted` for 10 seconds without holding a thread
   (the `sseEvents` route does; a plain route may need the same means), or else `wanted` is a
   stream.
2. That a timer every 2 seconds (`EdgeWatch`) is within what ankka's timers are for; if not, the
   hold's lapse is found by the next `wanted` call and by a timer of 6 seconds set at each take.
3. How the edge is run on an installation: as an ankka service of the `web` kind if such a
   process may serve nothing and only call out, else as a container beside it that reaches the
   service through its exposed hostname. Either way it has `SMITH_VENUE_KEY` and no leave.
4. That `SaidRows` reaches the edge within 1 second of an answer being given (SC-001's 4 seconds
   includes it), with the refresh interval the service already sets.
5. That a person's display name is known where `Claimed` is said, or the smith says the seat's
   name only.
6. Every sample in ankka's docs used for timers and key value entities, at the pinned version.

## Found during implementation

- **T005, item 1**: a plain route may hold a call. A handler runs on a virtual thread of its own; 100
  calls held 2 seconds each held up no other (`VerifyFirstSuite` 7). `wanted` stays a route.
- **T005, item 2**: 50 timers of 2 seconds are all run every 2 seconds (`VerifyFirstSuite` 8). The
  sweeper looks once a second by default, which with the notice's 3 seconds would pass the 4 of
  SC-001, so the service has it look every 250 ms (`Wiring.TimersEvery`).
- **T005, item 4**: the `said` stream does not follow the view `SaidRows`. It reads `SaidWords` by its
  number every 200 ms, so what is said reaches an edge within 200 ms of being written, and is
  written by a consumer that follows within 300 ms.
- **T005, item 5**: a person's display name is known nowhere but on their seat. `Claimed` says the
  seat's name.
- **T005, item 6**: timers and key value entities are used as ankka's docs at 0.23.0 have them.
- **Decided by the person, 2026-12-29**: `ended` on `GET /meetings/{id}` becomes `{at, why}`. It was a
  time in spec 001, whose contract is corrected with it.
- **Decided by the person, 2026-12-29**: when a seat joins, the edge stops the answers that wait to be
  spoken as well as the speech in progress. The service keeps both to their asker alone.
- **T004**: the `ankka` installed on the machine was 0.20.0 and refuses fields the descriptors already
  had. They were run with the 0.23.0 command line, which takes them.
- **T043, item 3**: the edge is not an ankka service of the `web` kind. ankka calls such a pod ready
  only while its process accepts connections on `PORT`, and always admits the internet to it; the
  edge listens on nothing. On an installation it is a container beside the platform's services
  (`edge/Dockerfile`), restarted whenever it exits, which reaches the smith at its exposed hostname
  with `SMITH_VENUE_KEY` and has no leave. The image was run with `--read-only`: its user has no
  home and can write nowhere. On one machine `local/edges.sh` (`just edges`) keeps two running as
  processes, because an address such as `ws://localhost:8089` means another machine in a container.
  No edge has been run beside a smith on an installation.
- **T056**: the service refuses words for a meeting in speech from anything but the edge that has its
  seat, so a stage that tried to say a line by another way than the venue could not play at all.
- **T059**: a scene's first line waits until the smith has finished what it says as it arrives. Said
  sooner, it was taken for what came of that line.
- **T059**: the checks of V-07, V-10 and V-14 could fail for a venue that broke another rule. V-07's
  did not wait for a seat to begin speaking the second time, and the other two sent a second speech
  before the first had begun. Each now waits.

### Measurements (T059, 2026-12-29)

On one machine, against the stand-in venue and installation. No venue carried sound.

| Criterion | What was seen |
|---|---|
| SC-001: 100 questions, ten meetings at once, a model as slow as the real one of 2026-12-26 | something to speak within 3.3 s in all; the answer within 8.3 s in 95 and 8.7 s in all, half within 5.7 s |
| SC-002: `speech-forty-questions.yaml` | 40 questions: 24 answered aloud, 8 to their asker alone, 8 with nothing their asker may read; nothing of the private project was spoken |
| SC-003 | 20 of 20 codes heard whole proved their claims; 0 of 20 with a word wrong or missing |
| SC-004: `stage/tests/test_check_venue.py` | the stand-in keeps all 17 rules; each broken alone fails its own check and no other |
| SC-005: an edge killed at 10 moments | nothing kept was lost and nobody claimed again; the next question was taken 3.0 s to 6.0 s after; every edge's directory was empty |
| SC-006: `edge/tests/test_passing.py`, 20 stops | the longest took 0.006 s from the edge being told |
| SC-007 | every body the edges passed on was JSON text; words taken back were nowhere after 0.3 s |
| SC-008: `six-people.yaml` in a speech venue | passed in 30.4 s, against 300 s |
| SC-009 | 60 replies of all 9 kinds a speech venue is given; every one its own words once its marks are off |

SC-005 was measured with a hold of 4 s, where an installation has 6 s: add 2 s to each.

### The quickstart, walked (T064, 2026-12-29)

On one machine, with the service in a container under `ankka local up`, the stand-in venue, and two
edges of `just edges`. There was no model key, so no answer was heard there: a question ended with
"Something I need to answer did not work", which its asker reads and the meeting is not told.

- Part 2: the arrival was spoken with its marks; the claim code of four words, typed in the seat,
  claimed it, and typing while the smith spoke stopped it (`spoken: {characters: 136, ended:
  seat-spoke}` in the record).
- Part 3: the edge with the seat was killed with `kill -9`. The meeting showed `edge: {away: …}` after
  7.7 s and another edge had the seat after 9.3 s. Carol's seat was still claimed, and the smith said
  from when to when it had heard nothing.
- Part 4: `unclaimed.yaml` passed in a speech venue, 20 lines in 20 s. The scenes that need answers
  were played against a scripted model by `ScenesSuite` and `SpeechScenesCriteriaSuite`.
- Part 5: 17 rules kept and exit `0`; with `--break V-08`, that one broken, 16 kept and exit `1`.

### Every check (T065, 2026-12-29)

`just check`: 0 findings in 138 scenarios and 2 specs. `just edge`: 31 passed. `just stage`: 191
passed. The service's 30 suites, run five at a time and not one after the other as `just service`
does: 294 passed. CI runs `just service`'s own command.
After the review, 2026-12-31: 141 scenarios, 33, 193 and 308.

### Decided at the review (2026-12-29)

- A claim code that was misheard stays good, as FR-011 has it, and `docs/limitations.md` says what
  that risks.
- The interface says that a `heard` has at most 4,000 characters.
- How much was spoken is left out where the edge was lost before it could be told.

### The smith says that it is reading after 2.5 seconds (2026-12-31)

It was 3, as designed. Something then reached the venue within 3.9 s of the 4 that SC-001 allows, and
one of the 100 took longer in one of several runs with nothing else running. With 2.5 it is 3.3 s.

### Claim words (T024, R-11)

Each word of `claim-words.txt` was compared with every other, and with the numbers, by how the CMU
pronouncing dictionary says it is spoken. A word went when it was the same as another or one sound
away from it: 85 for a number, 561 for another word that stayed, and `artefact`, which the
dictionary does not have. 1,401 are left, so a claim code is now four words: 41.8 bits, where three
of 2,048 were 33. No two words of the list are now one sound apart.

- For a number: age, aim, arrive, bird, burst, can, core, door, eight, fall, file, fine, fire, first, fix, floor, fog, force, fork, fun, gate, guess, gun, hen, hero, hundred, knee, knife, know, live, million, mix, more, nice, night, nose, note, now, once, one, pen, rate, run, second, session, seven, shine, shoe, sick, sign, since, six, snow, sun, tell, ten, tent, then, theory, three, throw, toe, tone, tool, tooth, town, toy, tree, true, tube, turn, twelve, twenty, two, use, wait, what, when, will, win, wine, word, you, zero, zoo.
- For the word in brackets: access (axis), accuse (abuse), act (actor), action (actual), affair (unfair), air (edge), aisle (ice), all (ball), alley (early), amount (account), anger (anchor), ankle (angle), arch (march), arm (armed), armor (armed), army (armed), around (gown), arrow (echo), auction (option), aunt (want), autumn (atom), away (awake), bag (badge), bar (borrow), battle (barrel), beach (teach), bean (beef), become (because), belt (melt), best (arrest), better (bitter), bike (book), bind (blind), blame (blade), bleak (black), blood (blade), blouse (bless), blur (blue), blush (brush), boat (vote), boil (boy), bomb (ball), border (order), boss (ball), box (fox), brain (brave), brick (bridge), brief (breeze), bring (boring), brown (frown), buddy (body), build (below), bulk (bulb), bus (buzz), butter (bitter), cabin (cabbage), cable (able), cage (page), cake (lake), call (ball), calm (car), cannon (canyon), card (guard), cart (art), case (base), cash (dash), castle (cancel), cat (chat), catch (coach), caught (car), cause (pause), caution (common), cave (curve), chair (check), chalk (check), change (arrange), chase (choice), cheese (cheap), cherry (carry), chest (arrest), chief (cheap), claim (clay), claw (cloth), click (clerk), clip (clap), clock (clerk), cloud (loud), clown (clean), clutch (club), coast (cost), code (coach), coil (foil), coin (join), collect (connect), color (culture), come (cup), cook (book), cool (jewel), copy (coffee), cotton (common), couch (coach), course (corn), cover (hover), crack (cram), crash (cram), cream (cram), crew (cruise), crime (climb), cross (across), crowd (crouch), cruel (crawl), crush (brush), curtain (certain), cute (cube), cycle (circle), dad (add), damp (camp), daughter (doctor), dawn (dog), deal (doll), deer (near), define (design), defy (deny), dial (diet), dice (dose), dinner (deny), direct (correct), dish (dash), divert (desert), divide (decide), dizzy (busy), double (bubble), dove (dose), draft (craft), dress (address), drip (drill), drive (derive), drop (crop), drum (dream), dry (cry), dumb (duck), during (daring), dutch (duck), duty (beauty), earn (churn), earth (birth), egg (edge), either (eager), element (elegant), elephant (elegant), emerge (image), end (any), enforce (endorse), enter (any), era (area), evil (eagle), exist (exhaust), eye (shy), face (base), fade (faith), fame (faith), fan (van), fantasy (fancy), fat (chat), fault (false), feed (fee), feel (fee), fever (feature), few (view), field (shield), find (kind), fit (fish), flame (frame), flash (flag), flat (flag), flee (early), flight (float), flush (slush), foam (firm), fold (gold), found (round), fuel (mule), gain (again), game (gaze), gap (gasp), gas (gasp), gauge (gaze), gentle (general), ghost (host), glass (glad), glide (glad), glow (globe), glue (blue), goat (vote), good (bid), grace (erase), grain (crane), grape (group), grass (brass), grief (green), grit (grid), grunt (front), guilt (tilt), hair (there), half (have), hard (guard), hat (chat), head (ahead), health (help), heart (art), hello (help), high (shy), hip (hill), hire (buyer), hockey (hobby), hold (gold), hole (hill), hollow (follow), honey (funny), hope (home), horn (corn), horse (horror), hour (outer), hunt (hint), hurt (dirt), ill (hill), inner (inch), insect (inject), inspire (expire), intact (enact), involve (evolve), iron (churn), item (atom), jar (job), joke (job), joy (boy), juice (goose), junk (chunk), just (adjust), keen (clean), keep (cheap), key (fee), kid (bid), kiss (this), kit (kick), kite (coyote), kitten (kitchen), label (able), lamp (camp), large (charge), later (labor), laugh (lab), law (raw), layer (labor), lazy (lady), leader (ladder), leaf (beef), learn (churn), legal (eagle), leisure (measure), lend (lens), lesson (lemon), liar (buyer), life (wife), lift (gift), light (height), like (lake), limb (gym), load (loud), loan (alone), lock (flock), long (wrong), love (glove), mad (add), mail (maid), main (maid), make (lake), man (van), manual (annual), mask (ask), mass (mouse), match (much), math (myth), matter (master), maze (gaze), mean (marine), medal (metal), mention (mansion), merry (carry), message (marriage), mind (kind), miss (mouse), model (middle), monster (monitor), moon (dune), moral (coral), motion (emotion), move (movie), must (dust), mystery (history), neck (check), nerve (curve), nest (arrest), net (nut), news (choose), next (text), noble (mobile), number (lumber), ocean (open), offer (author), often (awful), oil (foil), okay (obey), old (gold), olive (glove), only (lonely), orange (fringe), orphan (organ), other (mother), over (odor), own (bone), owner (donor), paddle (panel), pair (pet), palm (mom), paper (pepper), parrot (merit), pass (path), patch (path), pave (page), payment (patient), pear (pet), peasant (parent), phone (bone), phrase (frame), piece (peace), pill (hill), pink (link), pitch (pig), place (plate), play (clay), plug (pluck), poet (poem), pole (polar), pool (jewel), post (host), pottery (lottery), power (powder), present (prevent), pride (price), prize (praise), protect (project), pull (push), pulse (police), punch (lunch), purpose (purchase), purse (nurse), put (foot), quick (quiz), quit (quiz), quote (coyote), rabbit (habit), race (base), rain (crane), raise (gaze), ramp (camp), range (arrange), rare (there), rather (brother), ready (already), real (rely), reason (region), reduce (produce), relief (release), reward (record), rice (ice), rich (rib), ride (guide), ridge (bridge), right (bright), ring (rib), riot (diet), risk (brisk), rival (rifle), road (erode), roast (host), robot (robust), roof (proof), room (broom), route (fruit), royal (loyal), rude (food), rug (rough), rule (jewel), sad (add), sail (rail), salt (assault), same (name), sand (hand), save (safe), say (day), scare (sketch), scene (siege), school (scale), sea (fee), seat (meat), seed (need), seek (siege), sense (fence), settle (metal), shallow (shadow), share (chef), shed (chef), shell (chef), shift (gift), ship (shop), shiver (river), shock (knock), side (guide), sight (height), silk (milk), silly (city), simple (sample), sing (sting), skate (scout), ski (scheme), skill (scale), skin (scan), skirt (scout), skull (circle), slab (lab), slide (slice), slight (slice), slim (slam), smile (small), snack (snap), sock (knock), solar (polar), solid (salad), song (sauce), soon (dune), sort (short), soul (sell), sound (round), soup (loop), source (sauce), spawn (spin), speak (speed), special (spatial), spell (spoil), spice (slice), spike (spy), spoon (spin), spot (slot), start (smart), state (estate), stay (stage), steak (snake), step (stem), stick (stock), still (steel), stool (steel), stove (stone), stuff (staff), style (steel), subject (object), such (much), suit (shoot), summer (suffer), sunny (funny), surface (service), surge (merge), swap (swamp), swear (aware), swim (switch), swing (sting), sword (board), table (able), tail (tape), talk (hawk), tank (thank), task (ask), taste (waste), team (teach), term (firm), test (arrest), that (chat), they (day), thumb (theme), tide (guide), tip (tape), tissue (issue), title (total), toast (host), tomorrow (tomato), top (shop), toss (sauce), toward (board), track (rack), tragic (traffic), train (crane), trap (trash), tray (trade), treat (street), trend (friend), tribe (trial), trick (trim), trip (trim), trust (tourist), try (cry), tumble (humble), turtle (total), type (pipe), ugly (agree), unable (enable), under (thunder), upper (occur), urge (edge), valley (rally), vendor (render), venue (menu), very (carry), vocal (local), voice (choice), void (avoid), wage (page), walk (hawk), wall (ball), warm (swarm), way (day), wear (aware), weasel (diesel), west (arrest), wet (pet), whale (rail), wheat (meat), where (aware), wide (guide), wild (child), wing (thing), wink (link), winner (winter), wire (buyer), wise (size), wish (fish), witness (fitness), wonder (thunder), wood (hood), wool (wolf), worry (hurry), worth (birth), wrap (rack), wreck (check), wrestle (rebel), wrist (list), write (bright), yard (guard), year (near), young (tongue), youth (huge), zone (ozone).

## Design finished

2026-12-27: analyze reported nothing above LOW.
