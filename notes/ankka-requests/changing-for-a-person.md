# Asked of ankka: a leave that allows named changes

A description to design from in ankka. It says what is needed and why, and leaves how to ankka's own
design. Read against ankka `v0.23.0`, on 2026-12-26. It follows
[acting-for-a-person.md](acting-for-a-person.md), which left this out and asked for room to be
left for it. Its other half is asked of ankka-forge, in
[a-builder-under-a-leave.md](../ankka-forge-requests/a-builder-under-a-leave.md).

## The gap

A person in a meeting says yes to the smith's proposal, and the smith confirms it at an ankka-forge
instance, for that person. The instance's core is a service of the same installation, and confirming
is a `POST`.

At `0.23.0` a leave only reads. `POST /leaves` refuses to ask for anything else, and a token under a
leave opens a `GET` or `HEAD` route, or one its author marked as only reading. Confirming a change is
not only reading, and marking it so would be false.

The way round it is for the person to sign in to a client of the smith's own. That token lives 5
minutes. Kept alive, it is the person's whole sign-in, held by the smith, which the first request was
made to avoid.

## What is asked

A leave that allows **changes at services it names**, given, used, ended and recorded as a read-only
leave is.

### What it allows

- The service that asks names the services the leave may change something at, by project and name. The
  smith would name one: the core of one ankka-forge instance. A leave that allows changes and names
  no service cannot be asked for.
- At a named service it opens what a read-only leave opens, and the routes whose author said that a
  service acting for a person may change something there.
- Everywhere else it opens nothing. A service that also reads for the person holds a second leave, a
  read-only one, for that.
- The control plane is not among the services that can be named. It stays read only under every
  leave.

### What a route's author says

- A mark, beside the two there are for only reading and for refusing acting services: this route may
  be used to change something for a person. Without it, a route that changes something refuses every
  leave, as today. No route that exists is opened by this feature until its author marks it.
- The handler reads what the leave allows beside the acting service, as it reads `allows` now.
- The mark is in the route's description, as the other two are.

### What the person sees

- That this leave allows changes, in words that cannot be taken for a read-only one, with each
  service named, what for and until when. The console and the command line both say it, and so do
  their lists of leaves.
- An installation's operator and an organization's owner can refuse leaves that allow changes and
  still admit read-only ones. Which is the default is ankka's to decide.
- The installation can set a shorter bound for it. The smith would ask for one meeting's length.

### Using and ending it

- Everything else holds as it does for a read-only leave: the token names the person and the acting
  service, is admitted only from the service it names, carries no administrator's standing, and is
  taken with the service's own identity.
- After a leave ends, a service admits a token already taken for up to six minutes. For a change that
  is long. **Asked**: a shorter time for these, by whatever means suits.

### The record

- Wherever a change is recorded, the person, the acting service and the leave's reference are
  recorded, as `0.23.0` does already.
- The person can see that a leave was used to change something, at which service and how often. Read
  counts are kept by the control plane alone, so a change at a service is counted nowhere today.

## Questions the design has to settle

- **Services that have not been upgraded.** A service running `0.23.0` that is sent a token allowing
  changes must refuse it or treat it as read only, and never as more.
- **A service in an organization the person is not a member of.** An instance lives in an organization
  of its own, and a builder there may hold a role in the identity provider and no membership. The
  request needs such a person to be able to give the smith a leave that names that instance. Whether
  an organization's refusal of acting for people still closes it should be said.
- **Roles.** A token under a leave carries none, and is signed without asking the identity provider,
  so roles copied into it would outlive their withdrawal. This request does not ask for them.
  ankka-forge is asked to decide who is a builder by the token's subject.

## What the smith does with it

1. In a meeting where a new system or a change is being discussed, a person who will confirm it gives
   the smith a second leave, which names the one instance. The read-only leave from their claim is
   untouched.
2. The smith puts the proposal to them by name. Their yes, and nothing else, makes the smith take a
   token and confirm at the instance, with a reference to the utterance.
3. While the change runs, the smith follows it under the same leave.
4. When the change has ended, or the meeting has, the smith ends the leave.

The leave does not replace the yes. It bounds what the smith could do if it were wrong about one.

## How this would be shown to work

- A service with a leave that allows changes at one service uses a marked `POST` there, and its
  handler is told the person, the acting service, the reference and that changes are allowed.
- The same token is refused at an unmarked `POST` of that service, at every route of a service the
  leave does not name, and at every route of the control plane that changes anything.
- A token under a read-only leave is refused at the marked `POST`.
- A person shown the request sees that it allows changes, and at which service.
- An organization that refuses such leaves still admits read-only ones.
- After the leave ends, no new token is given, and one already taken is refused within the time the
  design states.
- A service of an older release opens nothing more to the token than a read-only leave would.
- All of it holds in every language a service is written in.

## Left out of this request

- Changing anything on the control plane under a leave. Installing an ankka-forge instance during a
  meeting will need it: an organization, a project, its secrets and a deployment. The design should
  leave room for it.
- A leave for a single act. The smith asks for a yes each time, and a person sent to a browser for
  every yes would stop saying it aloud.
- Any change to a read-only leave, or to what a person's own token may do.
