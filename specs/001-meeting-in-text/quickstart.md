# Quickstart: prove a meeting held in text

Three parts. The first needs Docker, JDK 21, sbt and `uv`. The third needs an installation at
ankka `0.23.0` that admits acting for people, and two people of it.

## 1. Every scenario, with a scripted model

```bash
just check                       # the features, the glossary and the spec
cd service && sbt test           # every scenario in features/, against the whole service
cd stage && uv run pytest && uv run ruff check
```

Expected: `0 findings`; every scenario of the 9 feature files reported passed and none ignored;
the stage's own tests pass.

What it proves: the smith's rules, with the model, the other services and the installation's
answers stood in for ([research R-14](research.md)). What it does not: that the platform refuses
what the stand-in refuses.

## 2. On one machine, by hand

```bash
(cd service && sbt Docker/publishLocal)
(cd local && ankka local up)                     # starts the service and a desk
```

`ankka` is the command line at `0.23.0`: an older one has no `local leaves`. Write a `people.yaml`,
which git ignores, with a token of `ankka local token --as carol` (it lasts an hour), run from
`local/`:

```yaml
smith: http://localhost:9000
venue-key: local-venue
people:
  carol: {token: "<the token>", leave: local}
```

```bash
uv run --project stage smith-stage invite --as carol        # prints the meeting's id
SMITH_VENUE_KEY=local-venue uv run --project stage smith-stage venue --smith http://localhost:9000 &
uv run --project stage smith-stage sit --meeting <id> --name Carol
```

In another terminal, as the person named `carol` in `local.json`:

```bash
uv run --project stage smith-stage claim --meeting <id> --as carol
(cd local && ankka local leaves give <leave code> --as carol)
```

Type the claim code in Carol's seat. Then ask what a service's reading operation holds.

Expected: the smith says what it is on arrival; the seat is Carol's once the code is typed; the
code is not shown in the record ([meetings-http](contracts/meetings-http.md)). A question about
what is running is answered with "the installation here cannot be read": the desk refuses a
control plane read. That needs a model key in `local/local.json`; with the one committed the model
refuses, and the smith says that something it needs did not work.

The twenty unclaimed seats need no model. From `local/`, which `ankka local` reads:

```bash
uv run --project ../stage smith-stage play ../stage/scenes/unclaimed.yaml --people ../people.yaml
ankka local down --volumes
```

## 3. On an installation

Deploy with the venue key and the model key as project secrets, and `"actsForPeople": true`:

```bash
ankka services apply -f service/service.json
ankka services expose smith
```

With two people, one a member of the project `shop` only and one of `shop` and `payroll`, each
signed in with `ankka login` in a profile of their own, and a `people.yaml` as in
[scene](contracts/scene.md):

```bash
uv run --project stage smith-stage play stage/scenes/installation.yaml --people people.yaml
```

A token in `people.yaml` is used as it is for the whole scene and is not renewed, so it must last
that long: `installation.yaml` takes about 4 minutes, and up to 20 with a slow model, and a token of
an installation lasts 5 minutes unless its issuer says otherwise. Where the installation's
certificates come from an authority of its own, name its certificate in `SSL_CERT_FILE`.

Then `stage/scenes/unclaimed.yaml`, and `stage/scenes/arrivals.yaml` with eleven people of `shop`.

Expected: each report says `passed`. The scenes check:

| Criterion | How |
|---|---|
| SC-001 | 95 of 100 answers about what is running arrive within 10 seconds, from the report's times |
| SC-002, SC-004 | for each person, `ankka leaves reads <leave>` equals the platform readings of their answers' bases and the askings kept beside them |
| SC-003 | no line of the venue's stream names "payroll" after an answer given to the asker alone |
| SC-005 | 20 seats that carry a person's name and no claim are answered with how to claim, and nothing is read |
| SC-009 | `ankka services restart smith` in the middle; the next question is answered within 30 seconds, and the record is whole |

Then, as each person, `ankka leaves list` shows the leave ended by the service when the scene's
meeting ended.

## Break it once

Each of these must turn part 1 red; each is a task in [tasks.md](tasks.md).

- give an answer to the meeting without asking about the people present;
- take a leave given by a person other than the claim's;
- accept a yes that does not name the smith;
- keep the words of a claim code;
- let the model's own account of what it read into the basis.
