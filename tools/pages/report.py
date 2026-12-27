"""Everything a comparison found, for the agent that is about to look at it. Nothing is left out, however long."""

from collections import Counter

from comparison import Status
from difference import Kind
from folder import looked_at


def report(comparison, folder):
    counts = Counter(it.status for it in comparison.shots)
    said = ", ".join(f"{counts[it]} {it.value}" for it in Status if counts[it])
    lines = [
        f"{comparison.head[:7]} against {comparison.base[:7]}, in {folder}",
        f"{len(comparison.shots)} images: {said}",
        *_changed(comparison),
        *_covered(comparison),
        *_alone(comparison, Status.NEW, "NEW: open each image"),
        *_alone(comparison, Status.GONE, "GONE"),
    ]
    same = [it.after_file for it in comparison.shots if it.status is Status.SAME]
    if same:
        lines += ["", f"SAME PIXELS, only the file differs: {', '.join(same)}"]
    return "\n".join(lines)


def _changed(comparison):
    shown = [it for it in comparison.screens if it.changes]
    if shown:
        yield ""
        yield "CHANGED: open look/<id>.png of each change, before on the left and after on the right"
    for screen in shown:
        shots = comparison.shots_of(screen)
        line = f"{screen.name}: {_variants(it for it in shots if it.status is Status.CHANGED)}"
        if shots[0].renamed_from:
            line += f", was called {shots[0].renamed_from}"
        if screen.unchanged:
            line += f"; not changed: {', '.join(it or 'the plain one' for it in screen.unchanged)}"
        yield line
        last = ""
        for id in screen.changes:
            change = comparison.change(id)
            yield f"  {id}  {_places(change, comparison)}"
            also = ", ".join(
                f"{it.name} ({_variants(comparison.shots[own.shot] for own in change.places if own.shot in it.shots)})"
                for it in comparison.also_in(change)
            )
            if also:
                yield f"    also in {'the same ones' if also == last else also}"
            last = also


def _covered(comparison):
    """The screens whose changes are all shown on another one."""
    files = {}
    for screen in comparison.screens:
        if not screen.changes:
            for shot in comparison.shots_of(screen):
                if shot.status is Status.CHANGED:
                    files.setdefault(screen.name, []).append(shot.after_file)
    if files:
        yield ""
        yield "NOTHING OF THEIR OWN: the page only names them, under the change they share"
        yield "Each file has the one before beside it, ending in -before.png"
    for name, own in files.items():
        yield f"{name}: {', '.join(own)}"


def _alone(comparison, status, title):
    files = {
        screen.name: [it.only_file for it in comparison.shots_of(screen) if it.status is status]
        for screen in comparison.screens
    }
    if any(files.values()):
        yield ""
        yield title
    for name, own in files.items():
        if own:
            yield f"{name}: {', '.join(own)}"


def _variants(shots):
    return ", ".join(it.variant or "one image" for it in shots)


def _places(change, comparison):
    """The place of a change, said once for the images that have it at the same one."""
    variants = {}
    for it in looked_at(change, comparison):
        variants.setdefault(_place(it.difference), []).append(comparison.shots[it.shot].variant)
    return "; ".join(f"{place} in {', '.join(own)}" if all(own) else place for place, own in variants.items())


def _place(difference):
    def said(box):
        return f"{box.width}x{box.height} at {box.x},{box.y}"

    before, after = difference.before, difference.after
    if difference.kind is Kind.MOVED:
        by = "/".join(f"{-it} px up" if it < 0 else f"{it} px down" for it in difference.by)
        edge = difference.edge
        end = f", with {edge.height} px of content coming in or going out at its end" if edge else ""
        return f"moved {by}, {said(after)}{end}"
    if before is None:
        return f"added {said(after)}"
    if after is None:
        return f"removed {said(before)}"
    if before == after:
        return f"changed {said(after)}"
    return f"changed from {said(before)} to {said(after)}"
