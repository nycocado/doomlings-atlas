"""What is different between two versions of an image, and where."""

from dataclasses import dataclass
from enum import Enum

import numpy as np

from raster import OUTSIDE, Box, around

# Pixels apart at which two differences are still one change: less than the space between two icons of the dock, more
# than the space between two words or two lines of a text.
TOGETHER = 24
CELL = 8

# The least that has to match, in rows unlike each other, to say that a part of the screen moved: the rows between two
# lines of a text all look the same, and match anywhere.
MOVED_ROWS = 12

# What jumping to other rows costs, in equal rows: without it, rows all alike match across half the screen.
JUMP = 8


class Kind(Enum):
    CHANGED = 0
    MOVED = 1


@dataclass(frozen=True)
class Difference:
    """One difference between two versions of an image.

    [before] and [after] are its place in each; one of them is None when the change is only in the other. For a move,
    [by] has how many pixels down each part went, and [edge] is what came into view or went out of it at the end of
    what moved.
    """

    kind: Kind
    before: Box | None
    after: Box | None
    by: tuple[int, ...] = ()
    edge: Box | None = None

    @property
    def place(self):
        return self.after or self.before


def differences(before, after):
    """Every difference between two versions of an image, from top to bottom, with the move last."""
    columns = _differing_columns(before, after)
    if not columns:
        return []
    whole = _Alignment(before, after, columns[0][0], columns[-1][1])
    bands = [_Alignment(before, after, *it) for it in columns] if len(columns) > 1 else []
    # Side by side, a pane can move while the other stays: only then do its columns explain more by themselves.
    apart = any(it.moves for it in bands) and sum(it.unexplained for it in bands) < whole.unexplained * 0.7
    found = [it for alignment in (bands if apart else [whole]) for it in alignment.differences()]
    changes = [it for it in found if it.kind is Kind.CHANGED]
    changes.sort(key=lambda it: (it.place.y, it.place.x))
    moves = [it for it in found if it.kind is Kind.MOVED]
    if moves:
        changes.append(
            _move(
                [(it.before, it.after) for it in moves], [by for it in moves for by in it.by], [it.edge for it in moves]
            )
        )
    if changes:
        return changes
    everywhere = Box(whole.left, 0, whole.width, after.height)
    return [Difference(Kind.CHANGED, everywhere, everywhere)]


def _move(places, by, edges):
    before, after = zip(*places, strict=True)
    return Difference(Kind.MOVED, around(before), around(after), tuple(dict.fromkeys(by)), around(filter(None, edges)))


def _differing_columns(before, after):
    """The runs of columns with a difference, as (first, last), split where at least TOGETHER columns are equal."""
    width, height = max(before.width, after.width), max(before.height, after.height)
    if before.size == after.size:
        differs = before.pixels != after.pixels
    else:
        whole = Box(0, 0, width, height)
        differs = before.part(whole) != after.part(whole)
    runs = []
    for x in np.flatnonzero(differs.any(axis=0)).tolist():
        if runs and x - runs[-1][1] <= TOGETHER:
            runs[-1] = (runs[-1][0], x)
        else:
            runs.append((x, x))
    return runs


def _rows_at(pixels, rows):
    """The [rows] of [pixels], full of OUTSIDE where there is no such row."""
    exists = (rows >= 0) & (rows < len(pixels))
    found = np.full((len(rows), pixels.shape[1]), OUTSIDE, np.int64)
    found[exists] = pixels[rows[exists]]
    return found


@dataclass(frozen=True)
class _Run:
    """Rows equal in both images: [length] rows from [before] in one and from [after] in the other."""

    before: int
    after: int
    length: int

    @property
    def offset(self):
        return self.after - self.before


@dataclass(frozen=True)
class _Gap:
    """The rows between two runs, which have no equal in the other image."""

    before: range
    after: range
    previous: _Run | None
    next: _Run | None

    @property
    def is_same_length(self):
        return len(self.before) == len(self.after)


@dataclass
class _Version:
    """One of the two images, between the columns of an alignment. [loose] are the rows from the first part that moved
    on that didn't move with it: a bar over a list breaks the rows of the list on both its sides, and where the list is
    plain they match as if it had stayed."""

    pixels: np.ndarray
    paper: int
    loose: np.ndarray

    @staticmethod
    def of(raster, left, right):
        pixels = raster.part(Box(left, 0, right - left + 1, raster.height))
        return _Version(pixels, raster.paper, np.zeros(raster.height, bool))

    def loosen(self, moved):
        """Marks the loose rows, [moved] being the first one and the length of each part that moved."""
        if moved:
            self.loose[moved[0][0] :] = True
            for first, length in moved:
                self.loose[first : first + length] = False

    def is_loose(self, rows):
        exists = (rows >= 0) & (rows < len(self.loose))
        return exists & self.loose[np.where(exists, rows, 0)]


