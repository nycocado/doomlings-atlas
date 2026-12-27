"""Which saved images a PR changed, and which of their differences are one and the same change."""

import itertools
import re
from collections import Counter
from dataclasses import dataclass, replace
from enum import Enum

import numpy as np

from difference import Difference, Kind, differences
from raster import Box, Raster, Size


@dataclass(frozen=True)
class Version:
    """A saved image at the base and at the head of a PR. It has no path and no content where it doesn't exist."""

    before_path: str | None
    after_path: str | None
    before: bytes | None
    after: bytes | None

    @property
    def path(self):
        return self.after_path or self.before_path


class Status(Enum):
    CHANGED = "changed"
    NEW = "new"
    GONE = "gone"
    SAME = "with the same pixels"


@dataclass(frozen=True)
class Shot:
    """One saved image that the PR touched, [variant] being its theme or font scale."""

    screen: str
    variant: str
    status: Status
    path: str
    renamed_from: str | None = None
    before: Size | None = None
    after: Size | None = None

    @property
    def before_file(self):
        return self._file("before")

    @property
    def after_file(self):
        return self._file("")

    @property
    def files(self):
        return [self.before_file, self.after_file]

    @property
    def only_file(self):
        """The file of an image that is only on one side."""
        return self.before_file if self.status is Status.GONE else self.after_file

    def _file(self, side):
        variant = re.sub("[^A-Za-z0-9]+", "-", self.variant.replace("%", ""))
        parts = (it.strip("-") for it in (self.screen, variant, side))
        return f"images/{'-'.join(filter(None, parts))}.png"


@dataclass(frozen=True)
class Place:
    """Where a change is in one of the images it shows in, by the position of that image in Comparison.shots."""

    shot: int
    difference: Difference


@dataclass(frozen=True)
class Change:
    """One change, however many images show it. It is shown on [screen]; its [places] are in every image that has it."""

    id: str
    screen: str
    places: list[Place]

    @property
    def kind(self):
        return self.places[0].difference.kind


@dataclass(frozen=True)
class Screen:
    """The light, dark and 200% images of a preview, with the [changes] shown on it, by id."""

    name: str
    shots: list[int]
    changes: list[str]
    unchanged: list[str]


@dataclass(frozen=True)
class Comparison:
    shots: list[Shot]
    changes: list[Change]
    screens: list[Screen]
    base: str = ""
    head: str = ""
    pr: int | None = None
    # While the next comparison takes its place: its images may already be those of the next one.
    unfinished: bool = False

    def change(self, id):
        return next(it for it in self.changes if it.id == id)

    def shots_of(self, screen):
        return [self.shots[it] for it in screen.shots]

    def also_in(self, change):
        """The other screens that have [change]."""
        names = {self.shots[it.shot].screen for it in change.places} - {change.screen}
        return [it for it in self.screens if it.name in names]

    def changes_in(self, screen):
        """The changes [screen] has, wherever they are shown."""
        return [it for it in self.changes if any(place.shot in screen.shots for place in it.places)]

    def alone(self, screen):
        """The images of [screen] that exist only before or only after, which no change shows."""
        return [it for it in self.shots_of(screen) if it.status in (Status.NEW, Status.GONE)]

    def is_shown(self, screen):
        """Whether the page has a place for [screen] itself. The others are named where their changes are shown."""
        return bool(screen.changes or self.alone(screen))


@dataclass(frozen=True)
class ShotName:
    """What the file name of a saved image says: `<Preview>Screenshot[_<name of the preview>]_<hash>_<index>.png`."""

    screen: str
    variant: str

    @staticmethod
    def of(path):
        file = path.rpartition("/")[2]
        match = re.fullmatch(r"(.+?)(?:Screenshot)?(?:_([^_]+))?_[0-9a-f]+_([0-9]+)\.png", file)
        if not match:
            return ShotName(file.removesuffix(".png"), "")
        preview, name, index = match.groups()
        large = "FontScale200"
        variant = ("200%" if large in preview else "", (name or "").lower(), "" if index == "0" else f"#{index}")
        return ShotName(preview.replace(large, ""), " ".join(filter(None, variant)))


def _variant_order(variant):
    known = ["", "light", "dark", "200%"]
    return known.index(variant) if variant in known else len(known), variant


def _folder(path):
    return path.rpartition("/")[0]


def pairs(before, after, renames):
    """Which image before is which one after. The hash of a file name changes with the parameters of the preview, so
    the rest of the name decides first, and then what git takes for a rename."""
    left = list(after)

    def key(path):
        return _folder(path), ShotName.of(path)

    def taken(path):
        if path in left:
            left.remove(path)
            return path
        return None

    paired = {it: taken(it) or taken(next((new for new in left if key(new) == key(it)), None)) for it in before}
    return [(old, new or taken(renames.get(old))) for old, new in paired.items()] + [(None, it) for it in left]


