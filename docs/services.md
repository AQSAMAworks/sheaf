# The services behind Sheaf

Sheaf works without any of these. Each is switched on by a line in `services.properties`; while the line is empty, its
part of the app is hidden. Nothing in that file is a secret, since all of it ships in the app.

## Feedback: Convex

`backend/` takes the messages people send from the app and gives back the answers. There is no account: the app makes up
an id and a key for each message, and only the key's hash is stored.

```sh
cd backend
npm ci && npm run check && npm test
npx convex dev           # signs in and makes the project, once
npx convex deploy        # production
```

Sheaf's own is the project `sheaf-feedback-1e90f`, in Ireland. A deployment can't change its region, and the first
`deploy` of a new project goes to the United States unless production was made before it:
`npx convex deployment create <team>:<project>:production --type prod --region aws-eu-west-1 --default`. On a computer
with another Convex account, `npx convex login --force --account sheaf`, and `CONVEX_ACCOUNT=sheaf` before each command.

Then:

1. Put the deployment's **HTTP** address (`https://<name>.convex.site`) in `services.properties` as `feedback.url`.
2. Make a **private** repository, `sheaf-feedback`, with the labels `problem`, `request`, `opinion`, `thanks`, `seen`,
   `planned`, `done` and `declined`. Never a public one: people write private things.
3. Make a fine-grained token for that repository only, with *Issues: read and write*. The one in use ends on
   29 December 2027: after that, messages stay in Convex until it is replaced.
4. Set three variables on the production deployment. Give values in the dashboard, or at a prompt, not on the command line:
   `GITHUB_REPO` (`owner/sheaf-feedback`), `GITHUB_TOKEN`, `GITHUB_WEBHOOK_SECRET` (a long random text).
5. In the repository, *Settings > Webhooks*: address `https://<name>.convex.site/github`, content type
   `application/json`, the same secret, events *Issues* and *Issue comments*.

Each message becomes an issue. A comment that begins with `/reply` is shown in the app; any other comment stays between
you. The labels `seen`, `planned`, `done` and `declined`, and closing the issue, show as the message's state. Without the
GitHub variables the messages still arrive, and are read in Convex's dashboard.

When someone deletes a message, its words, replies and picture go from Convex, and the issue is emptied and closed.
GitHub lets only a person on its site delete an issue, and its edit history can still show the text until then.

## Usage numbers and crashes: PostHog

1. Make a project in PostHog's **EU** cloud. Put its public key (`phc_...`) in `services.properties` as `posthog.key`.
2. In the project's settings, turn on *Discard client IP data*.
3. To turn R8's names back into real ones in crash reports, give the repository a secret `POSTHOG_PERSONAL_API_KEY` (a
   personal key allowed to write error tracking) and a variable `POSTHOG_PROJECT_ID`. `release.yml` uploads the mapping.
4. Under *Error tracking > Configuration > Alerting*, ask for a message on a new issue. Ours opens one in
   `AQSAMAworks/sheaf-crashes`, a private repository with nothing else in it: PostHog's GitHub app wants to read and
   write code, issues and more, so give it that repository only, never `sheaf` or `sheaf-feedback`, where people's
   messages are.

What is sent is in [PRIVACY.md](../PRIVACY.md): change both together. The events are `visit`, `setup`, `experiment` and
`$exception`; `usageEvent` refuses any text that isn't a short plain name, so a note's words can't get in.

On F-Droid's build both are off until the person says yes. Everywhere else they are on, the welcome screen says so with
a switch, and nothing is sent before it is left.

## Google Drive sync

[google-drive.md](google-drive.md). WebDAV and folder sync need nothing.

## Updates

[RELEASING.md](RELEASING.md). They need no service, only this repository to be public.
