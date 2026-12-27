# The Commands of the Pages

They make the pages agents show the maintainer: they compare the saved images of a PR, start the data of a page and build it with the template. How to use them is in the [`pages`](../../.claude/skills/pages/SKILL.md) skill, and `tools/pages/pages` without arguments lists them. It runs from any folder and any worktree.

## Setup

Python 3.12 or newer with Pillow, which reads and writes the images, and NumPy, which compares them, in a venv in `~/.cache` that every worktree shares:

```sh
python3 -m venv --clear ~/.cache/atlas-pages-tool/venv
~/.cache/atlas-pages-tool/venv/bin/pip install -r tools/pages/requirements.txt
```

`pages` uses that venv, or `python3` when there is none. It never installs anything: without the packages, it says how to.

Both commands also repair an install that failed halfway, and the second one alone is to run again after a version in `requirements.txt` changes. Those versions, and the one in `requirements-lint.txt`, are changed by hand: Dependabot doesn't watch them.

## Layout

| Path                                          | What it is                                                                                |
| --------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `pages`, `cli.py`                             | The command, and what each one does with its arguments                                    |
| `repo.py`                                     | The saved images and the files of any commit, through `git` and `gh`                      |
| `raster.py`, `difference.py`, `comparison.py` | An image as numbers, the differences between two, and which of them are one change        |
| `update.py`, `folder.py`, `report.py`         | What `new` and `compare` leave in the folder of a page, and what `compare` prints         |
| `files.py`                                    | Writing a file whole or not at all, for the texts and what a page is compared with        |
| `crops.py`                                    | The crop around a change and the sheets of `look/`                                        |
| `data.py`, `starters.py`, `words.py`          | `page.json`: its check, how it starts, and the words the commands write in each language  |
| `page.py`, `comparison_blocks.py`             | The finished page, and the blocks a comparison becomes on it                              |
| `number_places.py`                            | Where the number of each mark goes on an image                                            |

The ids of the changes, such as `Compendium-63ef`, are made from the pixels and are in the texts of the pages already written: a change to how they are made leaves those texts without their change.

## Lint and Tests

CI runs the tests and checks the scripts with [ruff](https://docs.astral.sh/ruff/), at the version pinned in `requirements-lint.txt`, with the rules of `ruff.toml`: lint and the format. From `tools/pages`, with the venv active (`. ~/.cache/atlas-pages-tool/venv/bin/activate`):

```sh
pip install -r requirements-lint.txt
python -m unittest discover -s tests
ruff check . && ruff format --check .   # ruff format . applies the format
```
