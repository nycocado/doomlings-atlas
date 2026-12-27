"""Makes a page from its data: the folder with what the template draws, which is what gets published."""

import hashlib
import json
import os
import posixpath
import re
from collections import Counter
from collections.abc import Callable
from dataclasses import dataclass
from datetime import date
from html import escape
from pathlib import Path, PureWindowsPath

from comparison_blocks import Texts, comparison_blocks, comparison_index, unaccounted
from crops import crop_around
from data import DATA, blanks, check, compact, read_data, text_of
from files import write_whole
from folder import read_comparison
from number_places import Mark, number_places
from problem import Problem
from raster import Box, Raster
from words import Words

# What a mockup was drawn from, published with its page for whoever builds the screen.
DRAWING = "drawing"
PUBLISHED = "published.json"


@dataclass(frozen=True)
class Source:
    """What a page is built from, besides its own folder: the repository's files, its address and its files at a
    commit, read(commit, path)."""

    root: Path
    url: str
    read: Callable[[str, str], str]


@dataclass(frozen=True)
class Built:
    """What a build did.

    [missing] is what still has no text, [to_publish] and [to_remove] are how the page differs from the one last
    published, and [numbers] says which number has each thing that has an id. [leaves_comparison_out] when the folder has
    a comparison and the page no block for it.
    """

    missing: list[str]
    to_publish: list[str]
    to_remove: list[str]
    numbers: dict[str, str]
    leaves_comparison_out: bool


def build(folder, source):
    """Makes the folder `page` of [folder] from its page.json, its images and, if it has one, its comparison."""
    data = read_data(folder / DATA)
    check(data)
    # Only what is missing has a default: what is there and empty is still to write.
    language = _given(text_of(data, "lang"), "pt-BR")
    words = Words.of(language)
    comparison = read_comparison(folder)
    if comparison and comparison.unfinished:
        raise Problem("the last compare stopped before its end: run compare again")
    texts = Texts(data.get("texts", {}))
    blocks = _with_comparison(data, comparison, texts, words)
    commit = _given(text_of(data, "commit"), comparison.head if comparison else None)
    if commit is None:
        raise Problem('"commit" is missing')

    site = _Site(folder, folder / "page")
    preparation = _Preparation(site, commit, source.read)
    kind = text_of(data, "kind") or ""
    kind = words.kinds.get(kind, kind)
    drawn = {key: it for key, it in data.items() if key not in ("texts", "name", "description")}
    if not data.get("source"):
        drawn.pop("source", None)
    drawn |= {
        "lang": language,
        "kind": kind,
        "repo": source.url,
        "commit": commit[:7],
        "date": _given(text_of(data, "date"), words.date(date.today())),
        "blocks": preparation.blocks(blocks),
    }
    if "blocks" in data["summary"]:
        drawn["summary"] = {**data["summary"], "blocks": preparation.blocks(data["summary"]["blocks"])}
    text = f"window.PAGE = {compact(_resolved(drawn, preparation.numbers))};\n"
    _check_paths("the data", text.encode())
    site.write("data.js", text.encode())

    drawing = [it for it in _files_in(folder) if it.startswith(f"{DRAWING}/")]
    for path in drawing:
        content = (folder / path).read_bytes()
        _check_paths(path, content)
        site.write(path, content)
    is_drawn = data["kind"] != "mockup" or any(it.endswith(".html") for it in drawing)

    title = (
        f"#{text_of(data['source'], 'number')} {kind.lower()}" if data.get("source") else text_of(data, "title") or ""
    )
    _write_template(
        site,
        source.root,
        lang=language,
        title=_given(text_of(data, "name"), title),
        description=_given(text_of(data, "description"), f"{kind}: {text_of(data, 'title')}"),
    )
    site.finish()

    now = _hashes(folder)
    before = _last_published(folder)
    missing = [] if "source" in data else ["source (the ticket or PR, or {} for none)"]
    if not is_drawn:
        missing.append(f"{DRAWING}/ (the HTML of the mockup, with its fonts and art)")
    missing += blanks({key: it for key, it in data.items() if key != "texts"}) + texts.missing
    return Built(
        missing,
        to_publish=[path for path, hash in now.items() if before.get(path) != hash],
        to_remove=[it for it in before if it not in now],
        numbers=preparation.numbers,
        leaves_comparison_out=comparison is not None and not is_compared(data),
    )


