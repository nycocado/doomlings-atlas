---
name: implement
description: Build a ticket or spec of this repo, from its GitHub issue to a reviewed PR. Use when the maintainer asks, by name or in plain words, to implement, build, fix or continue an issue ("implementa o #321", "faz o próximo ticket"), or to see the plan for one.
---

# Implement

You are the **orchestrator**: subagents build and review; you hand out the work, judge what comes back and keep the maintainer posted, with a short message when something starts, ends or needs them. If a session gave you this ticket as its implementer, this skill isn't for you: follow [your own file][implementer].

## 1. Read and Plan

Read the ticket with its comments, its spec and what blocks it (`gh issue view <N> --json blockedBy,parent`). Then:

- **No `ready-for-agent` label:** stop and tell the maintainer.
- **An open question,** listed under Open questions or found by you: ask it, as [AGENTS.md][asking] says, and keep out of the brief only what depends on it. If all of the ticket does, stop until it is answered.
- **A blocker still open:** if it has a PR, this ticket stacks on it ([Several Tickets](#several-tickets)). If not, stop and say which ticket comes first.
- **It needs an approved mockup, by step 4 of the Workflow in `AGENTS.md`, and its Approved mockup is missing or empty:** [make the mockup](#a-mockup-first) before anything that depends on it.
- **The ticket already has a PR:** continue that PR from the step it is in.

Choose who builds it:

| The ticket                                                                          | Built by                                                  |
| ----------------------------------------------------------------------------------- | --------------------------------------------------------- |
| Changes UI: adds a screen or component, or changes how one looks or moves           | The `implementer`, with `effort: "high"`                  |
| Anything else, including one that only shows, hides or disables UI as already drawn | The `implementer`, as its file sets it                    |
| Changes text only, as [review.md][review] defines it                                | You, in a worktree, by "Build" of [its file][implementer] |

Tell the maintainer the plan: the ticket, who builds it (model, effort, worktree), the branch it starts from and the reviews it will get. For a dry run, or when they only asked for the plan, stop here. Otherwise go on without waiting for an answer.

### A Mockup First

1. Start an Opus subagent, at high effort and in a worktree, to draw it with the `prototype` skill (its `UI.md`), up to the page's private artifact.
2. Give the maintainer the page's link and ask for approval. What they want changed goes back to the same subagent. Wait for their answer: it is the only thing that lets the UI be built.
3. Have the subagent leave only the approved version in the artifact (step 5 of `UI.md`). Then put the link and the date of approval under Approved mockup in the ticket with `gh issue edit`, keeping the rest of the body as it is. Nothing is pushed.

What doesn't depend on the mockup, such as logic in `shared`, can be handed over meanwhile.

## 2. Hand Over the Ticket

Start one [`implementer`][implementer] per ticket. How it works and what it reports is in its file; the brief has only what is of this ticket, and points to things instead of retelling them:

- the ticket and spec numbers, to read first;
- the branch to start from, after a fetch: `origin/main`, or the branch of the ticket below it, which is then the PR's base;
- for UI, the link of the approved mockup, or its files, if it doesn't have the artifact tools;
- what the PR closes: the ticket, and the spec too if this is its last open ticket;
- what the maintainer told you that the ticket doesn't say.

This step is done when the draft PR is on GitHub with the commit it reported and the checks passed.

A step its report leaves for another agent is yours to start: send what that agent finds back to the implementer.

If the subagent gets stuck, help it with what you know. Fable, at medium effort, is only for what Opus tried and couldn't solve: tell the maintainer first, then give it the same branch and what was tried.

## 3. Review

[docs/agents/review.md][review] says which reviews the PR gets, on which model, what is looked at again and when it ends. Start them at the same time, a new agent for each: `bug-review` with the PR number and your questions about it, the risks you saw in the ticket, the report or the diff; and `ticket-review` with the PR number. For Sonnet, pass `model: "sonnet"`.

Send all the findings in one message to the same implementer, with SendMessage: it still has the context. It fixes each one, in new commits, or explains why it isn't a problem. If it can't be reached anymore, start another as in step 2, on the PR's branch, with the PR and the findings. A finding that needs a decision about behavior goes to the maintainer.

Then comes the [screen check][screens], if review.md asks for one: a new `screen-check` with the PR, what to compare it with, the list of what only the emulator shows, and the before and after to make, or only that page. What it found wrong goes to the implementer as the findings did.

Then give these fixes the look review.md asks for, from new agents or by reading them yourself. This step is done when every finding and difference is fixed or has a reason not to be, and no commit is left without the look review.md asks for.

## 4. Finish

1. Fill in the PR's Review section, complete Decisions with yours, add to How It Was Tested what `screen-check` saw on the emulator, and point the links in Screens to the last commit.
2. Wait for CI with `gh pr checks <PR> --watch`. The waiting is yours, for CI and any other long run, with one command in the background: an implementer waits only for its own Gradle command. A failure goes back to the implementer, and its fix through step 3.
3. Mark the PR ready with `gh pr ready <PR>`, and add the label `ready-to-merge` ([its rule](../../../docs/agents/issue-tracker.md#project-conventions)).
4. If the PR has a before and after, have the agent that made it bring it to the last commit (`compare` again, and look at what is new).
5. Report to the maintainer, opening with what was decided without asking. Then the PR, the link of its before and after, what changes for the player, what the review found, and what only they can check. When that is more than fits in the chat, make it a report with the `pages` skill.

The merge is the maintainer's. Until then the worktree stays: what they ask for goes to the same implementer, and through steps 3 and 4 again, with the look review.md gives it and `ready-to-merge` off meanwhile.

## Several Tickets

For a spec, take its open tickets in the order their blockers allow. Each has its own implementer, PR and reviews.

- **Tickets that build on each other** are a stack of PRs, which only you link, with `gh stack link <bottom PR> <next PR>...`. Start the next one when the reviews of the one below have ended. If the one below changes later, the implementer above merges that branch into its own. Tell the implementers to leave that push to you: push from the bottom to the top, some 20 seconds apart, and check that CI started on each: pushed seconds apart, GitHub starts none. Each PR gets `ready-to-merge` as soon as it is ready itself, without waiting for those below: `gh stack merge` merges the whole stack at once, all or nothing.
- **Independent tickets** may run at the same time, three at most, and only one at a time on the emulator of `verify-ui`.

[asking]: ../../../AGENTS.md#working-with-the-maintainer
[implementer]: ../../agents/implementer.md
[review]: ../../../docs/agents/review.md
[screens]: ../../../docs/agents/review.md#the-screen-check
