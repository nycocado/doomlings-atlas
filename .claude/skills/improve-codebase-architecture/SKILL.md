---
name: improve-codebase-architecture
description: Scan a codebase for deepening opportunities, present them as a visual report, then grill through whichever one you pick.
disable-model-invocation: true
---

# Improve Codebase Architecture

Surface architectural friction and propose **deepening opportunities**: refactors that turn shallow modules into deep ones. The aim is testability and AI-navigability.

This command is _informed_ by the project's domain model and built on a shared design vocabulary:

- Call the Skill tool with "codebase-design" for the architecture vocabulary (**module**, **interface**, **depth**, **seam**, **adapter**, **leverage**, **locality**) and its principles (the deletion test, "the interface is the test surface", "one adapter = hypothetical seam, two = real"). Use these terms exactly in every suggestion, and don't drift into "component," "service," "API," or "boundary."
- The domain language in `GLOSSARY.md` gives names to good seams; ADRs in `docs/adr/` record decisions this command should not re-litigate.

## Process

### 1. Explore

**Scope before you scan: YAGNI.** Deepening a module pays off by making future changes to it easier, so put extra weight on the parts of the codebase that have recently changed. Decide *where* to look before you look:

- If the user named a direction (a module, a subsystem, a pain point), take it, and skip the inference below.
- Otherwise, walk back a good stretch of the commit history (`git log --oneline`) to find the codebase's hot spots, the files and areas that keep coming up, and let those paths pull your attention first. If the changes are scattered with no clear hot spot, widen the net.

Read the project's domain glossary (`GLOSSARY.md`) and any ADRs in the area you're touching first.

Then spawn an Opus sub-agent, at high effort and with a fresh context window, to walk the codebase. Don't follow rigid heuristics; explore organically and note where you experience friction:

- Where does understanding one concept require bouncing between many small modules?
- Where are modules **shallow**, with an interface nearly as complex as the implementation?
- Where have pure functions been extracted just for testability, but the real bugs hide in how they're called (no **locality**)?
- Where do tightly-coupled modules leak across their seams?
- Which parts of the codebase are untested, or hard to test through their current interface?

Apply the **deletion test** to anything you suspect is shallow: would deleting it concentrate complexity, or just move it? A "yes, concentrates" is the signal you want.

### 2. Present candidates as a report

Make a report with the [`pages`](../pages/SKILL.md) skill: `new report architecture-<date>`. No introduction, straight into the candidates. `summary` is the **top recommendation**: which candidate you'd tackle first and why, in one sentence, with its number. `decision` asks "Which of these would you like to explore?"

Each candidate is an `item` on a card:

- **Title**: short, names the deepening ("Collapse the Order intake pipeline"), with the **recommendation strength** as its chip: `Strong`, `Worth exploring` or `Speculative` (tones `on`, none, `off`)
- **Before / After**: two `diagram` blocks in a row, titled so. They carry the weight: if one needs a paragraph to be understood, redraw it. A box is a module; `on` is the deep one, `bad` marks where knowledge leaks across a seam, `off` is what the deepened module now hides. An arrow's text says what crosses the seam
- **Problem**: one sentence. Why the current architecture causes friction
- **Solution**: one sentence. What would change
- **Facts**: **Files** involved, **Dependencies** (the category from "codebase-design": in-process, local-substitutable, ports & adapters, mock), and **Wins** in terms of locality and leverage, and of how tests would improve ("tests hit one interface"), never "easier to maintain" or "cleaner code"

Where shallowness shows better in the source than in a diagram, add a `code` block of the interface.

**Use GLOSSARY.md vocabulary for the domain, and the `/codebase-design` vocabulary for the architecture**, in the page's language too: its terms stay as they are. If `GLOSSARY.md` defines "Order," talk about "the Order intake module," not "the FooBarHandler," and not "the Order service."

**ADR conflicts**: if a candidate contradicts an existing ADR, only surface it when the friction is real enough to warrant revisiting the ADR. Mark it clearly in the card, as a fact (_"contradicts ADR-0007, but worth reopening because…"_). Don't list every theoretical refactor an ADR forbids.

Do NOT propose interfaces yet. Once the page is published, give the user its link and ask: "Which of these would you like to explore?"

### 3. Grilling loop

Once the user picks a candidate, call the Skill tool with "grilling" to walk the decision tree with them: constraints, dependencies, the shape of the deepened module, what sits behind the seam, what tests survive.

Side effects happen inline as decisions crystallize; call the Skill tool with "domain-modeling" to keep the domain model current as you go:

- **Naming a deepened module after a concept not in `GLOSSARY.md`?** Add the term to `GLOSSARY.md`. Create the file lazily if it doesn't exist.
- **Sharpening a fuzzy term during the conversation?** Update `GLOSSARY.md` right there.
- **User rejects the candidate with a load-bearing reason?** Offer an ADR, framed as: _"Want me to record this as an ADR so future architecture reviews don't re-suggest it?"_ Only offer when the decision meets the criteria in [docs/adr/README.md](../../../docs/adr/README.md) and the reason would actually be needed by a future explorer to avoid re-suggesting the same thing; skip ephemeral reasons ("not worth it right now") and self-evident ones.
- **Want to explore alternative interfaces for the deepened module?** Call the Skill tool with "codebase-design" and use its design-it-twice parallel sub-agent pattern.