def _given(value, default):
    return default if value is None else value


def is_compared(data):
    """Whether the page has a block for its comparison."""
    blocks = data.get("blocks")
    return isinstance(blocks, list) and any(isinstance(it, dict) and it.get("type") == "comparison" for it in blocks)


def _with_comparison(data, comparison, texts, words):
    """The blocks of the page, with those of the comparison where its block is."""
    # A page may be written by hand beside a comparison, but nothing somebody wrote is left out in silence.
    if not is_compared(data):
        for name in texts.written():
            raise Problem(
                f'there is no comparison block on the page for the text of "{name}": '
                'add {"type": "comparison"} to its blocks, or remove the text'
            )
        return data["blocks"]
    if not comparison:
        raise Problem("there is a comparison block, but no comparison: run compare first")
    blocks = []
    for block in data["blocks"]:
        blocks += comparison_blocks(comparison, texts, words) if block["type"] == "comparison" else [block]
    if left := unaccounted(comparison, blocks):
        raise Problem(f"the page neither shows nor names {', '.join(left)}")
    for name in texts.unused():
        raise Problem(
            f'texts: nothing in the comparison is called "{name}" any more; look at the change again and move its text'
        )
    if comparison.shots and not _has_index(data["blocks"]) and not _has_index(data["summary"].get("blocks", [])):
        blocks.insert(0, comparison_index(words))
    return blocks


def _has_index(blocks):
    """Whether [blocks], or the blocks inside them, have an index."""
    return any(
        it["type"] == "index" or _has_index(it.get("blocks", [])) or _has_index(it.get("beside", [])) for it in blocks
    )


def _check_paths(name, content):
    home = str(Path.home())
    # As it is, as a text of JSON has it and as an address, which are only different on Windows.
    ways = (home, compact(home)[1:-1], Path.home().as_posix())
    text = content.decode(errors="replace").lower()
    if len(home) > 1 and any(it.lower() in text for it in ways):
        raise Problem(f"a path of this machine is in {name}: {home}")


def published(folder):
    """Notes that the page of [folder] was published as it is, which is what the next builds are compared with."""
    hashes = _hashes(folder)
    if not hashes:
        raise Problem(f"no page in {folder}: run build first")
    write_whole(folder / PUBLISHED, compact(hashes).encode())


def _last_published(folder):
    """The files of the page last published, as _hashes gives them."""
    file = folder / PUBLISHED
    if not file.is_file():
        return {}
    try:
        hashes = json.loads(file.read_bytes())
    except ValueError:
        hashes = None
    if not isinstance(hashes, dict):
        raise Problem(f"{file} is damaged: delete it, and build lists every file to publish")
    return hashes


def _files_in(folder):
    """The paths of the files in [folder], at any depth, in order, but those a system leaves by itself."""
    left = (".DS_Store", "Thumbs.db", "desktop.ini")
    names_in = os.walk(folder, followlinks=True)
    found = (Path(at, name) for at, _, names in names_in for name in names if name not in left)
    return sorted(it.relative_to(folder).as_posix() for it in found if it.is_file())


def _hashes(folder):
    """The files of the page by their path in it, each with the hash of what it holds."""
    page = folder / "page"
    return {it: hashlib.sha256((page / it).read_bytes()).hexdigest() for it in _files_in(page)}


