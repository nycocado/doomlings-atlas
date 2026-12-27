"""The blocks a comparison becomes on its page: what changed, what is new, what is gone, and where each image went."""

import re

from comparison import Status
from crops import crop_around
from data import blanks, check_points, is_blank, text_of
from difference import Kind
from problem import Problem
from raster import around


class Texts:
    """The texts the agent wrote for a comparison, by the name of a screen or the id of a change, or of several."""

    def __init__(self, texts):
        self._texts = texts
        self._used = set()
        self.missing = []

    def screen(self, name):
        self._used.add(name)
        text = self._texts.get(name)
        screen = text if isinstance(text, dict) else {} if text is None else {"title": text}
        known = ("title", "text", "points", "full")
        for key in screen:
            if key not in known:
                raise Problem(f'texts.{name}: "{key}" is not one of {", ".join(known)}')
        if not (text_of(screen, "title") or "").strip():
            self.missing.append(f"{name}.title")
        if is_blank(screen.get("text")):
            self.missing.append(f"{name}.text")
        if "points" in screen:
            check_points(screen["points"], f"texts.{name}.points")
            self.missing += blanks(screen["points"], f"{name}.points")
        return screen

    def changes(self, ids):
        """The changes [ids] in the groups the texts give them, each with its text, None where there is none yet."""
        left = list(ids)
        found = []
        for id in ids:
            if id not in left:
                continue
            key = next((it for it in self._texts if id in it.split(" ")), id)
            group = key.split()
            for other in group:
                if other not in ids:
                    raise Problem(f'texts: "{key}" has {other}, which is not a change of the same screen')
            left = [it for it in left if it not in group]
            self._used.add(key)
            text = self._texts.get(key)
            found.append((group, None if is_blank(text) else text))
        return found

    def in_order(self, screens):
        """The screens as the texts order them, the ones without a text last."""
        order = {name: at for at, name in enumerate(self._texts)}
        return sorted(screens, key=lambda it: order.get(it.name, len(order)))

    def unused(self):
        return [it for it in self._texts if it not in self._used]

    def written(self):
        """The names of the texts with words in them, and not only the empty ones compare leaves."""
        return [name for name, text in self._texts.items() if any(it.strip() for it in _strings(text, str))]


def _strings(value, kinds=(str, int, float)):
    if isinstance(value, dict | list):
        inner = value.values() if isinstance(value, dict) else value
        return [found for it in inner for found in _strings(it, kinds)]
    return [str(value)] if isinstance(value, kinds) else []


def _block(**fields):
    """The fields that are there."""
    return {key: value for key, value in fields.items() if value is not None}


def comparison_index(words):
    """The index of a page with a comparison. It lists the whole page, so it goes above what comes before the
    comparison."""
    return {"type": "index", "title": words.screens}


def comparison_blocks(comparison, texts, words):
    if not comparison.shots:
        return [{"type": "text", "text": words.nothing}]
    return _Drawing(comparison, texts, words).blocks()


