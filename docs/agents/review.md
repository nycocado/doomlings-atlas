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

## In the PR's Body

The "Review" section of the [PR template](../../.github/pull_request_template.md) shows the final state only, updated after each look:

- which reviews ran, any extra look included, and the last commit reviewed;
- how many findings there were in total. The fixed ones only count here; one that stays unfixed is named, with its reason;
- what couldn't be checked, such as what only a device can confirm.