def compare(versions, unchanged=()):
    """Compares every image and joins what is the same change. [unchanged] are the paths the PR didn't touch."""
    names = _names([it.path for it in versions] + list(unchanged))
    looked = [_look(it, names) for it in versions]
    looked.sort(key=lambda it: (it.shot.screen, _variant_order(it.shot.variant)))
    looked = _with_own_files(looked)
    shots = [it.shot for it in looked]
    groups = _groups(looked)
    taken = set()
    changes = []
    for screen, seen in zip(_homes(groups, shots), groups, strict=True):
        places = sorted(seen, key=lambda it: (shots[it.shot].screen != screen, it.shot))
        id = _id(screen, places[0], taken)
        changes.append(Change(id, screen, [Place(it.shot, it.difference) for it in places]))
    changes.sort(key=lambda it: (it.screen, it.kind.value, it.places[0].difference.place.y))
    screens = [
        Screen(
            name,
            [at for at, it in enumerate(shots) if it.screen == name],
            [it.id for it in changes if it.screen == name],
            sorted((names[it].variant for it in unchanged if names[it].screen == name), key=_variant_order),
        )
        for name in dict.fromkeys(it.screen for it in shots)
    ]
    return Comparison(shots, changes, screens)


def _names(paths):
    """The name of each saved image, with as much of its folders as tells apart the previews with the same name."""
    names = {it: ShotName.of(it) for it in paths}
    folders = {}
    for path, name in names.items():
        folders.setdefault(name.screen, {})[tuple(_folder(path).split("/"))] = None

    def last(folder, depth):
        return folder[max(0, len(folder) - depth) :]

    def depth_of(all):
        """How many folders, from the last one up, go in the name: none when only one has it."""
        deepest = max(map(len, all))
        return next(it for it in range(deepest + 1) if it == deepest or len({last(own, it) for own in all}) == len(all))

    depths = {screen: depth_of(all) for screen, all in folders.items()}
    return {
        path: replace(name, screen=".".join([*last(_folder(path).split("/"), depths[name.screen]), name.screen]))
        for path, name in names.items()
    }


@dataclass(frozen=True)
class _Looked:
    """An image with its differences, each with what its pixels look like."""

    shot: Shot
    differences: list


def _with_own_files(looked):
    """Numbers the variants that only the hash in the name of their files tells apart, or one would replace the
    other, as two names that differ only in case do on Windows and macOS."""
    taken = set()
    found = []
    for it in looked:
        shot = it.shot
        for number in itertools.count(2):
            if taken.isdisjoint(map(str.lower, shot.files)):
                break
            shot = replace(it.shot, variant=f"{it.shot.variant} ({number})".strip())
        taken.update(map(str.lower, shot.files))
        found.append(replace(it, shot=shot))
    return found


def _look(version, names):
    name = names[version.path]
    before = Raster.read(version.before, version.before_path) if version.before_path else None
    after = Raster.read(version.after, version.after_path) if version.after_path else None
    found = []
    if before is None:
        status = Status.NEW
    elif after is None:
        status = Status.GONE
    elif np.array_equal(before.pixels, after.pixels):
        status = Status.SAME
    else:
        status = Status.CHANGED
        found = [(it, _Look.of(it, before, after)) for it in differences(before, after)]
    renamed = None
    if before and after and ShotName.of(version.before_path) != ShotName.of(version.path):
        renamed = ShotName.of(version.before_path).screen
    shot = Shot(name.screen, name.variant, status, version.path, renamed, before and before.size, after and after.size)
    return _Looked(shot, found)


# A change is compared by the mean colors of a grid of cells, which are near when they are at most this far apart:
# enough for the same icon drawn half a pixel aside.
GRID = 12
NEAR = 40


@dataclass(frozen=True, eq=False)
class _Look:
    """The pixels a difference changed, and how."""

    difference: Difference
    before: np.ndarray
    after: np.ndarray
    exact: int

    @staticmethod
    def of(difference, before, after):
        old, old_exact = _print(difference.before, before, after, difference.after)
        new, new_exact = _print(difference.after, after, before, difference.before)
        return _Look(difference, old, new, old_exact * 31 + new_exact)

    def is_like(self, other):
        one, two = self.difference, other.difference
        if one.kind is not two.kind:
            return False
        if one.kind is Kind.MOVED:
            return one.by == two.by and abs(one.place.y - two.place.y) <= 4
        return (
            _is_same_size(one.before, two.before)
            and _is_same_size(one.after, two.after)
            and bool((np.abs(self.before - other.before) <= NEAR).all())
            and bool((np.abs(self.after - other.after) <= NEAR).all())
        )


def _is_same_size(a, b):
    if a is None or b is None:
        return a is b
    return abs(a.width - b.width) <= 2 and abs(a.height - b.height) <= 2