class _Drawing:
    def __init__(self, comparison, texts, words):
        self.comparison = comparison
        self.texts = texts
        self.words = words
        self.titles = {}

    def blocks(self):
        words = self.words
        shown = [(it, self._kind_of(it)) for it in self.texts.in_order(self.comparison.screens)]
        changed = [it for it, kind in shown if kind is Status.CHANGED and self.comparison.is_shown(it)]
        items = [self._changed_item(it, self._described(it)) for it in changed]
        new = [(it, self._described(it)) for it, kind in shown if kind is Status.NEW]
        gone = [(it, self._described(it)) for it, kind in shown if kind is Status.GONE]
        whole = [it for it in new if "points" in it[1] or text_of(it[1], "full") == "true"]
        small = [it for it in new if it not in whole]
        blocks = []
        if items:
            blocks += [_section(words.changed, words.changed_hint), *items]
        if whole:
            blocks += [_section(words.new), *(self._new_item(*it) for it in whole)]
        if small:
            blocks += [_section(words.other_new if whole else words.new, words.new_hint), self._gallery(small)]
        if gone:
            blocks += [_section(words.gone, words.gone_hint), self._gallery(gone)]
        return [*blocks, self._every_image([it for it, _ in shown])]

    def _described(self, screen):
        text = self.texts.screen(screen.name)
        self.titles[screen.name] = _title(screen, text)
        return text

    def _kind_of(self, screen):
        """What a screen is for the page: changed too when it only has some more images, or some fewer."""
        statuses = {it.status for it in self.comparison.shots_of(screen)}
        return statuses.pop() if len(statuses) == 1 and not screen.unchanged else Status.CHANGED

    def _label(self, shot):
        return self.words.variant(shot.variant)

    def _changed_item(self, screen, described):
        comparison, words = self.comparison, self.words
        shots = comparison.shots_of(screen)
        # Without a change of its own, what changed in it is drawn on another screen.
        paired = [it for it in screen.shots if screen.changes and comparison.shots[it].status is Status.CHANGED]
        points = [
            self._change_point([comparison.change(it) for it in ids], text, paired)
            for ids, text in self.texts.changes(screen.changes)
        ]
        also = {id: [it.name for it in comparison.also_in(comparison.change(id))] for id in screen.changes}
        # Said once for the screens that have every change of this one.
        everywhere = [it for it in next(iter(also.values()), []) if all(it in names for names in also.values())]
        for point in points:
            names = dict.fromkeys(name for id in point["id"].split(" ") for name in also[id] if name not in everywhere)
            if names:
                said = point["text"] if isinstance(point["text"], list) else [point["text"]]
                point["text"] = [*said, f"{words.also}: {', '.join(names)}."]
        # A variant the screen didn't have before, or has no more, has nothing to be compared with.
        alone = [(it, self._alone_label(it)) for it in comparison.alone(screen)]
        if "points" in described and not alone:
            raise Problem(f"texts.{screen.name}.points: only for an image that is new or gone; a change has its id")
        blocks = []
        if paired:
            images = [
                {"label": self._label(it), "before": it.before_file, "after": it.after_file}
                for it in (comparison.shots[it] for it in paired)
            ]
            blocks.append({"type": "pair", "images": images, "points": points})
        if alone:
            images = [{"label": label, "src": it.only_file} for it, label in alone]
            labels = {it.variant: label for it, label in alone}
            blocks.append(_block(type="images", images=images, points=_points(described, labels)))
        facts = []
        if everywhere:
            facts.append([words.also, ", ".join(everywhere)])
        if not screen.changes and (changes := comparison.changes_in(screen)):
            facts.append([words.same_as, ", ".join(dict.fromkeys(f"[[{it.screen}]]" for it in changes))])
        if renamed := next((it.renamed_from for it in shots if it.renamed_from), None):
            facts.append([words.renamed, renamed])
        return _block(
            type="item",
            id=screen.name,
            title=self.titles[screen.name],
            chip={"text": words.chip_changed},
            source=screen.name,
            text=described.get("text"),
            facts=facts or None,
            blocks=blocks,
        )

    def _alone_label(self, shot):
        state = self.words.chip_new if shot.status is Status.NEW else self.words.chip_gone
        return " · ".join(filter(None, (self._label(shot), state)))

    def _change_point(self, changes, text, paired):
        """The point about [changes] on the images [paired], which are positions in the comparison."""
        ids = " ".join(it.id for it in changes)
        given = text if isinstance(text, dict) else {"text": text}
        said = given.get("text")
        if said is None or blanks(said):
            said = self._moved(changes)
        if said is None:
            self.texts.missing.append(ids)
        shots = [self.comparison.shots[it] for it in paired]
        places = [[it.difference for own in changes for it in own.places if it.shot == shot] for shot in paired]
        after = [around(it.after for it in own if it.after) for own in places]
        before = [around(it.before for it in own if it.before) for own in places]
        only = "after" if not any(before) else "before" if not any(after) else None
        crops = [(None, None)] * len(shots)
        if not all(it.kind is Kind.MOVED for it in changes):
            crops = [self._crops(*it, only) for it in zip(shots, before, after, strict=True)]
        crop_before, crop = ([_place(it) for it in side] for side in zip(*crops, strict=True))
        present = [self._label(shot) for shot, own in zip(shots, places, strict=True) if own]
        return _block(
            id=ids,
            text="" if said is None else said,
            doubt=given.get("doubt"),
            at=[_place(it) for it in after],
            atBefore=[_place(it) for it in before] if before != after else None,
            crop=crop,
            cropBefore=crop_before if crop_before != crop else None,
            only=only,
        ) | ({"in": ", ".join(present)} if len(present) < len(shots) else {})

    @staticmethod
    def _crops(shot, before, after, only):
        """What to enlarge of an image, before and after: both or, when the change is only after, the last one."""
        if not (before or after):
            return None, None
        new = crop_around(after or before, shot.before if only == "before" else shot.after)
        old = crop_around(before or after, shot.before)
        return (old, new) if new and (old or only == "after") else (None, None)

    def _moved(self, changes):
        """What to say of a move that nobody wrote about."""
        if any(it.kind is not Kind.MOVED for it in changes):
            return None
        by = [by for change in changes for it in change.places for by in it.difference.by]
        text = self.words.moved_down if by[0] > 0 else self.words.moved_up
        return text.format("/".join(map(str, sorted({abs(it) for it in by}))))

    def _new_item(self, screen, described):
        labels = {it.variant: self._label(it) for it in self.comparison.shots_of(screen)}
        images = _block(type="images", images=self._versions(screen), points=_points(described, labels))
        return _block(
            type="item",
            id=screen.name,
            title=self.titles[screen.name],
            chip={"text": self.words.chip_new, "tone": "on"},
            source=screen.name,
            text=described.get("text"),
            blocks=[images],
        )

    def _versions(self, screen):
        return [{"label": self._label(it), "src": it.only_file} for it in self.comparison.shots_of(screen)]

    def _gallery(self, screens):
        images = []
        for screen, described in screens:
            versions = self._versions(screen)
            images.append(
                _block(
                    id=screen.name,
                    title=self.titles[screen.name],
                    text=described.get("text"),
                    src=versions[0]["src"],
                    images=versions if len(versions) > 1 else None,
                )
            )
        return {"type": "gallery", "numbered": True, "images": images}

    def _every_image(self, screens):
        """One row for each screen, so every image the PR touched is somewhere on the page."""
        words, comparison = self.words, self.comparison
        titles = dict(zip((Status.CHANGED, Status.NEW, Status.GONE, Status.SAME), words.columns[2:], strict=True))
        columns = [it for it in titles if any(shot.status is it for shot in comparison.shots)]

        def counts(shots):
            return [str(sum(it.status is status for it in shots)) for status in columns]

        rows = []
        for screen in screens:
            own = [screen.name] if screen.name in self.titles else []
            homes = dict.fromkeys(own + [it.screen for it in comparison.changes_in(screen)])
            title = self.titles.get(screen.name, screen.name)
            rows.append([title, ", ".join(f"[[{it}]]" for it in homes), *counts(comparison.shots_of(screen))])
        rows.append(["**Total**", "", *counts(comparison.shots)])
        return {
            "type": "table",
            "title": words.all,
            "columns": [*words.columns[:2], *(titles[it] for it in columns)],
            "rows": rows,
        }


