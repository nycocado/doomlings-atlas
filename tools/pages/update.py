"""What new and compare leave in the folder of a page, new or not."""

import itertools
import json
import re
from dataclasses import dataclass, replace

from comparison import compare
from data import DATA, read_data
from difference import Kind
from files import write_whole
from folder import read_comparison, save
from page import DRAWING
from problem import Problem
from report import report
from starters import starter


@dataclass(frozen=True)
class Commits:
    base: str
    head: str
    pr: int | None = None


def page_folder(pages, page):
    # Windows drops a point at the end, and keeps some names for devices, whatever comes after their first point.
    if not re.fullmatch(
        r"(?!(?i:con|prn|aux|nul|com\d|lpt\d)(?:\.|$))[A-Za-z0-9](?:[A-Za-z0-9._-]*[A-Za-z0-9_-])?", page
    ):
        raise Problem(f'"{page}" can\'t be the name of a page')
    return pages / page


def page_name(kind, page):
    """The folder of a page: each kind has its own, so the pages of one ticket stand side by side."""
    return f"{page}-{kind}"


def start_page(kind, page, pages, commit, language):
    name = page_name(kind, page)
    data = page_folder(pages, name) / DATA
    if data.exists():
        first = re.sub("^([0-9]+)-[0-9]+$", r"\1", page)
        names = (f"{first}-{it}" for it in itertools.count(2))
        free = next(it for it in names if not page_folder(pages, page_name(kind, it)).exists())
        raise Problem(
            f"{data} is already there. If it is what you were asked for, go on with it. If not, or if it is a mockup "
            f"already approved, leave it as it is and start another one: new {kind} {free}"
        )
    _write(data, starter(kind, page, commit, language))
    said = f"This page is {name}. Write it in {data}, with its images beside it."
    if kind == "mockup":
        drawing = data.parent / DRAWING
        drawing.mkdir(exist_ok=True)
        said += f" Draw it in {drawing}, which is published too."
    return said


def compare_page(folder, versions, unchanged, commits, language):
    """Puts a comparison in the page of [folder], new or not, keeping its texts, and says what there is to look at."""
    old = read_comparison(folder)
    nothing = f"No saved image differs between {commits.base[:7]} and {commits.head[:7]}."
    if not versions and not old:
        return nothing
    comparison = replace(compare(versions, unchanged), base=commits.base, head=commits.head, pr=commits.pr)
    # All that can fail comes before the last comparison is replaced: what is new is found by comparing with it.
    data = folder / DATA
    if data.is_file():
        given = read_data(data)
    else:
        page = _compared_page(folder.name.removesuffix("-before-after"), commits.pr)
        given = starter("before-after", page, None, language)
    written = _with_texts(given, comparison)
    images = _images(folder, old) if old else {}
    save(comparison, versions, folder)
    _write(data, written)
    said = report(comparison, folder) if versions else nothing
    return f"{said}\n\n{_since(old, comparison, images, folder)}" if old else said


def _compared_page(page, pr):
    """The [page] a comparison starts, as starter reads it: a page of its [pr], whatever the name of the folder."""
    return page if pr is None or page == str(pr) or page.startswith(f"{pr}-") else f"{pr}-{page}"


def _images(folder, comparison):
    """The images a comparison left in [folder], by file."""
    files = [it for shot in comparison.shots for it in shot.files]
    return {it: (folder / it).read_bytes() for it in files if (folder / it).is_file()}


def _since(old, new, images, folder):
    def ids(comparison):
        return [it.id for it in comparison.changes]

    def texts(comparison):
        return ids(comparison) + [it.name for it in comparison.screens if comparison.is_shown(it)]

    # An id is made from one image, and the others of the same change may be redrawn without it changing.
    redrawn = [file for file, content in _images(folder, new).items() if images.get(file) != content]
    look = [it for it in ids(new) if it not in ids(old)] + redrawn
    gone = [it for it in texts(old) if it not in texts(new)]
    return (
        f"Since the last comparison, at {old.head[:7]}:\n"
        f"  to look at: {', '.join(look) or 'nothing'}\n"
        f"  gone, with their texts to move or remove: {', '.join(gone) or 'nothing'}"
    )


def _write(file, data):
    write_whole(file, (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode())


def _with_texts(data, comparison):
    """The data with an empty text for each change and each screen that has none."""
    texts = data.get("texts", {})
    if not isinstance(texts, dict):
        raise Problem("texts: an object goes here")
    wanted = {}
    for screen in comparison.screens:
        if comparison.is_shown(screen):
            wanted[screen.name] = {"title": ""}
        # A move has a text of its own already.
        wanted.update({it: "" for it in screen.changes if comparison.change(it).kind is Kind.CHANGED})
    known = {name for key in texts for name in key.split(" ")}
    return {**data, "texts": {**texts, **{key: it for key, it in wanted.items() if key not in known}}}
