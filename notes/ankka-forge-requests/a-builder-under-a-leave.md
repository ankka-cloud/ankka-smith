# Asked of ankka-forge: admit a builder's leave

A description to design from in ankka-forge. It says what is needed and why, and leaves how to
ankka-forge's own design. Read against ankka-forge `v0.2.0` and ankka `v0.23.0`, on 2026-12-26. Its
other half is asked of ankka, in
[changing-for-a-person.md](../ankka-requests/changing-for-a-person.md).

## The gap

`v0.2.0` admits an actor that carries a builder's own token: issued by the identity provider to the
actor's client, with the builder role in it. The smith has no such token. What a person gives the
smith is a **leave** (ankka's `docs/build/acting-for-a-person.md`), and a token under it differs in
each thing the core checks:

| The core checks | A token under a leave has |
|---|---|
| signed by the identity provider, `iss` its issuer | signed by the control plane, `iss` the platform's; the person's own issuer is in `ankka_leave.issuer` |
| `aud` holds the core's client | `aud` is `ankka` |
| `azp` is a listed actor | no `azp`; `act.sub` is `service:<project>/<service>` |
| `realm_access.roles` holds the builder role | no roles at all |

`sub` is the person's subject in both.

To have the token the core takes, the smith would keep a person's sign-in for as long as a change
runs, up to 45 minutes. The smith has decided not to: it would hold everything that person may do.

## What is asked

The core admits a token under a leave on `/api`, beside the two ways it admits now, which stay as they
are.

### Admitting it

- The leave was given by a person who signed in with the instance's issuer.
- The acting service is listed by the operator, as actors are. A service is named by its project and
  name, which is not the form of a client id, so the list has to hold both without mistaking one for
  the other.
- The token is admitted only from the service it names. ankka's runtime compares it with the sender's
  certificate when the route authenticates through the platform. The core verifies tokens in its own
  code today, and a check made there alone would admit a token that some other service was sent.
- The smith therefore calls the core as one service calls another, not at its public address: ankka
  refuses these tokens at the gateway.

### Who is a builder

The token does not say, and ankka is not asked to make it say: it signs without asking the identity
provider, so a role copied into it would outlive its withdrawal. The core has to find out by the
person's subject. **Asked**: that it does, and that a withdrawn builder role stops being honoured in
minutes, as `docs/concepts/roles-and-access.md` promises now.

Two ways are visible from here, and the choice is ankka-forge's:

- the core asks the identity provider for the person's roles, which needs a credential that may read
  them, and one more hand step when an instance is installed;
- the instance keeps who its builders are, which moves that decision out of the identity provider.

### What a leave opens

- **A read-only leave** opens what only reads: a proposal, a change, a conversation, a turn, and the
  stream of a change's steps. ankka `0.23.0` gives these leaves already, so this half waits for
  nothing.
- **A leave that allows changes at this instance** also opens confirming and discarding a proposal,
  cancelling a change, starting a conversation and asking in one. It waits for ankka's answer to the
  other half. Each of those routes would carry the mark ankka is asked for.
- Everything else refuses it.

### The record

- `acting.actor` names the acting service, taken from the token and never from the caller's words.
- The reference in the body stays as it is, required to confirm. The leave has a reference of its own,
  the meeting; the one in the body names the utterance.
- The stream still ends when the token that opened it expires, and is followed again with a new one.

## How this would be shown to work

- A listed service with a builder's read-only leave reads a change and follows it to its outcome over
  several tokens, and is refused when it confirms.
- With a leave that allows changes at this instance it confirms, and the change names the person, the
  service and the reference.
- A service that is not listed is refused, and so is a leave from a person who is not a builder.
- A person whose builder role is withdrawn is refused within minutes, under a leave that still stands.
- The same token sent by another service, or through the gateway, is refused.
- An actor with a builder's own token, and a person at the page, are answered as before.

## Left out of this request

- Installing an instance without hand steps. It was asked before and is still open, in
  [sibling-requests.md](../sibling-requests.md).
- The application an instance builds. Its routes ask for the application-user role in a token, so
  the smith cannot read a new application under a leave either. The smith needs that before it can
  answer from a system it had built, and it will be asked for once this is settled, because the
  answer to "who is a builder" probably answers it too.
- Removing the way `v0.2.0` admits an actor.