def _section(title, hint=None):
    return _block(type="section", title=title, text=hint)


def _title(screen, described):
    title = text_of(described, "title")
    return title if title and title.strip() else screen.name


def _place(box):
    return box and [box.x, box.y, box.width, box.height]


def _points(described, labels):
    """The points written for a screen. They name an image as compare does, and [labels] has what the page calls it."""
    if "points" not in described:
        return None
    return [
        {**it, "image": labels[text_of(it, "image")]} if text_of(it, "image") in labels else it
        for it in described["points"]
    ]


def unaccounted(comparison, blocks):
    """The images of the comparison that [blocks] leave out. One that changed is drawn with its change, or its screen is
    named there when another one shows it; one that came or went is drawn; and naming its screen is enough for equal
    pixels."""
    others = [it for it in blocks if it["type"] != "table"]
    drawn = {text for it in others for text in _strings(it)}
    items = {text_of(it, "source"): it for it in others}

    def name(block, screen):
        named = re.compile(rf"(?<![\w.]){re.escape(screen.name)}(?!\w)", re.ASCII)
        return any(named.search(it) for it in _strings(block))

    def is_named(screen, position):
        status = comparison.shots[position].status
        if status is Status.CHANGED:
            homes = [it.screen for it in comparison.changes if any(own.shot == position for own in it.places)]
            return not screen.changes and all(name(items.get(it), screen) for it in homes)
        return status is Status.SAME and name(blocks, screen)

    left = []
    for screen in comparison.screens:
        for position in screen.shots:
            if not is_named(screen, position):
                shot = comparison.shots[position]
                files = [shot.before_file] * bool(shot.before) + [shot.after_file] * bool(shot.after)
                left += [it for it in files if it not in drawn]
    return left
