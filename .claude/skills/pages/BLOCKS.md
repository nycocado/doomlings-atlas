# The Data of a Page

`page.json` is one object. `build` refuses a key it doesn't know and names the place.

```json
{
  "lang": "pt-BR",
  "kind": "report",
  "title": "Problemas na aba Score",
  "source": { "kind": "Ticket", "number": 321 },
  "commit": "23fad60",
  "summary": { "title": "The conclusion, in one line", "text": "What it rests on.", "blocks": [] },
  "decision": { "title": "The question", "text": "**Recomendado: sim.** Why.", "answer": "How to answer: “[[save]] não”." },
  "blocks": [],
  "texts": {}
}
```

- `kind`: `before-after`, `mockup`, `report`, or any word for another kind.
- `source`: the ticket or PR the page is about, shown at the top and in its title; `{}` when there is none.
- `decision`: `{}` when there is nothing to decide.
- `commit`: what the page shows; links and code come from it. A comparison uses the PR's last commit.
- `date` (today), `name` (the title of the artifact, `#321 relatório`) and `description` have defaults. `example` marks a page that only serves as an example, and says for what.

## Text

Any `text` is a string, or a list of strings for paragraphs. In any of them: `**bold**`, `` `code` ``, `#123` for an issue or PR, and `[[id]]` for the number of whatever has that id.

## Tones

`"tone"` says how much something weighs, not a color: `bad` for what is wrong or serious, `on` for what stands out, `off` for what is secondary.

## Blocks

Items are numbered 1, 2, 3 through the page, and the points inside them 1a, 1b. Give an `id` to what you refer to.

| `type`       | Fields                                                                                                       | For                                                              |
| ------------ | ------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------- |
| `index`      | `title`                                                                                                      | The list of everything numbered, with thumbnails if there are images. A page with a `comparison` gets one at its top, unless it has its own |
| `section`    | `title`, `text`                                                                                              | A heading that groups the items after it                         |
| `item`       | `title`, `id`, `chip` (`text`, `tone`), `source`, `tone`, `card`, `text`, `facts`, `blocks`, `beside`        | Anything to answer by number: a screen, a finding, a candidate   |
| `text`       | `title`, `text`, `list`                                                                                      | Plain text                                                       |
| `note`       | `title`, `text`, `list`                                                                                      | What wasn't checked, what isn't shown                            |
| `images`     | `images` (`label`, `src`), `points`                                                                          | One thing side by side: themes, sizes, states, variants          |
| `pair`       | `images` (`label`, `before`, `after`), `points`                                                              | Before and after in the same place, with one tab per `label`     |
| `gallery`    | `images` (`src`, `title`, `text`, `id`, or `images` with every version), `numbered`, `cell` (width in px)    | Many small images, each enlarged with a click                    |
| `diagram`    | `arrows`, `boxes`, `title`                                                                                   | What calls, holds or feeds what, with branches and joins         |
| `steps`      | `steps` (strings, or `text` and `tone`)                                                                      | A chain without branches                                         |
| `code`       | `path`, `lines` (`"75-77"`), `note`                                                                          | Lines of a file, read from the commit; or `code`, a list of lines, in place of both |
| `table`      | `columns`, `rows`, `title`                                                                                   | Things compared on the same points                               |
| `bars`       | `bars` (`label`, `value`, `text`, `tone`)                                                                    | A few numbers whose size matters                                 |
| `comparison` | none; its texts are in `texts`                                                                               | Everything `compare` found                                       |

An `item` with `"card": true` sits on a card, as findings do. `facts` is a list of `["Name", "text"]`, or `["Name", ["one", "two"]]` for a list under the name. `beside` holds blocks that stand beside the item's text on a wide window (code, a diagram); `blocks` come under it.

Images are PNG, JPEG or WebP files, saved upright, beside `page.json`, in any subfolder but `images/` and `look/`, which `compare` empties. `drawing/` is published whole ([prototype](../prototype/UI.md#3-capture-it)).

## Points

A **point** marks a place on the images of its block and explains it:

```json
{ "id": "save", "at": [39, 259, 590, 82], "text": "The main button.", "doubt": true }
```

- `at` is `[x, y, width, height]` in pixels of the image, or a list with one such place, or `null`, for each image. Without `at` there is only text.
- `image`: the label of the one image the point is about, which also shows that part enlarged. `"crop": true` enlarges a mark that is on all of them, and `"crop": false` leaves it out.
- In a `pair`: `atBefore` when the place was another one before; `"only": "after"` or `"only": "before"` when it exists on one side only, with its place in `at`.
- `doubt` marks it as looking wrong.

## Diagrams

```json
{
  "type": "diagram",
  "title": "Antes",
  "arrows": ["GameScreen -> GameViewModel", "GameViewModel -> SavedGame: the players", { "from": "GameViewModel", "to": "step", "text": "the step", "tone": "bad" }],
  "boxes": [{ "id": "step", "text": "SavedStateHandle", "note": "lost when the app closes", "tone": "bad" }]
}
```

An arrow is `"from -> to"` or `"from -> to: text"`, or an object when it has a tone. Name in `boxes` only the ones that need a note, a tone or a text other than their id: arrows make the others. The page places everything, top to bottom in the direction of the arrows, and boxes narrow on a phone: a short name with a `note` reads better than a long one. Diagrams in a row stand side by side, for a before and an after.

## The Texts of a Comparison

`compare` leaves an empty text for each screen and change:

```json
"texts": {
  "Compendium": { "title": "Compêndio no celular", "text": "Só mudaram os ícones do dock." },
  "Compendium-63ef": "O ícone de Score acendeu.",
  "Compendium-d22d Compendium-7e9c": { "text": "Os ícones ficaram menores.", "doubt": true },
  "GameMatch": {
    "title": "Passo Match",
    "text": "Quem jogou e as catástrofes.",
    "points": [{ "id": "match-time", "image": "200%", "at": [206, 385, 670, 150], "doubt": true, "text": "A hora quebra em três linhas." }]
  }
}
```

- A screen has a `title`, for people, and a `text`. Screens appear in the order they have here: put first what matters most.
- A change has a string, or an object when it is a doubt. Several ids of the same screen in one key share one text and one number.
- What only moved has a text already. Write one under its id to replace it.
- A new screen goes in the gallery. With `points`, or with `"full": true`, it is shown whole, with every version side by side; there `image` is `light`, `dark` or `200%`. A screen that only gained or lost one of its images is under what changed, and its `points` go on that image.
- The page ends the comparison with a table of every image, and says on which number each one is. `build` stops if an image of the comparison is neither shown nor named.
