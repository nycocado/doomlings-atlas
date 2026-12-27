"""The data of a page, page.json: reading it, and stopping at what the template wouldn't draw, or not as meant."""

import json
from dataclasses import dataclass, field

from problem import Problem

DATA = "page.json"


def read_data(file):
    if not file.is_file():
        raise Problem(f"no {file.name} in {file.parent}: run new or compare first")
    try:
        # Some editors on Windows start the file with a mark (utf-8-sig). A line break written as it is inside a text is part of it.
        data = json.loads(file.read_text(encoding="utf-8-sig"), strict=False)
    except UnicodeDecodeError as error:
        raise Problem(f"{file.name} is not UTF-8, from its byte {error.start} on: save it as UTF-8") from None
    except json.JSONDecodeError as error:
        raise Problem(f"{file.name} is not valid JSON: {error}") from None
    if not isinstance(data, dict):
        raise Problem(f"{file.name}: an object goes here")
    return data


def compact(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


def text_of(data, key):
    """The text or the number under [key], as text, or None."""
    value = data.get(key)
    if value is None or isinstance(value, str):
        return value
    return None if isinstance(value, dict | list) else compact(value)


def is_blank(value):
    return isinstance(value, str) and not value.strip()


def blanks(value, at=""):
    """The places in the data with an empty text, which is how a page starts. A cell of a table or a line of code may
    be."""
    if isinstance(value, dict):
        inner = ((f"{at}.{key}" if at else key, it) for key, it in value.items() if key not in ("rows", "code"))
    elif isinstance(value, list):
        inner = ((f"{at}[{index}]", it) for index, it in enumerate(value))
    else:
        return [at] if is_blank(value) else []
    return [found for place, it in inner for found in blanks(it, place)]


@dataclass(frozen=True)
class Keys:
    """The keys something in the data may have, those in [needed] always.

    [parts] are the keys of the objects it holds, and [lists] those of the objects in its lists, which may be plain text
    instead when they are [or_text].
    """

    needed: str = ""
    optional: str = ""
    parts: dict = field(default_factory=dict)
    lists: dict = field(default_factory=dict)
    or_text: bool = False


_image = "id label title text alt src before after size"
IMAGES = {"images": Keys(optional=f"{_image} images", lists={"images": Keys(optional=_image)})}
POINT = Keys("text", "id at atBefore crop cropBefore image only doubt place in")

# What page.js can draw, which .claude/skills/pages/BLOCKS.md explains.
BLOCKS = {
    "index": Keys("title"),
    "section": Keys("title", "text"),
    "text": Keys(optional="title text list"),
    "note": Keys(optional="title text list"),
    "item": Keys("title", "id chip source tone card text facts blocks beside", parts={"chip": Keys("text", "tone")}),
    "images": Keys("images", "points", lists=IMAGES),
    "pair": Keys("images", "points", lists=IMAGES),
    "gallery": Keys("images", "numbered cell", lists=IMAGES),
    "code": Keys(optional="path lines code from note"),
    "table": Keys("columns rows", "title"),
    "bars": Keys("bars", lists={"bars": Keys("label value", "text tone")}),
    "steps": Keys("steps", lists={"steps": Keys("text", "tone", or_text=True)}),
    "diagram": Keys(
        "arrows",
        "title boxes",
        lists={"boxes": Keys("id", "text note tone"), "arrows": Keys("from to", "text tone", or_text=True)},
    ),
    "comparison": Keys(),
}

PAGE = Keys(
    "kind title summary blocks",
    "lang name description source commit date example decision texts",
    parts={
        "source": Keys(optional="kind number"),
        "summary": Keys("title", "text blocks"),
        "decision": Keys(optional="title text answer"),
    },
)

TONES = ["bad", "on", "off"]


def check(data):
    """Stops at the first thing in the data of a page that the template wouldn't draw, or not as meant."""
    _check_keys(data, PAGE, "")
    if len(data.get("source", {})) == 1:
        raise Problem("source: a kind and a number, or {} when the page has none")
    if not isinstance(data.get("texts", {}), dict):
        raise Problem("texts: an object goes here")
    _check_blocks(data["blocks"], "blocks")
    if "blocks" in data["summary"]:
        _check_blocks(data["summary"]["blocks"], "summary.blocks")


def _check_blocks(blocks, at):
    if not isinstance(blocks, list):
        raise Problem(f"{at}: a list of blocks goes here")
    for index, block in enumerate(blocks):
        place = f"{at}[{index}]"
        kind = (isinstance(block, dict) and text_of(block, "type")) or "null"
        if kind == "comparison" and at != "blocks":
            raise Problem(f"{place}: a comparison goes in the page's own blocks, not inside another one")
        if kind not in BLOCKS:
            raise Problem(f'{place}: no block of type "{kind}", only {", ".join(BLOCKS)}')
        _check_keys({key: it for key, it in block.items() if key != "type"}, BLOCKS[kind], place)
        if kind == "table":
            _check_rows(block, place)
        if kind == "code":
            _check_code(block, place)
        inner = {"blocks": _check_blocks, "beside": _check_blocks, "facts": _check_facts, "points": check_points}
        for key, check_inner in inner.items():
            if key in block:
                check_inner(block[key], f"{place}.{key}")


def check_points(points, at):
    _check_list(points, POINT, at)
    for index, point in enumerate(points):
        if text_of(point, "only") not in (None, "before", "after"):
            raise Problem(f"{at}[{index}]: only is before or after")
        if "image" in point and text_of(point, "image") is None:
            raise Problem(f"{at}[{index}]: image is the label of an image, or its position from 0")


def _check_list(values, keys, at):
    if not isinstance(values, list):
        raise Problem(f"{at}: a list goes here")
    for index, value in enumerate(values):
        if isinstance(value, dict):
            _check_keys(value, keys, f"{at}[{index}]")
        elif not (keys.or_text and isinstance(value, str)):
            wanted = "text or an object" if keys.or_text else "an object"
            raise Problem(f"{at}[{index}]: {wanted} goes here, not {compact(value)}")


def _check_keys(data, keys, at):
    prefix = f"{at}: " if at else ""
    needed = keys.needed.split()
    known = needed + keys.optional.split()
    for key in data:
        if key not in known:
            raise Problem(f'{prefix}"{key}" is not one of {", ".join(known)}')
    for key in needed:
        if key not in data:
            raise Problem(f'{prefix}"{key}" is missing')
    if "tone" in data and data["tone"] not in TONES:
        raise Problem(f"{prefix}{compact(data['tone'])} is not a tone, only {', '.join(TONES)}")
    for key, value in data.items():
        place = f"{at}.{key}" if at else key
        if key in keys.parts:
            if not isinstance(value, dict):
                raise Problem(f"{place}: an object goes here")
            _check_keys(value, keys.parts[key], place)
        if key in keys.lists:
            _check_list(value, keys.lists[key], place)


def _check_facts(facts, at):
    if not isinstance(facts, list):
        raise Problem(f"{at}: a list goes here")
    for index, fact in enumerate(facts):
        match fact:
            case [str(), str()]:
                continue
            case [str(), [_, *_] as texts] if all(isinstance(it, str) for it in texts):
                continue
        wanted = '["Name", "text"] or ["Name", ["one", "two"]]'
        raise Problem(f"{at}[{index}]: a fact is {wanted}, not {compact(fact)}")


def _check_code(code, at):
    has_path, has_lines = ((text_of(code, it) or "").strip() for it in ("path", "lines"))
    # Lines given with the path they are from need the number of the first one, for the link.
    is_given = isinstance(code.get("code"), list) and code["code"] and (not has_path or "from" in code)
    if (not has_path or "code" in code) if has_lines else not is_given:
        raise Problem(
            f'{at}: write the path of the code and its lines, such as "75-77", or the lines themselves in code'
        )


def _check_rows(table, at):
    for key in ("columns", "rows"):
        if not isinstance(table[key], list):
            raise Problem(f"{at}.{key}: a list goes here")
    columns = len(table["columns"])
    for index, row in enumerate(table["rows"]):
        cells = len(row) if isinstance(row, list) else "no"
        if cells != columns:
            raise Problem(f"{at}.rows[{index}]: {cells} cells for {columns} columns")