class _Site:
    """The files of the page, written together at the end: the folder is left with only what this build made."""

    def __init__(self, origin, to):
        self.origin = origin
        self.to = to
        self.made = {}
        self.images = {}

    def write(self, name, content):
        self.made[name] = content

    def image(self, path):
        """Copies an image given by its path from the folder of the page's data, and says what it is called on the
        page."""
        if not path.strip():
            raise Problem("an image has no file yet: write its path, from page.json, in src")
        if "\\" in path and not PureWindowsPath(path).drive:
            raise Problem(f"{path}: write its folders with /")
        # C:a.png is of another folder too, though only on Windows.
        if path.startswith("/") or ".." in path.split("/") or PureWindowsPath(path).drive:
            raise Problem(f"{path}: an image goes beside page.json")
        file = self.origin / path
        if not file.is_file():
            raise Problem(f"no image at {path}")
        # Without the folder of the comparison's images, which only a file with the same name beside it could clash with.
        own = posixpath.normpath(path)
        name = f"img/{own.removeprefix('images/')}"
        # Windows and macOS take two names that only differ in case as one.
        other = self.images.setdefault(name.lower(), own)
        if other != own:
            raise Problem(f"{other} and {own} have the same name: change one")
        content = file.read_bytes()
        self.write(name, content)
        return name, Raster.read(content, path)

    def finish(self):
        # Before writing: where case makes no difference, a file keeps the old case of its name and would go after it.
        for path in _files_in(self.to):
            if path not in self.made:
                (self.to / path).unlink()
        for path, content in self.made.items():
            file = self.to / path
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_bytes(content)


def _write_template(site, root, **values):
    template = root / ".claude/skills/pages/template"
    html = (template / "index.html").read_text(encoding="utf-8")
    for key, value in values.items():
        html = html.replace(f"{{{{{key}}}}}", escape(value))
    site.write("index.html", html.encode())
    for file in ("page.js", "style.css"):
        site.write(file, (template / file).read_bytes())
    tokens = json.loads((root / "design/tokens.json").read_text(encoding="utf-8"))
    site.write("tokens.css", _css(tokens).encode())
    site.write("logo.svg", (root / "design/brand/logo/mark-dark.svg").read_bytes())
    for font in ("fredoka.ttf", "atkinson_hyperlegible_next.ttf"):
        site.write(f"fonts/{font}", (root / "app/src/main/res/font" / font).read_bytes())


def _css(tokens):
    """design/tokens.json as CSS variables. A color follows the theme by itself, and a style of text is one variable for
    `font` and one each for its size and its line height, for text that has them with another weight."""
    values = {}
    for group in ("color", "spacing", "radius", "stroke", "shadow"):
        for token in tokens[group]["tokens"]:
            value = token["value"]
            values[token["name"]] = _themed(**value) if isinstance(value, dict) else value
    values |= {f"font-{name}": family for name, family in tokens["type"]["families"].items()}
    for group in tokens["type"]["groups"]:
        for style in group["styles"]:
            name, size, line = style["name"], style["fontSize"], style["lineHeight"]
            values[name] = f"{style['fontWeight']} {size}/{line} var(--font-{group['family']})"
            values |= {f"{name}-size": size, f"{name}-line": line}
    return ":root {\n" + "".join(f"  --{name}: {value};\n" for name, value in values.items()) + "}\n"


def _themed(light, dark):
    """One value for both themes, which may only differ in the color they end with: the rest is a shadow's place."""
    place, _, light_color = light.rpartition(" ")
    dark_place, _, dark_color = dark.rpartition(" ")
    if place != dark_place:
        raise Problem(f"design/tokens.json: {light} and {dark} differ in more than color")
    return f"{place} light-dark({light_color}, {dark_color})".strip()


def _resolved(value, numbers):
    """Puts the number of what each `[[id]]` names in its place, but in lines of code, where brackets are code."""

    def number(match):
        id = match[1]
        if id not in numbers:
            raise Problem(f"[[{id}]] names nothing: no item, image or change has that id")
        return f"[[{numbers[id]}]]"

    if isinstance(value, dict):
        return {key: it if key == "code" else _resolved(it, numbers) for key, it in value.items()}
    if isinstance(value, list):
        return [_resolved(it, numbers) for it in value]
    return re.sub(r"\[\[([^\[\]]+)]]", number, value) if isinstance(value, str) else value


