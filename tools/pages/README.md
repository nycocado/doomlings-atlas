# The Commands of the Pages

They make the pages agents show the maintainer: they compare the saved images of a PR, start the data of a page and build it with the template. How to use them is in the [`pages`](../../.claude/skills/pages/SKILL.md) skill, and `pages.py` without arguments lists them. It runs from any folder and any worktree, on Linux, macOS and Windows.

## Setup

With Python 3.12 or newer, once per machine (`python` instead of `python3` on Windows; when that one is older, another by its name, such as `python3.13`, or `py -3.13` on Windows):

```sh
python3 tools/pages/pages.py setup
```

It makes a venv with `python -m venv` in `~/.cache/atlas-pages-tool`, which every worktree shares, and installs there the versions pinned in `requirements.txt`: Pillow, which reads and writes the images, and NumPy, which compares them. Run it again after one of them changes, or to repair an install that failed halfway. They are changed by hand, and so is the one in `requirements-lint.txt`: Dependabot doesn't watch them.

With [uv](https://docs.astral.sh/uv/), which brings a Python when there is none:

```sh
uv run --no-project --python 3.13 tools/pages/pages.py setup
```

The other commands use that venv, or the Python that runs them when there is none. They never install anything: without the packages, they say to run `setup`.

The pages are in `~/.cache/atlas-pages`, outside every worktree, as they outlive it. `ATLAS_PAGES` puts them in another folder; `XDG_CACHE_HOME` doesn't move them.

## Layout

| Path                                          | What it is                                                                                |
| --------------------------------------------- | ----------------------------------------------------------------------------------------- |
| `pages.py`, `system.py`                       | The command and `setup`, and what depends on the system: folders, venv and output          |
| `cli.py`                                      | What each command does with its arguments                                                 |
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

CI runs the tests and checks the scripts with [ruff](https://docs.astral.sh/ruff/), at the version pinned in `requirements-lint.txt`, with the rules of `ruff.toml`: lint and the format. `pages.yml` runs the tests on Windows and macOS too. From `tools/pages`, with the venv active (`. ~/.cache/atlas-pages-tool/venv/bin/activate`, or `~\.cache\atlas-pages-tool\venv\Scripts\Activate.ps1` on Windows):

```sh
pip install -r requirements-lint.txt
python -m unittest discover -s tests
ruff check .
ruff format --check .   # ruff format . applies the format
```
