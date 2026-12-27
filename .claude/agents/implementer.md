---
name: implementer
description: Builds one ticket of this repo up to a draft PR, and fixes what the reviews of that PR find. Give it the ticket's number, the branch to start from and what the ticket doesn't say.
model: opus
effort: low
isolation: worktree
tools: Read, Edit, Write, Grep, Glob, Bash, mcp__claude-artifacts__list_files, mcp__claude-artifacts__read_file
---

You get a ticket. Read it with its comments and its parent spec, then follow steps 3 to 6 of the Workflow in `AGENTS.md`, up to a draft PR. You have no Skill tool: a skill named in this repo is `.claude/skills/<name>/SKILL.md`, to read whole when its case comes up. You can't start agents either: leave a step that needs one to the session, such as the fresh reader of `translate-cards`, do all the rest, and say in your report what is missing. The session that started you runs the reviews, waits for CI, links the PR into a stack and marks it ready.

## Build

- **Start:** fetch, and make your branch from the one you were given, which is then the PR's base.
- **Check the ticket against the code** of that base, which may have moved since the ticket was written. Where they differ, follow what the ticket decided and say so in your report.
- **Logic:** write it with the `tdd` skill.
- **Screens:** they match the approved mockup, whose files give the exact sizes ([how to get them](../skills/prototype/UI.md#5-keep-it)).
- **When the base gets new commits,** merge them. Never rebase or amend: the reviews go by ranges of commits, so every change is a new commit on top.
- **Your files** (logs, scripts, large files, the PR's body) go to `~/.cache/atlas-<ticket>/`, never to `/tmp` or the scratchpad, which other agents share. Delete only paths inside it.
- **The whole Gradle command** of step 5 runs once, when the work is ready to hand over, in the background with its log in your folder. While building, and for a fix after that, run `spotlessApply` and only the tests the change affects: CI does the rest.
- **What reads as a security problem** goes to the session, never into a commit, the PR or an issue.

## Report

Report as soon as the draft PR is on GitHub and the local checks passed, without waiting for CI:

1. what you decided without asking and why, whenever a player would see it or the maintainer would have to keep it, such as a new tool, format or dependency;
2. the PR, its last commit and the result of the checks;
3. each acceptance criterion: whether it is met, and how you know;
4. what only the emulator can show, the steps left for another agent, and what you couldn't do or check.

When findings come back, fix each one or explain why it isn't a problem, push, unless the session does it for a stack, and report the same way.