class _Alignment:
    """The two images, some columns only, with the rows of one matched to the rows of the other."""

    def __init__(self, before, after, left, right):
        self.left = left
        self.width = right - left + 1
        self.before = _Version.of(before, left, right)
        self.after = _Version.of(after, left, right)
        self.is_drawn = (self.after.pixels != self.after.paper).any(axis=1)
        self.runs = self._matched_runs()
        self.moved = [it for it in self.runs if it.offset]
        self.before.loosen([(it.before, it.length) for it in self.moved])
        self.after.loosen([(it.after, it.length) for it in self.moved])
        self.unexplained = 0
        self.edges = []
        self.blocks = []
        self.pixels = []
        for gap in self._gaps():
            self._explain(gap)

    @property
    def moves(self):
        return bool(self.moved)

    def differences(self):
        found = [Difference(Kind.CHANGED, *it) for it in _clusters(self.pixels) + self.blocks]
        places = [it for it in map(self._drawn_part, self.moved) if it]
        if places:
            found.append(_move(places, [it.offset for it in self.moved], [around(self.edges)]))
        return found

    def _drawn_part(self, run):
        """The place of a run in both images, without the empty rows at its ends."""
        drawn = np.flatnonzero(self.is_drawn[run.after : run.after + run.length]).tolist()
        if not drawn:
            return None
        box = Box(self.left, run.after + drawn[0], self.width, drawn[-1] - drawn[0] + 1)
        return box.down(-run.offset), box

    def _matched_runs(self):
        numbers = {}
        old, new = (
            np.array([numbers.setdefault(row.tobytes(), len(numbers)) for row in it.pixels])
            for it in (self.before, self.after)
        )
        runs = []
        for before, after in _common_rows(old, new):
            last = runs[-1] if runs else None
            if last and (last.before + last.length, last.after + last.length) == (before, after):
                runs[-1] = _Run(last.before, last.after, last.length + 1)
            else:
                runs.append(_Run(before, after, 1))

        def drawn_rows(run):
            rows = slice(run.after, run.after + run.length)
            return len(np.unique(new[rows][self.is_drawn[rows]]))

        # A few equal rows far from their place are a coincidence, such as the space between two lines of a text.
        return [it for it in runs if it.offset == 0 or drawn_rows(it) >= MOVED_ROWS]

    def _gaps(self):
        gaps = []
        for previous, following in zip([None, *self.runs], [*self.runs, None], strict=True):
            before = range(
                previous.before + previous.length if previous else 0,
                following.before if following else len(self.before.pixels),
            )
            after = range(
                previous.after + previous.length if previous else 0,
                following.after if following else len(self.after.pixels),
            )
            if before or after:
                gaps.append(_Gap(before, after, previous, following))
        return gaps

    def _explain(self, gap):
        """Finds what changed in the rows of [gap], which are all that isn't equal or moved as a whole."""
        # Rows of something that stays, over a part that moves, match where they are: what moved goes on after them.
        above = [it for it in self.moved if it.after < gap.after.start]
        moved = gap.previous if gap.previous and gap.previous.offset else above[-1] if above else None
        leading = moved or gap.previous or gap.next
        offset = leading.offset if leading else 0
        next_offset = gap.next.offset if gap.next else None
        # What stays over a part that moves, such as the dock over a list, breaks its rows: there each pixel is
        # looked up both where it was and where it moved to, among the rows that didn't move.
        offsets = {offset, offset if next_offset is None else next_offset, 0}
        # At the end of what moved, what the edge of the screen or something that stays now hides or uncovers.
        ends = gap.previous is not None and offset != 0 and next_offset != offset

        came, came_in = self._unmatched(self.after, gap.after, self.before, gap.before, offset, offsets, ends)
        backwards = {-it for it in offsets}
        went, went_out = self._unmatched(self.before, gap.before, self.after, gap.after, -offset, backwards, ends)
        if offset == 0 and gap.is_same_length and not next_offset:
            # Nothing moved around it: the same pixels differ in both.
            went[:] = False
        self.edges += [it for it in (self._box(came_in, gap.after.start), self._box(went_out, gap.before.start)) if it]
        found = int(came.sum() + went.sum())
        self.unexplained += found
        if gap.is_same_length:
            for mask, first in ((came, gap.after.start), (went, gap.before.start + offset)):
                y, x = np.nonzero(mask)
                self.pixels.append((x + self.left, y + first, offset))
        elif found:
            # A block that grew, shrank, came or went is one change, whatever the pieces it is made of.
            self.blocks.append((self._box(went, gap.before.start), self._box(came, gap.after.start)))
        elif self._is_cause(gap):
            rows = [Box(self.left, it.start, self.width, len(it)) if it else None for it in (gap.before, gap.after)]
            self.blocks.append(tuple(rows))

    @staticmethod
    def _unmatched(version, own_rows, other, other_rows, offset, offsets, ends):
        """The pixels in [own_rows] of [version] that aren't in [other], any of [offsets] rows up, as two masks: what
        changed, and what the end of a move brought in or took away."""
        rows = np.arange(own_rows.start, own_rows.stop)
        pixels = version.pixels[own_rows.start : own_rows.stop]
        known = np.zeros(pixels.shape, bool)
        for by in offsets:
            source = rows - by
            may_match = ((source >= other_rows.start) & (source < other_rows.stop)) | other.is_loose(source)
            known |= may_match[:, None] & (_rows_at(other.pixels, source) == pixels)
        left = ~known
        if len(own_rows) != len(other_rows):
            left &= pixels != version.paper
        if not ends:
            return left, np.zeros_like(left)
        # Past the end of the other image, or under something that stayed where it is.
        source = rows - offset
        there = _rows_at(other.pixels, source)
        stayed = (other.is_loose(source) & version.is_loose(source))[:, None]
        over = (there == OUTSIDE) | (stayed & (there != other.paper) & (there == _rows_at(version.pixels, source)))
        return left & ~over, left & over

    def _box(self, mask, first_row):
        """The box around what is in [mask], whose first row is [first_row] of the image."""
        rows, columns = np.flatnonzero(mask.any(axis=1)), np.flatnonzero(mask.any(axis=0))
        if not len(rows):
            return None
        x, y = int(columns[0]), int(rows[0])
        return Box(self.left + x, first_row + y, int(columns[-1]) - x + 1, int(rows[-1]) - y + 1)

    def _is_cause(self, gap):
        """Whether the space that grew or shrank in [gap] moved what follows, instead of making up for a move."""
        if gap.next:
            return gap.next.offset != 0
        return len(self.before.pixels) != len(self.after.pixels)