def _print(box, image, other, other_box):
    """The mean color of each cell of [box], counting only what differs, as around it there may be another screen, and
    a number that is another one for any other pixels."""
    if box is None:
        return np.zeros((3, GRID * GRID), np.float32), 0
    y, x = np.mgrid[: box.height, : box.width]
    cell = y * GRID // box.height * GRID + x * GRID // box.width
    counts = np.bincount(cell.ravel(), minlength=GRID * GRID)
    pixels = image.part(box)
    differs = pixels >= 0
    if other_box:
        differs &= pixels != other.part(Box(other_box.x, other_box.y, box.width, box.height))
    x, y, cell, pixels = (it[differs] for it in (x, y, cell, pixels))
    # From 1, so black that differs isn't taken for nothing that does.
    sums = [np.bincount(cell, 1 + (pixels >> it & 0xFF), GRID * GRID) for it in (0, 8, 16)]
    # The hash of the pixels in order, times 31 for each number: with it are made the ids of the changes, which are in
    # the texts already written.
    powers = np.ones(len(pixels), np.uint32)
    powers[1:] = 31**3
    powers = np.cumprod(powers, dtype=np.uint32)[::-1]
    exact = ((x * 31 + y) * 31 + pixels).astype(np.uint32) * powers
    return (np.array(sums) / np.maximum(counts, 1)).astype(np.float32), int(exact.sum(dtype=np.uint32))


@dataclass(frozen=True, eq=False)
class _Seen:
    """A difference of one image, with what its pixels look like, which tells the same change in two screens."""

    shot: int
    difference: Difference
    look: _Look


def _groups(looked):
    """The differences of all the images, those that are the same change together."""
    seen = [_Seen(shot, *it) for shot, image in enumerate(looked) for it in image.differences]
    group_of = {it: [it] for it in seen}
    order = {it: at for at, it in enumerate(seen)}

    def join(one, other):
        if group_of[one] is group_of[other]:
            return
        # An image has a change only once.
        first, second = sorted((group_of[one], group_of[other]), key=lambda it: min(map(order.get, it)))
        if {it.shot for it in first} & {it.shot for it in second}:
            return
        first += second
        for it in second:
            group_of[it] = first

    # The same screen in another theme or font scale.
    screens = {}
    for it in seen:
        screens.setdefault(looked[it.shot].shot.screen, {}).setdefault(it.shot, []).append(it)
    for images in screens.values():
        for first, second in itertools.combinations(images.values(), 2):
            for pair in _same_in_variants(first, second):
                join(*pair)
    # The same pixels in another screen. Where they are decides first, for a screen may have the same change twice.
    alike = [(one, other) for one, other in itertools.combinations(seen, 2) if one.look.is_like(other.look)]
    alike.sort(key=lambda it: not it[0].difference.place.is_near(it[1].difference.place, 4))
    for pair in alike:
        join(*pair)
    groups = {id(it): it for it in map(group_of.get, seen)}
    return [sorted(it, key=order.get) for it in groups.values()]


def _same_in_variants(first, second):
    left = list(second)
    alone = []
    for one in first:
        same = next(
            (it for it in left if _is_same_place(one.difference, it.difference) or one.look.is_like(it.look)), None
        )
        if same:
            left.remove(same)
            yield one, same
        else:
            alone.append(one)
    # Larger text puts the same changes elsewhere, in the same order.
    in_order = list(zip(alone, left, strict=False))
    if len(alone) == len(left) and all(_is_same_kind(a.difference, b.difference) for a, b in in_order):
        yield from in_order


def _is_same_place(a, b):
    one, other = a.place, b.place
    return a.kind is b.kind and (one.is_near(other, 4) or one.overlap(other) * 2 > (one | other).area)


def _is_same_kind(a, b):
    def alike(one, other):
        return max(one, other) <= min(one, other) * 3

    return a.kind is b.kind and alike(a.place.width, b.place.width) and alike(a.place.height, b.place.height)


def _homes(groups, shots):
    """The screen each group is shown on: first the one whose changes are seen in the most screens, so they stay
    together."""
    screens = [{shots[it.shot].screen for it in group} for group in groups]
    images = Counter(it.screen for it in shots)
    homes = {}
    while len(homes) < len(groups):
        left = {at: names for at, names in enumerate(screens) if at not in homes}

        def order(name):
            return -sum(len(it) for it in left.values() if name in it), -images[name], len(name), name

        best = min(set().union(*left.values()), key=order)
        homes.update({at: best for at, names in left.items() if best in names})
    return [homes[at] for at in range(len(groups))]


def _id(screen, seen, taken):
    """Made of what changed and where, so a later comparison gives the same change the same id, and another one
    another."""

    def said(value):
        return "null" if value is None else str(value)

    exact = (seen.look.exact + 2**31) % 2**32 - 2**31
    difference = seen.difference
    text = f"{said(difference.before)}, {said(difference.after)}, [{', '.join(map(str, difference.by))}], {exact}"
    number = 0
    for character in text:
        number = number * 31 + ord(character)
    for more in itertools.count():
        id = f"{screen}-{(number * 31 + more) % 2**32 >> 16:04x}"
        if id.lower() not in taken:
            taken.add(id.lower())
            return id
