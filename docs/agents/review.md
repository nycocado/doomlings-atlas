# Reviews

How a PR written by an agent is reviewed. What `/code-review` looks for in this app is in [`REVIEW.md`](../../REVIEW.md); what each agent does is in its own file.

## The Two Reviews

Once the draft PR is open, both run in parallel, by agents that didn't write it:

| Agent                                                    | Looks for                                                                                                             | Model                                                              |
| -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------ |
| [`bug-review`](../../.claude/agents/bug-review.md)       | Bugs and broken rules, with `/code-review high`, and the answers to the session's questions about this PR             | Opus; it has Sonnet run `/code-review`                             |
| [`ticket-review`](../../.claude/agents/ticket-review.md) | Whether the PR does everything the ticket asks, changes nothing else, and really has what the implementer says it has | Opus; Sonnet for a PR that only changes text and for a second look |

A PR that only changes text gets `ticket-review` alone. Text is documentation, instructions for agents and code comments. Interface strings, card data and translations ship in the app, so they get both reviews.

`/code-review` reads `REVIEW.md` from the default branch as last fetched, never from the PR's branch.

## After the First Reviews

Note the last commit reviewed: what comes after it is a new range. A merge is never inside a range: use the ranges on each side of it. What each one gets, by the first line that fits:

| What was committed                                                                                                                  | The look it gets                                                                                                                                                       |
| ----------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A small edit the maintainer dictates, which changes no behavior                                                                     | None: it waits for CI alone                                                                                                                                            |
| A merge from the PR's base, for which `git show --remerge-diff --format= <merge>` prints nothing                                    | None                                                                                                                                                                   |
| Any other merge from it: a conflict, or something changed by hand                                                                   | `bug-review` with the merge commit, which reads only what that command prints                                                                                          |
| Anything else the maintainer asks for                                                                                               | The first reviews again, on its range, or `ticket-review` alone if it only changes text. Its fixes start this table anew                                               |
| Fixes made after a second look                                                                                                      | The session reads them. One more look like the last one if that one found something serious, and a look for bugs if they change how data is saved or a release is made |
| Fixes that only change text                                                                                                         | `ticket-review`, with the PR number and the range                                                                                                                      |
| Fixes, when the first reviews found three or more serious or medium problems, or that change how data is saved or a release is made | A second look for bugs                                                                                                                                                 |
| Any other fix                                                                                                                       | The session reads it                                                                                                                                                   |

- **Fixes** are what answers a finding of the reviews, a difference found by the screen check or a CI failure.
- **A second look** is the first one at the fixes, by either agent.
- **A look for bugs** is `bug-review` with the range `<last reviewed>..<head>`.
- **Serious:** a crash, lost or wrong data, a wrong score, a player who can't go on, or an acceptance criterion no longer met.
- **Medium:** something else a player meets that is wrong, such as a control that doesn't answer, a state lost, or text cut off. In tools and workflows, a wrong result or a check that lets something through.
- **The three** are counted in the two reviews: what the screen check finds doesn't count.

## The Screen Check

A PR that changes what a screen shows or how it looks also has its screens compared with the approved mockup, by an agent that didn't build them, before the maintainer sees them. A ticket that needed no mockup is compared with something else:

- **A fix that brings a screen back to what was agreed:** the earlier mockup, or `docs/design.md`.
- **A ticket that only shows, hides or disables what is already drawn:** the new state as `docs/design.md` describes it, and the rest of the screen as it is on the PR's base.

The check itself:

- **Who does it:** the [`screen-check`](../../.claude/agents/screen-check.md) agent, on Opus.
- **What it compares:** what the screens look like, in both themes and at 200% font scale. Bugs, and whether the ticket is done, belong to the two reviews.
- **What only the emulator shows:** the session adds a short list, which may be about behavior too, of what the screenshot tests and Robolectric can't show of this PR: motion, wide windows, keyboard focus, real back gestures, another Android version, TalkBack or a real update. A PR that has such a thing gets the check for that list, even without a change in how a screen looks.
- **When:** right after the findings of the two reviews are fixed, without waiting for other PRs, and before the second look. That look then covers the fixes of both at once.
- **What happens to a difference:** it is fixed, or listed in the PR's "Review" section with its reason. The captures of this check stay out of the PR: its "Screens" section links the saved images of the screenshot tests. The same agent captures again only the screens that changed since its check, including by a fix that came later.
- **The before and after:** the same agent then makes the page the maintainer opens to see what the PR changed, with the [`pages`](../../.claude/skills/pages/SKILL.md) skill: each change once, before and after, with the names of the other screens that have it, and every new screen. It accounts for every saved image the PR touched. What looks wrong there is handled as a difference is. A PR that changes saved images without needing this check gets the page too, from `screen-check` on Sonnet, as it only puts images side by side. Its link goes in the chat, not in the PR: only the maintainer can open it.

## In the PR's Body

The "Review" section of the [PR template](../../.github/pull_request_template.md) shows the final state only, updated after each look:

- which reviews ran, any extra look included, the model `/code-review` really ran on, as `bug-review` reports it, and the last commit reviewed;
- how many findings there were in total. The fixed ones only count here; one that stays unfixed is named, with its reason;
- each difference from the mockup that stays, with its reason;
- what couldn't be checked, such as what only a device can confirm.