class _Preparation:
    """Turns the blocks of the data into what page.js draws: images, code, arrows and numbers in place."""

    def __init__(self, site, commit, read):
        self.site = site
        self.commit = commit
        self.read = read
        self.numbers = {}
        self.last = 0
        # How many points each item has so far, whatever blocks they are in; None for the points outside every item.
        self.lettered = Counter()

    def blocks(self, blocks, item=None):
        return [self._block(it, item) for it in blocks]

    def _block(self, block, item):
        match block["type"]:
            case "item":
                number = self._number(block)
                inner = {key: self.blocks(block[key], number) for key in ("blocks", "beside") if key in block}
                return {**_without(block, "id"), "number": number, **inner}
            case "images" | "pair" | "gallery":
                return self._pictures(block, item)
            case "code":
                return self._code(block)
            case "diagram":
                return _diagram(block)
        return block

    def _number(self, block):
        self.last += 1
        self._name(block, str(self.last))
        return self.last

    def _name(self, block, number):
        # A text over several changes is an id for each of them.
        for id in (text_of(block, "id") or "").split():
            if id in self.numbers:
                raise Problem(f"two things have the id {id}")
            self.numbers[id] = number

    def _pictures(self, block, item):
        is_numbered = text_of(block, "numbered") == "true"
        images = []
        versions = []
        for given in block["images"]:
            number = {"number": self._number(given)} if is_numbered else {}
            image, before, after = self._picture(given)
            images.append({**_without(image, "id"), **number})
            versions.append((before, after))
        if not images:
            raise Problem("a block of images has no image")
        drawn = {**block, "images": images, "size": images[0]["size"]}
        if "points" in block:
            points = []
            for point in block["points"]:
                id = f"{item or ''}{_letters(self.lettered[item])}"
                self.lettered[item] += 1
                self._name(point, id)
                points.append({**_marked(point, images, versions), "id": id})
            drawn["points"] = _with_number_places(points, versions)
        return drawn

    def _picture(self, given):
        """An image as the page has it, with what it holds before, in a pair, and after."""
        paths = {key: text_of(given, key) for key in ("src", "before", "after")}
        files = {key: self.site.image(path) for key, path in paths.items() if path is not None}
        if not files:
            raise Problem("an image has no src")
        shown = next(files[key][1] for key in ("src", "after", "before") if key in files)
        before = files["before"][1] if "before" in files else None
        image = {**given, **{key: name for key, (name, _) in files.items()}, "size": [shown.width, shown.height]}
        if before and before.size != shown.size:
            image["sizeBefore"] = [before.width, before.height]
        if "images" in given:
            image["images"] = [self._picture(it)[0] for it in given["images"]]
        return image, before, shown

    def _code(self, block):
        path, lines = text_of(block, "path"), text_of(block, "lines")
        if path is None or lines is None:
            return block
        if not self.commit.strip():
            raise Problem(f'"commit" is not written, and the lines of {path} are read at it')
        ends = [int(it) if it.strip().isdecimal() else 0 for it in lines.split("-")]
        first, last = ends[0], ends[-1]
        code = re.split("\r\n|\n|\r", self.read(self.commit, path).removesuffix("\n"))
        if not 1 <= first <= last <= len(code):
            raise Problem(f"{path} has {len(code)} lines, not {lines}")
        shown = code[first - 1 : last]
        indentation = min((len(it) - len(it.lstrip()) for it in shown if it.strip()), default=0)
        return {**_without(block, "lines"), "from": first, "code": [it[indentation:].rstrip() for it in shown]}


def _without(data, *keys):
    return {key: it for key, it in data.items() if key not in keys}


def _place(value, index, count):
    """The place a point has on the image [index] of [count]: the one it has on all of them, or its own."""
    if isinstance(value, list) and value and (value[0] is None or isinstance(value[0], list)):
        if len(value) != count:
            raise Problem(f"a point has {len(value)} places for {count} images: write null for an image without it")
        value = value[index]
    if not isinstance(value, list):
        return None
    box = Box.parse(",".join(map(compact, value)))
    if not box:
        raise Problem(f"a place is [x, y, width, height] in pixels of the image, not {compact(value)}")
    return box


