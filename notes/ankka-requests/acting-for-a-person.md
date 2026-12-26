# Asked of ankka: a service acts for a person, on that person's leave

A description to design from in ankka. It says what is needed and why, and leaves how to ankka's
own design. Read against ankka `v0.22.0`, on 2026-12-24. ankka `0.23.0` answers it, and spec 001
of this repository, `specs/001-meeting-in-text/`, is planned against that release. The rest of
this page is the request as it was made.

## The gap

A service sometimes does a thing for one person and must be able to do no more than that person
can. The smith is such a service: a person in a meeting asks it about the installation's running
systems, and it reads the control plane and other services' routes as that person. It must hold no
permission of its own that reaches further.

At `0.22.0` a service has two ways to do this, and neither is right.

- **Forward the person's token.** A service client sends `Authorization` as given
  (`build/calling-services.md`), so a service that was handed a person's access token can present
  it. The token lives 5 minutes (`platform/identity.md`), and a meeting lasts an hour. The person
  is not making a request to the smith each time it reads; they are speaking in a meeting.
- **Sign the person in to the service and keep their refresh token**, as the console does
  (`platform/console.md`). The service then holds the person's whole sign-in: every organization
  they belong to, reads and writes, for as long as the refresh token lives. Nothing in the token
  says a service is using it, so the control plane's history names the person for what the service
  did.

`POST /oauth/token` takes `client_credentials` only, for machines, and no route exchanges one
token for another (`reference/control-plane-api.md`). The documentation describes no claim that
names an actor.

## What is asked

A **leave**: a person's recorded permission for one named service to act as them, for one stated
purpose, for a bounded time. And a **token under that leave**, which the service obtains without
the person each time, and which says both who the person is and which service is acting.

### Giving leave

- A person who is signed in to the installation gives leave to a named service. They are shown
  which service, what it may do (read only, or read and change), for what (a reference the service
  supplies, such as a meeting), and until when.
- The service starts the giving and learns its outcome. It must work for a person at a browser and
  for a person who has only the service's link and a short code, as the device grant does for the
  CLI.
- A leave is narrower than the person in three ways the service asks for and the person sees:
  **what** (read only is the one the smith needs first), **where** (all the person's organizations,
  or named ones), and **how long** (an upper bound the installation sets; the smith would ask for
  a few hours).
- Giving leave changes nothing else about the person. It claims no invitation and creates no
  membership.

### Using it

- The service exchanges the leave for a short-lived token whenever it needs one, with its own
  workload identity and no secret of the person's. The service never holds the person's own
  refresh token.
- The token carries the person as its subject and the service as its actor. RFC 8693's `act` claim
  is the existing word for this.
- The control plane admits the token wherever it admits the person's own, with the person's
  permissions as they are at that request, and narrowed by the leave: a read-only leave is refused
  on every route that changes anything.
- A service route under `Oidc.authenticate()` admits it as it admits the person's own token.
  `principal` is the person. The acting service is readable beside it, so a route's author can
  tell a person from a service acting for one, and refuse the second.
- A route that a person's token opens is opened by a token under their leave, with no grant to the
  acting service. Today a route in another project is reached by `Callers.granted`, a grant to the
  service (`platform/cross-project-access.md`); a service that acts for people must not need one
  wider than the person it acts for. The documentation does not say what a route under
  `Authenticate` answers to another project's service presenting a person's token.

### Ending it

- The service ends a leave when its purpose is over. The smith ends it when the person's last seat
  leaves the meeting. Tokens already issued under it stop being admitted within the token's own
  short life.
- The person ends any leave they have given, and can list them.
- A leave ends by itself at its bound.
- Removing a person from an organization takes effect on the next request, as it does for their
  own token.

### The record

- Wherever the platform records who did something, a thing done under a leave records the person
  and the acting service, and the leave's reference. `actor` in a service's history has `subject`,
  `display` and `administrative` today (`operate/status-and-history.md`).
- Reads under a leave are countable by leave: the smith's own record of what it read for a
  question (its basis) is checked against the installation's. Whether the control plane keeps any
  record of reads is not documented.

### Declaring it

- A service says in its descriptor that it acts for people, and the installation makes whatever
  the identity provider needs. Nobody creates a client in the realm by hand.
- An installation's operator can refuse the capability for the whole installation, and an
  organization's owner for their organization.

### On a laptop and in tests

- `ankka local` gives a person, a leave and a token under it without an identity provider that a
  developer sets up, or with the companion Keycloak `build/local-projects.md` already describes.
- The test kit can be a person who has given leave. `testKit.asCaller` fakes a workload; the
  documentation has no helper for a signed-in person.

## What the smith does with it

1. A person starts a claim in a meeting. The smith asks for a read-only leave, with the meeting as
   its reference, for the length the installation allows.
2. The person gives it, signed in. The smith shows them a claim code; said from their seat, it
   makes the seat theirs.
3. For each question that person asks, the smith takes a token under the leave and reads as them.
4. When their last seat leaves, or the meeting ends, the smith ends the leave.

## How this would be shown to work

- A service with a read-only leave from a person lists the projects that person may read, and is
  refused a project they may not.
- The same token is refused on a route that changes something, with a refusal that says the leave
  is read only.
- After the service ends the leave, a new exchange is refused, and an issued token is refused once
  its life is over.
- After the person is removed from an organization, the next read of it under the leave is
  refused.
- A service route sees the person as `principal` and the acting service beside it.
- A service with no leave from a person cannot obtain a token for them, whatever it presents.
- A service in one project, acting for a person, reads a route in another project that the
  person's own token opens, with no grant to the service.

## Left out of this request

- Changing anything under a leave. The smith will need it for the feature that has ankka-forge
  build a system; the design should leave room for it and need not deliver it.
- A leave given to something that is not an ankka service.
- Any change to what a person's own token may do.

## Asked alongside, each smaller, none of them what spec 001 waits on

These are the other entries of `notes/ankka-requests.md`, with what reading `0.22.0` found. ankka
may take them in the same release or leave them; this repository has a way to go on without each.

| Asked | Found at `0.22.0` | Without it, the smith |
|---|---|---|
| A route says it only reads | No mark. A route's description carries `summary` and tags (`build/openapi.md`), served at `/_ankka/openapi.json` when the service opts in | reads only `GET` routes whose description carries a tag the smith defines |
| A route says it answers for its caller | No mark | uses a second tag, and gives such an answer to the asker alone |
| Whether a person may make a reading, without making it | No such route. `GET /organizations/{organizationId}/members` exists; a route's description records its admission as open, a bearer token, or `x-ankka-admission: not-open` | reads the members of the project's organization as the asker; where it cannot tell, gives the answer to the asker alone |
| When a service's status began | Status has no time; history times each change, not each transition | says when the service was last changed, and never "running since" |
| Roles project by project | A person's role is per organization: every member reads every project in it (`concepts/tenancy-and-access.md`) | treats "may read the project" as membership of its organization |