def _common_rows(old, new):
    """The best list of rows that are in both images in the same order, as pairs of their positions.

    Handwritten because difflib looks only for the longest equal parts: it doesn't charge for a jump.
    """
    shortest = min(len(old), len(new))
    unequal = np.flatnonzero(old[:shortest] != new[:shortest])
    start = int(unequal[0]) if len(unequal) else shortest
    unequal = np.flatnonzero(old[::-1][: shortest - start] != new[::-1][: shortest - start])
    tail = int(unequal[0]) if len(unequal) else shortest - start
    rows, columns = len(old) - start - tail, len(new) - start - tail
    middle_old, middle_new = old[start : start + rows], new[start : start + columns]

    # The best score from row i of the old part and row j of the new one, right after a match and after a jump.
    going = np.zeros((rows + 1, columns + 1), np.int32)
    jumping = np.zeros((rows + 1, columns + 1), np.int32)
    match = np.zeros((rows + 1, columns + 1), np.int32)
    for i in range(rows - 1, -1, -1):
        match[i, :-1] = np.where(middle_new == middle_old[i], going[i + 1, 1:] + 1, 0)
        best = np.maximum(jumping[i + 1], match[i] - JUMP)
        jumping[i] = np.maximum.accumulate(best[::-1])[::-1]
        going[i] = np.maximum(jumping[i], match[i])

    middle = []
    i = j = 0
    follows = True
    while i < rows and j < columns:
        score = match[i, j]
        if score > 0 and score - (0 if follows else JUMP) >= jumping[i, j]:
            middle.append((start + i, start + j))
            i, j, follows = i + 1, j + 1, True
        else:
            follows = False
            if jumping[i + 1, j] >= jumping[i, j + 1]:
                i += 1
            else:
                j += 1
    ends = [(len(old) - it, len(new) - it) for it in range(tail, 0, -1)]
    return [(it, it) for it in range(start)] + middle + ends


def _clusters(pixels):
    """The boxes around the pixels that are TOGETHER or less apart, each as its place before and after.

    [pixels] are lists of their columns and rows after, with how many rows down they went.
    """
    cells = {}
    for x, y, offset in pixels:
        if not len(x):
            continue
        # Each cell once, in the order its first pixel comes, with the ends of the pixels in it.
        keys = (y // CELL) * (1 << 20) + x // CELL
        order = np.argsort(keys, kind="stable")
        starts = np.flatnonzero(np.diff(keys[order], prepend=keys[order[0]] - 1))
        ends = [
            end.reduceat(it[order], starts).tolist()
            for it, end in ((x, np.minimum), (y, np.minimum), (x, np.maximum), (y, np.maximum))
        ]
        first = order[starts]
        for at in np.argsort(first).tolist():
            left, top, right, bottom = (it[at] for it in ends)
            after = Box(left, top, right - left + 1, bottom - top + 1)
            cell = (left // CELL, top // CELL)
            before = after.down(-offset)
            if cell in cells:
                before, after = before | cells[cell][0], after | cells[cell][1]
            cells[cell] = (before, after)
    reach = range(-TOGETHER // CELL, TOGETHER // CELL + 1)
    near = [(dx, dy) for dx in reach for dy in reach]
    found = []
    while cells:
        first = next(iter(cells))
        parts = [cells.pop(first)]
        waiting = [first]
        while waiting:
            x, y = waiting.pop()
            for dx, dy in near:
                part = cells.pop((x + dx, y + dy), None)
                if part:
                    parts.append(part)
                    waiting.append((x + dx, y + dy))
        found.append(tuple(around(it) for it in zip(*parts, strict=True)))
    return found
