# What the smith asks of ankka

The smith uses the platform as any service does, and what the platform lacks is asked here, not
worked around. Each entry says what is asked, which feature needs it, and what this repository
does until it is answered. ankka `0.23.0` is the release read, on 2026-12-25. It answers the
first five entries below: a leave and its tokens, the marks `x-ankka-reads` and
`x-ankka-answers-for-caller`, `GET /projects/{projectId}/readers/{subject}` and `HEAD` on a `GET`
route, a person's token admitted across projects with no grant, and a status's `since`. The
request they were designed from is `ankka-requests/acting-for-a-person.md`. Each entry is kept as
it was asked.

## Asked

### Reading as a person, on that person's leave
The smith reads as the asker and holds no permission of its own (spec 001, FR-013). That needs a
token for a person that names the smith as the one acting, limited to one meeting and a few
minutes, given when the person claims a seat and ended when they leave. The installation's
identity provider can exchange tokens this way; whether an ankka installation is set up to, and
whether the control plane and a route's bearer-token rule accept such a token, is not known.
**Needed by**: spec 001. **Found**: ankka `0.22.0` has no such token. **Meanwhile**: nothing is
built; the plan of spec 001 is written once ankka releases it.

### A route that says it only reads
The smith uses only operations a service describes as reading operations (FR-012). ankka derives a
description of every route; nothing in it says that asking changes nothing. **Asked**: a mark the
route's author sets, carried in the description. **Meanwhile**: an operation the smith cannot
tell about is treated as not a reading operation, so it answers from fewer of them.

### A route that says it answers for its caller
An answer that depends on who reads it must go to the asker alone (FR-021). **Asked**: the same
kind of mark. **Meanwhile**: as above, an unmarked route is not used.

### Whether a person may make a reading, without making it
Before an answer is given to the meeting, the smith must know that every person present may make
every reading in its basis (FR-018). **Asked**: a way to ask the installation, as a person, whether
a route or a project is open to them, that returns nothing the route holds. **Meanwhile**: the
plan decides between making each reading again as each person present, and giving the answer to
the asker alone whenever it cannot tell.

### A person's reach across projects
A project opens a route to another project's service by a grant to that service. The smith must
not be reached by a grant of its own wider than the person it reads for. **Asked**: that a route
open to a person's token is reachable by the smith presenting that person's token, with no grant
to the smith. **Needed by**: spec 001, for a service in another project than the smith's.

### Changing something for a person, on that person's leave
A leave only reads, and the smith confirms a proposal at an ankka-forge instance for the person who
said yes. **Asked**: a leave that allows changes at services it names, on routes whose authors admit
it. The request to design from is `ankka-requests/changing-for-a-person.md`. **Needed by**: the
feature that drives ankka-forge. **Meanwhile**: that feature is not designed.

### Making an organization, a project and their secrets on a person's authority
Starting an ankka-forge instance needs an organization, a project, a deploy token and project
secrets, made as a person present who may make them. **Needed by**: the feature that drives
ankka-forge, not spec 001. **Meanwhile**: not designed.

### A control plane a test can script
On one machine nothing answers a control plane read under a leave: the desk refuses it, and the
test kit answers for a person's leave and not for the control plane. The smith's scenarios
therefore run against a stand-in of its own (spec 001, research R-14). **Asked**: a test kit, and
a desk, that answer the control plane's read routes from what a test or `local.json` says: its
organizations, projects, members and services. **Meanwhile**: the stand-in, and a scene played on
an installation.

### Askings side by side in a workflow's step
Who may hear an answer is asked of every person present for every reading in its basis. A step's
clients answer only on the step's own thread, so the askings are made one after another, and a
meeting with many people in it waits for the sum of them. **Asked**: a way for a step to make
several calls at once, as a step's clients or as a helper that carries the step's mark. **Needed
by**: a meeting of many people. **Meanwhile**: in turn, for at most 10 seconds; what was not asked
by then keeps the answer with its asker.
