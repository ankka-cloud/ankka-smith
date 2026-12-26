# Contract: what the smith reads of the installation, and how it asks

The `Readings` port. `LeaveReadings` is the only implementation the service runs with; every call
goes through `leaves.acting(leave)` of ankka `0.23.0`, where `leave` is the one the person gave
for this meeting. The smith sends nothing to the installation any other way, except to ask for,
read the outcome of, and end a leave, which it does as itself.

## Leaves

| When | Call |
|---|---|
| a claim starts | `leaves.ask(LeaveTerms(reference = "meeting <id>"))`, lasting the installation's bound |
| the claim is read | `leaves.outcome(code)`; `Given(leave, person, bound)` is taken only when `person.subject` is the claim's subject; another's is ended at once |
| a person is no longer present; the meeting ends | `leaves.end(leave)`, by `LeaveEnder`, until it succeeds |

A `LeaveRefused` on any reading ends the question's reading as that person: the smith says it can
read nothing as them, and why, in the installation's words.

## Readings, each under the asker's leave

| Tool | Reads | Kept in the basis as |
|---|---|---|
| `projects` | `GET /projects` | `platform`, that path |
| `services_of(project)` | `GET /services/{projectId}` | `platform` |
| `service(project, name)` | `GET /services/{projectId}/{name}`: `lifecycle`, `since`, `readyInstances`, `desiredInstances`, `paused`, `suspended` | `platform` |
| `operations_of(project, service)` | `GET /_ankka/openapi.json` of that service | `operation`, `description` |
| `read(project, service, operation, parameters)` | the route of that operation | `operation`, its method and path template |

Never read: a service's `/logs`, `/descriptor`, `/topology` and `/history`; `GET /auth/whoami`;
anything of an organization but its projects.

`read` sends only an operation that the description lists and that is a `GET` or carries
`x-ankka-reads: true`. Anything else is refused by the tool, kept in the basis as `refused`, and
not sent.

What a reading returns goes to the model as a tool result, marked as content read from a system,
cut at 16 KiB with a note that it was cut. It is kept nowhere else, but for the ids of the projects
that `GET /projects` lists: they are kept with the reading, to be asked about, and no route gives them.

## Askings

Made when an answer is ready, of every person present other than the asker, for every reading in
the basis, the refused and the failed among them: an answer names what could not be read. They are
made in turn, within a quarter of the limit of an answer and at most 10 seconds: ankka lets a
workflow use a leave only on its step's own thread. One that has not come back by then is
`CannotSay`.

| The reading | The asking | `mayRead` |
|---|---|---|
| `platform`, of a project | `GET /projects/{projectId}/readers/{subject}`, under the asker's leave | its `mayRead` |
| `platform`, `GET /projects` | for each project listed, `GET /projects/{projectId}/readers/{subject}`, under the asker's leave, until one is not `Yes` | an asking for each, with its `mayRead`; `CannotSay` where it was not answered or lists none |
| `operation`, a `GET` without `x-ankka-answers-for-caller` | `HEAD` on the same path and query, under that person's own leave | `Yes` on `2xx`; `No` on `401`, `403`, `404`; `CannotSay` on anything else, or when their leave is refused |
| `operation`, the `description` | `HEAD /_ankka/openapi.json`, under that person's own leave | as above |
| `operation`, another method, or one that answers for its caller | none | `CannotSay` |

An answer is given to the meeting when no seat is unidentified, every asking is `Yes`, and no
answer given to the asker alone was in the question's context. Otherwise it is given to the asker
alone.

## The stand-in, in tests only

`StandInInstallation` implements `Readings` from what a scenario's Given says: persons, projects,
who may read which, and services played by `ScriptedService`. It refuses as the control plane
does: `404` for a project its person may not read. It is not on the service's class path outside
tests.
