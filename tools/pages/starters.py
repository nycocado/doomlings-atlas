"""The data a page starts from, every "" being a text to write."""

import re

from problem import Problem
from words import Words

# Not 2026-12-25-audit nor 20261225-audit, which start with a date.
NUMBERED = re.compile(r"(?![0-9]{4}-[0-9]{2}-[0-9]{2})([0-9]{1,6})(?:-(.+))?")


def starter(kind, page, commit, language):
    """[page] is the number of its ticket or PR, alone or with something after it that tells it from another page of the
    same one, or a name when there is no number."""
    words = Words.of(language)
    if kind not in words.kinds:
        raise Problem(f"no kind of page called {kind}, only mockup and report; compare starts a before and after")
    data = {"lang": language, "kind": kind, "title": ""}
    if match := NUMBERED.fullmatch(page):
        number, rest = match.groups()
        data["source"] = {"kind": "PR" if kind == "before-after" else "Ticket", "number": int(number)}
        if rest:
            data["name"] = f"#{number} {words.kinds[kind].lower()} {rest.replace('-', ' ')}"
    if commit:
        data["commit"] = commit[:7]
    empty = {"title": "", "text": ""}
    return {**data, "summary": empty, "decision": empty, "blocks": _blocks(kind, words)}


def _blocks(kind, words):
    if kind == "before-after":
        return [{"type": "comparison"}, _note(words.not_shown)]
    if kind == "mockup":
        images = [{"label": it, "src": ""} for it in (words.light, words.dark)]
        blocks = [{"type": "images", "images": images}]
        return [_index(words.screens), {"type": "item", "title": "", "text": "", "blocks": blocks}]
    code = {"type": "code", "path": "", "lines": "", "note": ""}
    return [
        _index(words.findings),
        {"type": "section", "title": ""},
        {"type": "item", "card": True, "tone": "bad", "title": "", "text": "", "beside": [code]},
        _note(words.not_checked),
    ]


def _index(title):
    return {"type": "index", "title": title}


def _note(title):
    return {"type": "note", "title": title, "list": [""]}
