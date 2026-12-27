# Review Instructions

What `/code-review` checks in this app on top of its defaults. When and how the reviews run: [docs/agents/review.md](docs/agents/review.md).

## What to Walk Through

For each screen, state or rule the diff touches, act as a player and follow the code through every line below that applies, including code outside the diff that it affects.

- **State lifetime:** rotation, a change of display size, the app killed and restored with card data that arrives late, leaving and coming back, the thing a state refers to being replaced or removed.
- **Navigation:** back by button and by gesture, a cancelled gesture, in the middle of a transition, the same screen opened twice.
- **Fast input:** two taps before the screen reacts, a tap during an animation, a control activated twice from a physical keyboard.
- **Loading and empty:** the first frame without data, an empty list, an id that no longer resolves.
- **Files:** missing, damaged, from an older version, failing to read or write, the app killed halfway through a write.
- **Languages:** the card language apart from the interface's, printed and translated names, accents.
- **Search and lists:** what a player would type against what is found, and the order shown.
- **Focus and keyboard:** focus taken without asking, content behind the keyboard.
- **Layout:** 200% font scale, narrow and wide windows, content slightly taller than the screen, scrolling to the very end, three-button navigation at the side, the status bar over scrolled content and over sheets.
- **Accessibility:** what TalkBack announces and reaches, a focus ring that shows.
- **Game rules:** limits, ties, repeated cards, zero and negative values, against [docs/rules](docs/rules/README.md).

## What Else to Check

- **New tests:** each one fails without the change it covers. Follow it against the old code: a test that would have passed there proves nothing.
- **Text:** what a changed document or comment says is true in the code.

A problem from either list is a violation of this file, not a nit, even when it only affects layout or accessibility.

## Proof for Each Finding

- Give the steps that trigger it, from what the player does to what goes wrong, and the `file:line` of each point in the code the steps go through.
- Read the code that would prevent it (a guard, a key, a caller) before reporting. If it does prevent it, drop the finding.
- When the code can't settle it, for example because it depends on timing or on how Compose or Android behaves, say that only a device can confirm it and what to look at there.

## What to Skip

CI already fails on these:

- formatting, Android Lint warnings, compile errors and failing tests;
- a screenshot that differs from its saved image (a saved image that shows a problem is still a finding);
- a permission missing from the allowlist, and a word the language glossaries avoid;
- the PR title's format and AI attribution;
- dependencies with known vulnerabilities, and what zizmor finds in the workflows.
