# What the smith asks of ankka

The smith uses the platform as any service does, and what the platform lacks is asked here, not
worked around. Each entry says what is asked, which feature needs it, and what this repository
does until it is answered. ankka `0.22.0` is the release read. None of these has been raised with
ankka yet. The first was checked against the platform on 2026-12-24 and is written out to be
designed from in `ankka-requests/acting-for-a-person.md`, which also says what was found for the
others. Spec 001 waits on the first and on no other.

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

### Making an organization, a project and their secrets on a person's authority
Starting an ankka-forge instance needs an organization, a project, a deploy token and project
secrets, made as a person present who may make them. **Needed by**: the feature that drives
ankka-forge, not spec 001. **Meanwhile**: not designed.
