# Copied Skills

To update the copies of a repo, compare its commit below with the new one upstream, bring over what is worth having, keep our changes and record the new commit here.

## From mattpocock/skills

Ten skills here are copies from [mattpocock/skills](https://github.com/mattpocock/skills), version 1.3.2, commit `4ae2317ddb22b046e26455e4f9c9b3aaaf62212d`, under the MIT license in each one's `LICENSE.txt`.

What we changed: no copy has upstream's `agents/openai.yaml`, which only Codex reads. `diagnosing-bugs` and `writing-for-agents` have no other change. The rest:

- **`codebase-design`:** the subagents of `DESIGN-IT-TWICE.md` run on Opus, at high effort.
- **`domain-modeling`:** ADRs follow `docs/adr/README.md`, so `ADR-FORMAT.md` is gone. `GLOSSARY-FORMAT.md` shows the format of our `GLOSSARY.md`, whose entries may name a type in code.
- **`grilling`:** explains the case in plain words, then asks with AskUserQuestion, the recommended option first. The subagent that looks up facts runs on Opus.
- **`improve-codebase-architecture`:** the subagent that explores runs on Opus, at high effort. An ADR has to meet the criteria in `docs/adr/README.md`. The report is a page of our `pages` skill, a private artifact, so `HTML-REPORT.md`, with its own page made with Tailwind and Mermaid from a CDN, is gone. Step 2 of `SKILL.md` keeps what a candidate shows. The words to use and to avoid are those of `codebase-design`, which `SKILL.md` already asked for, and the diagrams that aren't boxes and arrows went with the old page.
- **`prototype`:** `UI.md` is ours: an HTML mockup captured in both themes, approved by the maintainer on a page of our `pages` skill and kept as a private artifact. Upstream's builds variants on a web route. `SKILL.md` points to it and loses what it said about routes.
- **`research`:** the background agent runs on Opus.
- **`retro`:** `REVIEW.md` instead of `CODING_STANDARDS.md`, which this repo doesn't have.
- **`tdd`:** a seam the ticket names is already agreed, and a subagent takes one from `docs/testing.md` instead of asking. Refactoring comes before the PR's review and points to `docs/agents/review.md`; upstream leaves it to its own `code-review` skill.

## From android/skills

`android-cli`, `navigation-3`, `navigation-event` and `testing-setup` are copies from Google's [android/skills](https://github.com/android/skills), commit `c3391a1fd07434c7d4e4b34838cbca26e5f569d0`, under the Apache-2.0 license in each one's `LICENSE.txt`, which we added from the root of that repo. Nothing else changed.
