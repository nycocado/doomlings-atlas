# 15. Scanner Photos Sent by Players

- Status: proposed
- Date: 2026-12-25

## Context

The card scanner will be released before anyone measures it on real cards ([#300](https://github.com/nycocado/doomlings-atlas/issues/300)), because the maintainer can only take real photos at game sessions. Someone has to tell whether it works, and a report without the photo rarely shows why it failed. [ADR 0002](0002-offline-without-backend.md) rules out a backend and any personal data leaving the device, and [ADR 0012](0012-update-check-from-github-releases.md) asks for a new ADR for any other network access.

## Decision

- **Only players who accept it send anything.** It is off until then, the app works the same without it, and it can be turned off at any time. Once accepted, it sends by itself, with no question at each photo.
- **The player picks what goes,** in the same question, with nothing picked beforehand: the whole photo, which the text says helps the most; only the card, cut out and straightened; or only the result, without a photo. All three carry what the scanner answered, the card the player picked and the app's version.
- **It is used only to find out what the scanner gets wrong and to train it, in this open source project.** It is never published, sold, handed to others or used for anything else, and never enters the repository. The question says so in plain words, in every app language.
- **It goes to a Supabase project that holds nothing else.** There is no account, and the app can only add to it, never read from it.
- **A photo is deleted 6 months after it was sent,** along with any copy taken out for analysis or training. The result stays, without the photo.
- Everything else stays as ADR 0002 says: recognition runs on the device, no accounts, and card data and images embedded.

## Alternatives Considered

- **Reports through the Bug form only:** nothing to build or keep. Rejected: few players would write one, and it rarely shows why a card wasn't found.
- **An e-mail from the player's own app:** no backend. Rejected: it asks for work at each photo and shows the maintainer the player's address.
- **A GitHub issue with the photo:** no backend. Rejected: the photo would be public, and the player needs an account.
- **A server of our own:** full control. Rejected: more to build, secure and keep running than a hosted service.

## Consequences

- The project handles personal data for the first time: a photo can show people, children included, and each sending shows the device's IP address to Supabase. It needs a privacy notice, and a way for a player to have what they sent deleted, before the release that includes it.
- Whoever accepts must also know that Supabase stores the data for us, and that a model trained with the photos ships in the app, though the photos never do.
- The key that lets the app send is inside the app, so anyone can send anything: what is accepted has a size limit, and nothing is trusted before someone looks at it.
- The free plan stores 1 GB, takes files of up to 50 MB and pauses a project after a week of low activity ([limits](https://supabase.com/pricing), [pausing](https://supabase.com/docs/guides/platform/free-project-pausing)). Photos are shrunk before sending, and a failed sending never disturbs the player.
- No new permission: the update check already has `INTERNET`.
- These are the first real photos in any number, so they can also measure the scanner ([ADR 0014](0014-synthetic-training-data-from-blender.md)).
