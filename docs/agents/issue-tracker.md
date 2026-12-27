# Issue Tracker: GitHub

Tickets and specs for this repo live as GitHub issues. Use the `gh` CLI for all operations; it infers the repo from the clone.

## Project Conventions

- An issue is a ticket or a spec ([CONTRIBUTING.md](../../CONTRIBUTING.md#tickets-and-specs)). One an agent writes gets `needs-triage`; only the maintainer applies `ready-for-agent`, on GitHub or by running `gh issue edit` with `!` in the prompt, and agents only pick up issues that have it. A hook blocks an agent from applying it, even when asked to.
- Tickets and specs use the sections of the Ticket form (`.github/ISSUE_TEMPLATE/ticket.yml`). A ticket of a spec is a sub-issue whose problem says "Part of #N", blocked through native dependencies (below).
- A bug an agent writes is a ticket with the `bug` label; the Bug form is for players.
- Say "no behavior change" for a refactor, never "no app code changes": previews live next to the screens, in app sources.
- Each [ROADMAP.md](../../ROADMAP.md) phase is a milestone: add the phase's issues to it (`--milestone "2. Card Text Translation"`).
- The labels of an issue and what each means are in [CONTRIBUTING.md](../../CONTRIBUTING.md#tickets-and-specs).
- `ready-to-merge` goes on a PR that only waits for its merge: CI green and [our reviews](review.md) with nothing left. Unlike `ready-for-agent`, agents apply it: the session that runs `/implement` adds it when it marks the PR ready, and takes it off when a new commit goes in, until CI passed on it and it had the look `review.md` asks for, if any. In a stack it speaks for that PR alone, and merging a PR also merges those below it. PRs that don't go through our reviews, such as Dependabot's and the release PR, don't get it.

## Architecture before the Tickets

Before a spec is split into tickets, whoever writes it settles its architecture:

1. Run the [`spec-architecture`](../../.claude/agents/spec-architecture.md) agent with the spec's number, or the draft's text. It is read-only and says who owns the state, which modules change, what later work needs and what to refactor first.
2. Check its evidence, then show the maintainer the result with its open questions. Publish nothing before they agree.
3. Put the part written for it in the spec's Notes, and the questions still open in its Open questions.
4. What has to be refactored first becomes the spec's first ticket, and blocks the tickets that need it. #309 is an example of such a ticket, found too late: half of its spec was already built.

A spec that adds no state and no modules skips this, and its Notes say so. `/improve-codebase-architecture` is another thing: it runs between specs, on what was built.

## Operations

- **Create an issue**: `gh issue create --title "..." --body "..."`. Use a heredoc for multi-line bodies.
- **Read an issue**: `gh issue view <number> --json number,title,body,labels,comments`. Issues and PRs share their numbers, so a bare `#42` may be a PR: `gh pr view 42`.
- **List issues**: `gh issue list --state open --json number,title,body,labels,comments --jq '[.[] | {number, title, body, labels: [.labels[].name], comments: [.comments[].body]}]'` with `--label` and `--state` filters.
- **Make an issue a sub-issue of a parent**: `gh issue create --parent <parent> ...`, or `gh issue edit <parent> --add-sub-issue <child>` afterwards.
- **Blocking**: GitHub's native issue dependencies. `gh api --method POST repos/<owner>/<repo>/issues/<child>/dependencies/blocked_by -F issue_id=<blocker-db-id>`, where `<blocker-db-id>` is `gh api repos/<owner>/<repo>/issues/<n> --jq .id` (not the `#number`). A ticket is unblocked when every blocker is closed.
- **Comment on an issue**: `gh issue comment <number> --body "..."`.
- **Apply / remove labels**: `gh issue edit <number> --add-label "..."` / `--remove-label "..."`.
- **Close**: `gh issue close <number> --comment "..."`.
