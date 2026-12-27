"""What a comparison leaves in the folder of its page."""

import json
import re
import shutil
from dataclasses import MISSING, fields, is_dataclass
from enum import Enum

from comparison import Change, Comparison, Place, Screen, Shot, Status
from crops import Piece, crop_around, sheet
from difference import Difference, Kind
from files import write_whole
from problem import Problem
from raster import Box, Raster, Size

COMPARISON = "comparison.json"


def _encoded(value):
    """[value] as JSON, without the fields that have their default."""
    if is_dataclass(value):
        return {
            re.sub("_(.)", lambda it: it[1].upper(), it.name): _encoded(getattr(value, it.name))
            for it in fields(value)
            if it.default is MISSING or getattr(value, it.name) != it.default
        }
    if isinstance(value, Enum):
        return value.name
    if isinstance(value, list | tuple):
        return [_encoded(it) for it in value]
    return value


def read_comparison(folder):
    """The comparison in [folder], or None."""
    file = folder / COMPARISON
    if not file.is_file():
        return None
    try:
        return _decoded(json.loads(file.read_bytes()))
    except (ValueError, KeyError, TypeError, AttributeError):
        raise Problem(f"{file} is damaged: delete it and run compare again") from None


def _decoded(data):
    def box(data):
        return Box(**data) if data else None

    def size(data):
        return Size(**data) if data else None

    def shot(data):
        sides = {it: size(data.get(it)) for it in ("before", "after")}
        status, renamed_from = Status[data["status"]], data.get("renamedFrom")
        return Shot(data["screen"], data["variant"], status, data["path"], renamed_from, **sides)

    def place(data):
        found = data["difference"]
        by, edge = tuple(found.get("by", ())), box(found.get("edge"))
        return Place(data["shot"], Difference(Kind[found["kind"]], box(found["before"]), box(found["after"]), by, edge))

    return Comparison(
        [shot(it) for it in data["shots"]],
        [Change(it["id"], it["screen"], [place(own) for own in it["places"]]) for it in data["changes"]],
        [Screen(it["name"], it["shots"], it["changes"], it["unchanged"]) for it in data["screens"]],
        data.get("base", ""),
        data.get("head", ""),
        data.get("pr"),
        data.get("unfinished", False),
    )


def save_images(comparison, versions, folder):
    """Leaves in [folder] the images of a comparison, and a sheet for each change."""
    for old in ("images", "look"):
        shutil.rmtree(folder / old, ignore_errors=True)
    by_path = {it.path: it for it in versions}
    for shot in comparison.shots:
        version = by_path[shot.path]
        if shot.before and shot.status is not Status.SAME:
            _write(folder / shot.before_file, version.before)
        if shot.after:
            _write(folder / shot.after_file, version.after)
    for change in comparison.changes:
        file = folder / f"look/{change.id}.png"
        file.parent.mkdir(parents=True, exist_ok=True)
        sheet(_rows(change, comparison, by_path)).save(file)


def save_comparison(comparison, folder):
    text = json.dumps(_encoded(comparison), ensure_ascii=False, separators=(",", ":"))
    write_whole(folder / COMPARISON, text.encode())


def _write(file, content):
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_bytes(content)


def looked_at(change, comparison):
    """The places of a change in the images of its own screen, which are the ones to look at."""
    return [it for it in change.places if comparison.shots[it.shot].screen == change.screen]


def _rows(change, comparison, versions):
    """The images of a change's own screen, before on the left and after on the right."""
    rows = []
    for place in looked_at(change, comparison):
        version = versions[comparison.shots[place.shot].path]
        before = Raster.read(version.before, version.before_path)
        after = Raster.read(version.after, version.after_path)
        old, new = place.difference.before, place.difference.after
        crops = crop_around(old or new, before.size), crop_around(new or old, after.size)
        if change.kind is Kind.MOVED or None in crops:
            rows.append([Piece.whole(before, old), Piece.whole(after, new)])
        else:
            rows.append([Piece(before, crops[0]), Piece(after, crops[1])])
    return rows
