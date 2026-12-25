# Reviews

How a PR written by an agent is reviewed. What `/code-review` looks for in this app is in [`REVIEW.md`](../../REVIEW.md); what `ticket-review` answers is in [its agent file](../../.claude/agents/ticket-review.md).

## The Two Reviews

Once the draft PR is open, both run in parallel, by agents that didn't write it:

| Review                                                                   | Looks for                                                                                                             |
| ------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------- |
| `/code-review high <PR>`, built into Claude Code, from Opus              | Bugs and broken rules                                                                                                 |
| The `ticket-review` agent, given the PR number                           | Whether the PR does everything the ticket asks, changes nothing else, and really has what the implementer says it has |

A PR that only changes text gets `ticket-review` alone. Text is documentation, instructions for agents and code comments. Interface strings, card data and translations ship in the app, so they get both reviews.

Run `/usr/bin/git fetch origin` first: `/code-review` reads `REVIEW.md` from the default branch as last fetched, never from the PR's branch.

## A Second Look at the Fixes

Everything committed after the review is reviewed too, including what the maintainer asks for later:

1. Note the last commit reviewed, and add the fixes as new commits on top of it: amending or rebasing would break the range.
2. When the fixes are done, run `/code-review high <last reviewed>..<head>`, on that range only. If those commits only change text, run `ticket-review` alone, with the PR number and the range.
3. It runs once. Something small is fixed and the review ends. Something serious is fixed, that fix gets one more look, and the PR says so.

Serious means a crash, lost or wrong data, a wrong score, a player who can't go on, or an acceptance criterion no longer met.

What the maintainer asks for after the review ended is a new range, with a look of its own.

## The Screen Check

A PR that changes what a screen shows or how it looks also has its screens compared with the approved mockup, by an agent that didn't build them, before the maintainer sees them. A ticket that needed no mockup is compared with something else:

- **A fix that brings a screen back to what was agreed:** the earlier mockup, or `docs/design.md`.
- **A ticket that only shows, hides or disables what is already drawn:** the new state as `docs/design.md` describes it, and the rest of the screen as it is on the PR's base.

The check itself:

- **What it covers:** only what the screens look like, in both themes and at 200% font scale. Bugs, and whether the ticket is done, belong to the two reviews. How to do it: the [`verify-ui`](../../.claude/skills/verify-ui/SKILL.md#compare-the-screens-with-the-mockup) skill.
- **When:** after the findings of the two reviews are fixed, and before the second look. That look then covers the fixes of both at once.
- **What happens to a difference:** it is fixed, or listed in the PR's "Review" section with its reason. The captures of this check stay out of the PR: its "Screens" section links the saved images of the screenshot tests. The same agent captures again only the screens that changed since its check, including by a fix the second look asked for.
- **The before and after:** the same agent then makes the page the maintainer opens to see what the PR changed, with the [`pages`](../../.claude/skills/pages/SKILL.md) skill: each change once, before and after, with the names of the other screens that have it, and every new screen. It accounts for every saved image the PR touched. What looks wrong there is handled as a difference is. A PR that changes saved images without needing this check gets the page too, from any agent that didn't build it. Its link goes in the chat, not in the PR: only the maintainer can open it.

## In the PR's Body

The "Review" section of the [PR template](../../.github/pull_request_template.md) shows the final state only, updated after each look:

- which reviews ran, any extra look included, and the last commit reviewed;
- how many findings there were in total. The fixed ones only count here; one that stays unfixed is named, with its reason;
- each difference from the mockup that stays, with its reason;
- what couldn't be checked, such as what only a device can confirm.