def _listed(boxes):
    return [it and [it.x, it.y, it.width, it.height] for it in boxes]


def _with_number_places(points, versions):
    """The points with where each number goes on each image."""
    sides = []
    for image, (before, after) in enumerate(versions):
        marks = {}
        for index, point in enumerate(points):
            if point.get("image", image) != image:
                continue
            at = point.get("at")
            places = [(after, _place(at, image, len(versions)))]
            if before:
                places.append((before, _place(point.get("atBefore", at), image, len(versions))))
            places = [(raster, box) for raster, box in places if box]
            if places:
                marks[index] = Mark(places)
        sides.append(dict(zip(marks, number_places(list(marks.values())), strict=True)))
    return [
        {**point, "place": [it.get(index) for it in sides]} if "at" in point else point
        for index, point in enumerate(points)
    ]


def _marked(point, images, versions):
    """A point with its crop, which a mark on one image has and one repeated on every image asks for."""
    only = _image_index(text_of(point, "image"), images) if "image" in point else None
    added = {} if only is None else {"image": only}
    if "at" not in point:
        return {**point, **added}
    side = text_of(point, "only")

    def places(value):
        return [_place(value, it, len(images)) for it in range(len(images))]

    nowhere = [None] * len(images)
    new = nowhere if side == "before" else places(point["at"])
    old = nowhere if side == "after" else places(point.get("atBefore", point["at"]))
    crops, crops_before = [], []
    for index, (before, after) in enumerate(versions):
        now = then = None
        at, at_before = new[index] or old[index], old[index] or new[index]
        if at and only in (None, index):
            shown = before if side == "before" else after
            now = shown and crop_around(at, shown.size)
            then = before and crop_around(at_before, before.size)
        # Enlarged on one side only, there would be nothing to compare it with.
        if not now or (before and side is None and not then):
            now = then = None
        crops.append(now)
        crops_before.append(then)
    if side and any(before for before, _ in versions):
        added |= {"at": _listed(new), "atBefore": _listed(old)}
    asked = {"true": True, "false": False}.get(text_of(point, "crop"))
    wanted = asked if asked is not None else "crop" not in point and only is not None
    if wanted and any(crops):
        added["crop"] = _listed(crops)
        if side is None and any(then and then != now for now, then in zip(crops, crops_before, strict=True)):
            added["cropBefore"] = _listed(crops_before)
    return {**(point if asked is None else _without(point, "crop")), **added}


def _image_index(image, images):
    """The position of the image a point names by its label, or by the position itself."""
    for index, it in enumerate(images):
        if (text_of(it, "label") or "").lower() == image.lower():
            return index
    if image.isdecimal() and int(image) < len(images):
        return int(image)
    raise Problem(f"no image called {image}")


def _diagram(block):
    """Arrows written as `from -> to: text`, and a box for each name they use."""
    arrows = [it if isinstance(it, dict) else _arrow(it) for it in block["arrows"]]
    for arrow in arrows:
        if arrow["from"] == arrow["to"]:
            raise Problem(f"an arrow goes from {arrow['from']} to itself: say that in the box's note")
    boxes = [{"text": it["id"], **it} for it in block.get("boxes", [])]
    given = [it["id"] for it in boxes]
    named = dict.fromkeys(arrow[end] for arrow in arrows for end in ("from", "to"))
    boxes += [{"id": it, "text": it} for it in named if it not in given]
    return {**block, "arrows": arrows, "boxes": boxes}


def _arrow(text):
    ends, _, label = text.partition(": ")
    names = [it.strip() for it in ends.split("->")]
    if len(names) != 2 or not all(names):
        raise Problem(f'an arrow is "from -> to" or "from -> to: text", not "{text}"')
    arrow = dict(zip(("from", "to"), names, strict=True))
    return {**arrow, "text": label} if ": " in text else arrow


def _letters(index):
    """a, b, ..., z, aa, ab, ..."""
    return (_letters(index // 26 - 1) if index >= 26 else "") + "abcdefghijklmnopqrstuvwxyz"[index % 26]
