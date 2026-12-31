# The smith, an ankka service

Scala `3.9.0` on JDK 21, sbt, ankka `0.23.0`. `src/main/scala/smith/` holds `domain/` (the rules,
with no ankka import), `application/` (entities, views, workflows, agents) and `api/` (what a
signed-in person calls, and what a venue calls). The contracts are in
`../specs/001-meeting-in-text/contracts/`.

## Test it

```bash
sbt test        # every scenario of ../features against the whole service; needs Docker and uv
```

## Run it on one machine

Needs Docker with Compose v2 and the `ankka` command line at `0.23.0` or later: earlier ones start
no desk, so nobody can be signed in and no leave can be given.

```bash
(cd service && sbt Docker/publishLocal)
(cd local && ankka local up)
```

`local/` is the project `ankka local up` reads. `local/local.json` names three people, "carol",
"dev" and "eve", and the values this machine gives the service. Put a model key in place of
`replace-on-your-machine` to be answered, and do not commit it.

A question about what is running is not answered there: one machine has no control plane, and the
desk refuses the reading.

## Deploy it

`service.json` is the descriptor. Before applying it:

- make the project secret `smith` with the entries `venue-key` and `anthropic-api-key`;
- write the installation's own issuer, its keys' address and its audience in the four
  `ANKKA_AUTH_…` variables. The smith admits only people that issuer signed in;
- where the installation's certificates come from an authority of its own, add
  `ANKKA_AUTH_INSTALLATION_CA` with the path of that authority's certificate in the container:
  `/var/run/secrets/ankka/service/ca.crt` for the platform's.

It asks for a `medium` instance. On a `small` one, of 512Mi, it uses nearly all its memory at rest.

The installation must admit acting for people.

## Settings

| Variable | Default | Meaning |
|---|---|---|
| `SMITH_NAME` | `smith` | the name that addresses it |
| `SMITH_ANSWER_LIMIT` | `60s` | the limit of an answer |
| `SMITH_ASK_LIMIT` | `5m` | how long a question the smith asked stays open |
| `SMITH_MODEL` | `claude-sonnet-5-6` | the model that answers |
| `SMITH_VENUE_KEY` | none, required | what admits a venue |
| `SMITH_SPEECH_VENUES` | none | the speech venues it may be invited to, comma-separated |
| `SMITH_EDGE_LIMIT` | `5m` | how long a meeting in speech waits for an edge before it ends |
| `SMITH_EDGE_HOLD` | `6s` | how long an edge has the seat without renewing it, `3s` at the least |
| `SMITH_READING_AFTER` | `2500ms` | how long an answer takes before the smith says that it is reading |
| `SMITH_HEARD_AS` | none | other spellings its name is heard in, comma-separated |
| `ANTHROPIC_API_KEY` | none, required | the model provider's key |
