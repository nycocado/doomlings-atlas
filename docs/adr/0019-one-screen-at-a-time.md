# 19. One Screen at a Time, Also on Tablets

- Status: accepted
- Date: 2026-12-30

## Context

Android's guidance for windows from 840dp wide (tablets, unfolded foldables, phones on their side) is a list-detail layout: the list on one side and the chosen item on the other. The app had one since its first tablet support, with the compendium and the open card in half of the window each. Two things weighed against it:

- **Both halves were cramped,** most of all on a phone on its side, where the list and the card shared about 400dp of height.
- **It was a second way for everything to work.** The list changed width and columns as a card opened, and its header with it. The focus, TalkBack, the status bar icons and the place in the list each had rules of their own for it. At least seven PRs were only about getting it right (#46, #47, #48, #49, #65, #87, #448).

[#452](https://github.com/nycocado/doomlings-atlas/issues/452) then let any screen open a card, which needed a third layout: a card alone in a wide window. The one approved for it has the card on one side and its text on the other.

## Decision

A screen always has the window to itself, whatever the window's size. An open card covers the screen that opened it, the compendium included, and back returns there. What a wide window changes is inside each screen: from 840dp a card has its text beside it, and the scoring screens have two columns.

`NavDisplay` shows one screen at a time, and the app doesn't use the Material adaptive libraries. Each screen reads its own width.

## Alternatives Considered

- **Keep the list-detail layout for cards opened from the compendium:** what Android recommends, and the only layout that goes from card to card with the list in sight. Rejected: both halves stay cramped, and a card would have three layouts to keep, two of them only for wide windows.
- **List-detail only where there is much room, such as from 1200dp:** the halves would be wide enough. Rejected: all of its rules stay in the code for the few windows that size, and a tablet would work in one way upright and in another on its side.

## Consequences

- One set of rules for opening and closing a card, the focus, TalkBack, the status bar and the place in the list, in every window.
- The compendium never changes as a card opens, and is where it was as the card closes.
- On a tablet, going from one card to the next takes a step back to the list, as on a phone. Going straight to the next one, if it is ever wanted, has to come from the card's own screen.
- The app leaves Android's recommended layout for large windows, so a new screen with a list and a detail follows this record and not that guidance.
- Two libraries fewer to keep up to date.
