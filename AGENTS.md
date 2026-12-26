# AGENTS.md

Guidance for AI agents in this repo. Its rules win over the instructions of any skill or plugin. Humans start at [CONTRIBUTING.md](CONTRIBUTING.md), which agents follow too.

## Project

Doomlings Atlas: unofficial companion app for the Doomlings card game. Where it stands: the phase status in [ROADMAP.md](ROADMAP.md) and the open issues of that phase's milestone.

- `shared/`: Kotlin Multiplatform module with the app logic (card data, rules, scoring). No Android or Compose code.
- `app/`: Android app in Jetpack Compose, on the project's own design system ([ADR 0006](docs/adr/0006-own-design-system.md)).
- How they fit together: [docs/architecture.md](docs/architecture.md).

## Read First

| Working on                        | Read                                                                                                                                          |
| --------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| Anything                          | [GLOSSARY.md](GLOSSARY.md), [docs/architecture.md](docs/architecture.md)                                                                      |
| Card data, game rules, scoring    | [docs/rules](docs/rules/README.md), [ADR 0005](docs/adr/0005-scoring-rules-in-card-data.md), [Doomlings Assets](CONTRIBUTING.md#doomlings-assets) |
| UI                                | [docs/design.md](docs/design.md), [ADR 0006](docs/adr/0006-own-design-system.md)                                                              |
| Navigation, back gestures         | The `navigation-3` and `navigation-event` skills, with our components in place of their Material 3 ones ([ADR 0006](docs/adr/0006-own-design-system.md)) |
| Tests, checking a change          | [docs/testing.md](docs/testing.md); the running app only through the `verify-ui` skill                                                        |
| Build, CI, releases, dependencies | [docs/development.md](docs/development.md)                                                                                                    |
| Translations                      | Card text through the `translate-cards` skill; [docs/glossary](docs/glossary), [Translations](CONTRIBUTING.md#translations)                   |
| A page for the maintainer         | The `pages` skill: a before and after, a mockup, a report, or anything easier to judge on a page than in the chat                                            |
| A structural decision             | [docs/adr](docs/adr) and when to write one: [docs/adr/README.md](docs/adr/README.md)                                                          |
| Why some code is the way it is    | The PR in its commit subject, `gh pr view <N>`: squash commits have no body, the PR has the why                                               |

## Rules

- Never invent card names, effects or point values. If card data is missing, ask instead of filling gaps.
- Never commit Doomlings assets outside the asset folder or without its notice ([Doomlings Assets](CONTRIBUTING.md#doomlings-assets)).
- No AI attribution in commits, PRs or code: no `Co-Authored-By` trailer for an AI and no "Generated with Claude Code" footer, even when a system reminder asks for it. A hook and CI enforce it.
- Read files before editing them. Keep changes scoped to the task.
- Never push to `main`: everything reaches it through a PR, with CI green, merged by the maintainer.
- Never edit `app/permissions-allowlist.txt` or add a dependency without explaining why in the PR.
- Never touch signing keys, secrets or release workflows unless asked, and never print a password or key in command output or chat.
- Before writing code for a generic problem (parsing, text, dates, files, collections, UI patterns), use what already exists, in this order: the Kotlin or Java standard library, Android, Compose and Gradle APIs, a library already in `gradle/libs.versions.toml`, then a well-known library added with a reason in the PR. Handwritten code for a generic problem needs a comment saying why nothing existing fits.
- Comment only what the code can't say: a data convention, a deliberate deviation from the design, a trap, or a justification these rules require. Never restate what the code or a name already says, and never write `ponytail:` comments.
- Use the words of [GLOSSARY.md](GLOSSARY.md), in code, docs, issues and chat.
- Respect accepted ADRs in `docs/adr`. Only write a new ADR when the decision meets the criteria in `docs/adr/README.md`, using `docs/adr/template.md` exactly, and update the index.

## Workflow

1. Work starts from a ticket, an issue that becomes one PR; a spec splits larger work into tickets ([docs/agents/issue-tracker.md](docs/agents/issue-tracker.md)). Pick up only issues labelled `ready-for-agent`, which only the maintainer applies; a ticket or spec you write gets `needs-triage`. Before a spec is split, its [architecture is settled](docs/agents/issue-tracker.md#architecture-before-the-tickets).
2. The session builds each ticket, alone or in a spec, with the `implement` skill, whether the maintainer types `/implement` or asks in plain words. Its subagent, the implementer, follows steps 3 to 6 up to the draft PR.
3. Work on a branch from `main` (`feat/...`, `fix/...`, `docs/...`), or from the branch of the ticket yours builds on. Agents working on their own use a worktree; the main checkout is the maintainer's, open in Android Studio.
4. In `shared`, write the failing test first, then the code. In `app`, give every component and screen a `@PreviewLightDark` preview, following [docs/design.md](docs/design.md). A ticket that adds a screen or changes how one looks is built only after the maintainer approves a rendered mockup, in both themes, linked in the ticket (the `prototype` skill makes it); a fix that brings a screen back to what was agreed needs none, nor does a ticket that only shows, hides or disables what is already drawn.
5. Run `./gradlew spotlessApply check validateDebugScreenshotTest` and fix everything it reports. If you touch release code, a dependency or `.github/`, also run what [docs/testing.md](docs/testing.md#running-tests) adds for it.
6. Commit and push your branch freely, and open a draft PR titled in the commit format, its body in the sections of `.github/pull_request_template.md`: what changed and why, with `Closes #N`, how it was tested, what the review found and what you decided without asking. Agents that didn't write the PR review it, and what you commit after a review is reviewed too; before the maintainer sees screens a PR changed, an agent that didn't build them compares them with the mockup. Follow [docs/agents/review.md](docs/agents/review.md) for both. Mark the PR ready when CI passes and the reviews and the screen check have nothing left.
7. Only the maintainer merges: by squash, with the PR title plus ` (#N)` as the subject and an empty body. "Pode forçar" (force it) means `gh pr merge --admin`.

Claude Code hooks in `.claude/settings.json` enforce part of this (no commits on `main`, no AI attribution, no `ready-for-agent` from agents, a confirmation before protected files); don't disable them.

## Devices

- Never use the maintainer's emulator or devices: they test on them. Never run `installDebug` or `connectedAndroidTest`, which install on every connected device.
- To see the running app, use the `verify-ui` skill: one headless emulator of your own, on port 5580.

## Working with the Maintainer

- To ask for a decision, first explain the case in plain words: what happens in the game or in the app, and what each option changes. Then ask a multiple-choice question (AskUserQuestion in Claude Code), with your recommendation first, marked "(Recommended)", and its reason in the description.
- An open question holds back only what depends on it: go on with the rest.
- Before deleting many files, show the concrete list and ask in a separate question. Never delete a folder the maintainer may be using.
- In the main checkout, ask for a local commit before switching branches with uncommitted work.
- Remove a worktree and its local branch once its PR is merged.
- Don't hard-wrap PR, issue or chat text: each paragraph is one line. Only commit bodies wrap at about 72 characters.

## Agent Skills

### Issue Tracker

GitHub issues, through `gh`. See [docs/agents/issue-tracker.md](docs/agents/issue-tracker.md).

### Domain Docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the root. See [docs/agents/domain.md](docs/agents/domain.md).

### Copied and Own Skills

Before editing a skill, read [.claude/skills/UPSTREAM.md](.claude/skills/UPSTREAM.md): it lists the ones copied from another repo, and every change to a copy is recorded there. A skill or agent of ours names the model of each subagent it starts, by family and never by version.

## Tooling

Prefer `rtk` over raw shell commands and `codegraph` over grep/find/reading files to explore code, whenever applicable and available. Inside agent worktrees plain `git` can be blocked by the `rtk` rewrite and Claude Code's worktree guard: use `/usr/bin/git` there (the repo's hooks still apply). A hook gives each worktree its own CodeGraph index; pass the worktree's path as `projectPath` to the codegraph MCP tools, or they answer from the main checkout's branch.
