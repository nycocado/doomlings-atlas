# 15. Scanner Photos Sent by Players

- Status: proposed
- Date: 2026-12-25

## Context

The card scanner will be released before anyone measures it on real cards ([#300](https://github.com/nycocado/doomlings-atlas/issues/300)), because the maintainer can only take real photos at game sessions. Someone has to tell whether it works, and a report without the photo rarely shows why it failed. [ADR 0002](0002-offline-without-backend.md) rules out a backend and any personal data leaving the device, and [ADR 0012](0012-update-check-from-github-releases.md) asks for a new ADR for any other network access.

## Decision

- **Only players who accept it send anything.** It is off until then, the app works the same without it, and it can be turned off at any time. Once accepted, it sends by itself, with no question at each photo.
- **The player picks what goes,** in the same question, with nothing picked beforehand: the whole photo, which the text says helps the most; only the card, cut out and straightened; or only the result, without a photo. All three carry what the scanner answered, the card the player picked and the app's version.
- **The photos and results are used only to measure, correct and train the scanner of this open source project.** They are never published, sold, handed to others or used for anything else, and never enter the repository. Only totals, such as how often the scanner is right, may be published. The question says so in plain words, in every app language, and also says which service stores them for us and that a model trained with them is public with the app.
- **It goes to a hosted service, Supabase or Cloudflare, in a project that holds nothing else.** Which one is still open, compared below, and this ADR stays proposed until it is settled. There is no account, and the app can't read from it. Each sending carries a random code, which the device also keeps, so the player can have what they sent deleted without saying who they are.
- **6 months after a sending, its photo and its code are deleted,** along with any copy taken out for analysis or training. The result stays, with nothing that ties it to a player.
- Everything else stays as ADRs 0002 and 0012 say: recognition runs on the device, no accounts, and card data and images embedded.

## Alternatives Considered

- **Reports through the Bug form only:** nothing to build or keep. Rejected: few players would write one, and it rarely shows why a card wasn't found.
- **An e-mail from the player's own app:** no backend. Rejected: it asks for work at each photo and shows the maintainer the player's address.
- **A GitHub issue with the photo:** no backend. Rejected: the photo would be public, and the player needs an account.
- **A server of our own:** full control. Rejected: more to build, secure and keep running than a hosted service.
- **Firebase:** a hosted service too. Rejected: storing photos [needs its pay-as-you-go plan](https://firebase.google.com/docs/storage/faqs-storage-changes-announced-sept-2024), which Supabase doesn't ask for, with less free space than Cloudflare.
- **Supabase, still open:** a database, file storage and a panel ready to use, with less code of ours. Its free plan [never charges](https://supabase.com/docs/guides/platform/cost-control) and stores [1 GB](https://supabase.com/pricing), about 11 photos a day at 500 KB each, kept for 6 months. It [pauses a project](https://supabase.com/docs/guides/platform/free-project-pausing) after a week of low activity, and deleting on time is a routine of ours that has to run even then.
- **Cloudflare (R2 and Workers), still open:** stores [10 GB](https://developers.cloudflare.com/r2/pricing/) for free, about 110 photos a day by the same sum, and [deletes files by age](https://developers.cloudflare.com/r2/buckets/object-lifecycles/) by itself, though the codes still need a routine of ours. We write and maintain the small program that receives what is sent. R2 [needs a subscription](https://developers.cloudflare.com/r2/get-started/) that charges for what goes over the free amount, so that program has to refuse the excess.
- **What doesn't tell them apart:** both can keep the data in the European Union ([Supabase](https://supabase.com/docs/guides/platform/regions), [Cloudflare](https://developers.cloudflare.com/r2/reference/data-location/)).

## Consequences

- The project handles personal data for the first time: a photo can show people, children included, and each sending shows the device's IP address to the service. It needs a privacy notice before the release that includes it.
- The promise covers the photos and results, not what a model learned from them: once it is out with the app, others can take it and use it.
- A player who uninstalls the app loses the codes, and with them the way to have what they sent deleted before the 6 months. The question says so.
- Deleting, on time or on request, can't fail because the service is paused, nor forget the copies on the maintainer's computer: both need a check of their own.
- What lets the app send is inside the app, so anyone can send anything: what is accepted has a limit of size and of photos a day, and nothing is trusted before someone looks at it.
- Photos are shrunk before sending, to fit the free plan, and a failed sending never disturbs the player.
- Once accepted, this amends ADR 0002 (no backend, no personal data leaving the device) and ADR 0012 (the network only for updates).
- No new permission: the update check already has `INTERNET`.
- These are the first real photos in any number, so they can also measure the scanner ([ADR 0014](0014-synthetic-training-data-from-blender.md)).
