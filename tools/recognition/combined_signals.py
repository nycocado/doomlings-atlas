"""Combined identification signals against image similarity alone: what name, points and color add when used together.

Takes the same queries as zero_shot.py (see README.md) and the signals of name_reading.py and points_color.py at their
default thresholds, except that the weighted score has its own for the name. Combines them in two ways: a rule, where the
readable signals narrow the cards and image similarity ranks what is left, and a weighted score. Prints the report and
writes it to the output folder as JSON and Markdown.
"""

import argparse
import itertools
import json
import os

import numpy as np
import torch

import folders
import name_reading as nr
import photo_set as ps
import points_color as pc
import system
import zero_shot as zs

# All were chosen on the tuning half (see README.md). ORDER is from the most to the least trusted signal.
ORDER = ("points", "name", "color")
# What a signal adds to the cosine similarity of a card: the name times its similarity, the others when they match.
WEIGHTS = {"name": 0.4, "points": 0.2, "color": 0.1}
# The score counts a name reading from this similarity up, lower than the rule does. It isn't 0 because Gene Pools have no
# name: whatever is read on one would only raise the other cards.
SCORE_NAME_THRESHOLD = 0.4
SWEEP_NAME = tuple(itertools.product((0.5, 0.6, 0.7, 0.8), (0.1, 0.2, 0.3)))
SWEEP_SCORE_NAME = (0, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7)
SWEEP_WEIGHTS = {
    "name": (0, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 1),
    "points": (0, 0.05, 0.1, 0.2, 0.3),
    "color": (0, 0.025, 0.05, 0.1, 0.15, 0.2),
}


def narrow(matches, order=ORDER):
    """The cards the signals leave together, as a mask of queries x cards, and per signal which queries used it.

    Each signal in turn narrows what the ones before it left. One that would leave no card is set aside, whether it is
    unreadable or contradicts a more trusted signal. Without any signal, every card is left."""
    left = np.ones_like(matches[order[0]])
    used = {}
    for signal in order:
        both = left & matches[signal]
        used[signal] = both.any(1)
        left = np.where(used[signal][:, None], both, left)
    return left, used


def weighted(image_sims, name_sims, matches, weights=WEIGHTS, name_threshold=SCORE_NAME_THRESHOLD):
    """Image similarity plus a bonus per signal. Unreadable points or color add nothing, nor does a name whose best
    similarity is below the threshold."""
    counted = name_sims.max(1, keepdims=True) >= name_threshold
    bonus = weights["name"] * name_sims * counted
    bonus = bonus + weights["points"] * matches["points"] + weights["color"] * matches["color"]
    return image_sims + torch.from_numpy(bonus.astype(np.float32))


def outcomes(queries, cards, image_sims, name_sims, matches):
    """Per way of identifying a card, the masks of name_reading.outcome."""

    def by_rule(*order):
        return nr.outcome(queries, cards, image_sims, narrow(matches, order)[0])

    def by_score(**options):
        return nr.outcome(queries, cards, weighted(image_sims, name_sims, matches, **options))

    return {
        "image alone": nr.outcome(queries, cards, image_sims),
        "name": by_rule("name"),
        "points": by_rule("points"),
        "color": by_rule("color"),
        "rule without color": by_rule(*(s for s in ORDER if s != "color")),
        "rule": by_rule(*ORDER),
        "weighted score without color": by_score(weights={**WEIGHTS, "color": 0}),
        "weighted score": by_score(),
        "weighted score, readable names only": by_score(name_threshold=nr.THRESHOLD),
    }


def accuracy_row(o, part):
    """Top-5 counts the first five cards of the whole ranking. The strict one counts only cards the signals left; image
    similarity alone and the weighted score rule no card out, so they have none."""
    return {
        "n": int(part.sum()),
        "top-1": nr.share(o["top1"], part),
        "top-5": nr.share(o["top5"], part),
        "top-5 strict": nr.share(o["top5 strict"], part) if "top5 strict" in o else None,
        "same name, other id (top-1)": int((part & o["top1 right name"] & ~o["top1"]).sum()),
    }


def changes(o, before):
    return {
        "top-1 fixed": int((o["top1"] & ~before["top1"]).sum()),
        "top-1 broken": int((~o["top1"] & before["top1"]).sum()),
    }


def usage_report(queries, cards, matches):
    """How often the rule uses each signal, and how often it drops the true card, by which signal."""
    left, used = narrow(matches)
    dropped = ~nr.true_in(queries, cards, left)
    parts = nr.splits(queries)
    report = {}
    still_in = np.ones(len(queries), bool)
    for signal in ORDER:
        readable = matches[signal].any(1)
        # A card counts for the signal that drops it, not for the later ones.
        wrong = used[signal] & still_in & ~nr.true_in(queries, cards, matches[signal])
        still_in &= ~wrong
        report[signal] = {
            k: {
                "n": int(p.sum()),
                "readable": nr.share(readable, p),
                "used": nr.share(used[signal], p),
                "set aside": int((p & readable & ~used[signal]).sum()),
                "drops the true card": int((p & wrong).sum()),
            }
            for k, p in parts.items()
        }
    count = np.sum(list(used.values()), axis=0)
    report["together"] = {
        k: {
            "n": int(p.sum()),
            **{f"{c} used": nr.share(count == c, p) for c in range(len(ORDER) + 1)},
            "cards left if any used": round(float(size.mean()), 1)
            if len(size := left.sum(1)[p & (count > 0)])
            else None,
            "true card dropped": int((p & dropped).sum()),
            "true card dropped, share": nr.share(dropped, p),
        }
        for k, p in parts.items()
    }
    return report


def readable_parts(matches):
    """The queries by which signals were readable."""
    ok = {s: matches[s].any(1) for s in ("name", "points", "color")}
    parts = {"name": ok["name"], "no name": ~ok["name"]}
    for pick in itertools.product((True, False), repeat=len(ok)):
        label = " + ".join(s for s, p in zip(ok, pick) if p)
        parts[f"only {label}" if label else "nothing"] = np.all([ok[s] == p for s, p in zip(ok, pick)], axis=0)
    return parts


def wrong_names(queries, cards, sims, matches):
    """The top-1 cards with another name than the true card's: what they have in common, and the most common ones."""
    rows = zs.score(queries, list(cards), cards, sims)
    wrong = [(i, cards[r["query"]["id"]], cards[r["pred"]]) for i, r in enumerate(rows) if r["top1"] == zs.WRONG]
    readable = matches["name"].any(1)
    return {
        "wrong": len(wrong),
        "same set": sum(t["set"] == p["set"] for _, t, p in wrong),
        "same card type": sum(t["type"] == p["type"] for _, t, p in wrong),
        "name not readable": sum(not readable[i] for i, _, _ in wrong),
        "confusions": zs.report(rows, cards)["confusions"],
    }


def gallery_report(queries, cards, image_sims, name_sims, matches):
    """The galleries of zero_shot.gallery_sizes. The signals only see the cards of the gallery too: a name is matched
    against its names alone, and a signal that fits none of its cards is unreadable."""
    rows = []
    for label, at, allowed in zs.galleries(queries, list(cards), cards):
        names = name_sims[at] * allowed
        inside = {"name": nr.name_matches(names), **{s: matches[s][at] & allowed for s in ("points", "color")}}
        images = zs.limit_gallery(image_sims, at, allowed)
        some = [queries[i] for i in at]
        row = {"mean cards": round(float(allowed.sum(1).mean()), 1), "n": len(at)}
        for way, o in {
            "image": nr.outcome(some, cards, images),
            "rule": nr.outcome(some, cards, images, narrow(inside)[0]),
            "weighted score": nr.outcome(some, cards, weighted(images, names, inside)),
        }.items():
            row |= {
                f"{way} top-1": round(float(o["top1"].mean()), 4),
                f"{way} top-5": round(float(o["top5"].mean()), 4),
            }
        rows.append((label, row))
    return rows


def sweeps(queries, cards, images, name_sims, matches):
    """Top-1 on each half, per image setup, for the choices made on the tuning half."""
    true = nr.true_columns(queries, cards)
    tuning = nr.tuning_half(queries)

    def row(rank):
        hits = {s: rank(i).argmax(1).numpy() == true for s, i in images.items()}
        halves = {"tuning": tuning, "check": ~tuning}
        return {f"{s}, {h} half": nr.share(hit, part) for s, hit in hits.items() for h, part in halves.items()}

    def rule_row(matches, order=ORDER):
        left = narrow(matches, order)[0]
        return row(lambda i: nr.combine(i, left))

    return {
        "Rule, order": [(" > ".join(o), rule_row(matches, o)) for o in itertools.permutations(ORDER)],
        "Rule, name threshold and margin": [
            (f"{t}, {m}", rule_row({**matches, "name": nr.name_matches(name_sims, t, m)})) for t, m in SWEEP_NAME
        ],
        "Weighted score, one weight changed": [
            (f"{s} {w}", row(lambda i, s=s, w=w: weighted(i, name_sims, matches, {**WEIGHTS, s: w})))
            for s, tried in SWEEP_WEIGHTS.items()
            for w in tried
        ],
        "Weighted score, name threshold": [
            (f"{t}", row(lambda i, t=t: weighted(i, name_sims, matches, name_threshold=t))) for t in SWEEP_SCORE_NAME
        ],
    }


def setup_report(queries, cards, image_sims, name_sims, matches):
    found = outcomes(queries, cards, image_sims, name_sims, matches)
    rule_sims = nr.combine(image_sims, narrow(matches)[0])
    return {
        "splits": {way: {k: accuracy_row(o, p) for k, p in nr.splits(queries).items()} for way, o in found.items()},
        "changes": {
            "rule, against image alone": changes(found["rule"], found["image alone"]),
            "weighted score, against image alone": changes(found["weighted score"], found["image alone"]),
            "weighted score, against rule": changes(found["weighted score"], found["rule"]),
            "color in the rule": changes(found["rule"], found["rule without color"]),
            "color in the weighted score": changes(found["weighted score"], found["weighted score without color"]),
        },
        "readable": {
            k: {
                "n": int(p.sum()),
                **{
                    f"{w} {t}": nr.share(found[w][t], p)
                    for w in ("image alone", "rule", "weighted score")
                    for t in ("top1", "top5")
                },
            }
            for k, p in readable_parts(matches).items()
        },
        "wrong names": {
            "rule": wrong_names(queries, cards, rule_sims, matches),
            "weighted score": wrong_names(queries, cards, weighted(image_sims, name_sims, matches), matches),
        },
        "galleries": gallery_report(queries, cards, image_sims, name_sims, matches),
    }


def markdown(result):
    lines = [f"# Combined Identification Signals\n\n{result['settings']}\n"]
    for signal, rows in result["usage"].items():
        lines += nr.table(list(rows.items()), f"Rule: {signal}")
    for setup, r in result["setups"].items():
        lines += [f"## Image similarity: {setup}\n"]
        for way, rows in r["splits"].items():
            lines += nr.table(list(rows.items()), way)
        lines += nr.table(list(r["changes"].items()), "Change")
        lines += nr.table(list(r["readable"].items()), "Readable")
        for way, m in r["wrong names"].items():
            counts = ", ".join(f"{k}: {v}" for k, v in m.items() if k != "confusions")
            lines += [f"Wrong names at top-1 with the {way}: {counts}. Most common (true -> predicted):\n"]
            lines += [*(f"- {c['true']} -> {c['pred']}: {c['count']}" for c in m["confusions"]), ""]
        lines += nr.table(r["galleries"], "Gallery")
    for name, rows in result["sweeps"].items():
        lines += nr.table(rows, name)
    return "\n".join(lines)


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data", default=os.path.join(zs.ROOT, "tools", "synth", "out"), help="tools/synth's output folder"
    )
    ap.add_argument("--out", default=folders.of("combined_signals"))
    ap.add_argument("--images", nargs="+", choices=nr.IMAGE_SETUPS, default=list(nr.IMAGE_SETUPS), help="image setups")
    ap.add_argument("--readings", help="a readings-<reader>.json of name_reading.py, instead of running EasyOCR")
    ap.add_argument("--min-visible", type=float, default=0.5, help="skip main cards less visible than this")
    ap.add_argument("--batch", type=int, default=64)
    return ap.parse_args()


def main():
    a = arguments()
    device = "cuda" if torch.cuda.is_available() else "cpu"
    os.makedirs(a.out, exist_ok=True)
    cards = zs.load_cards()
    queries, skipped = ps.load_queries(a.data, a.min_visible)
    print(f"{len(cards)} card images, {len(queries)} queries, skipped {dict(skipped)}, on {device}")
    if a.readings:
        readings, _ = ps.load_results(a.readings, a.data, queries)
    else:
        hashes = ps.photo_hashes(a.data, queries)
        read = nr.load_reader("easyocr", device)
        readings = nr.read_names(read, a.data, queries, nr.name_areas(read, cards))
        ps.save_results(f"{a.out}/readings-easyocr.json", hashes, readings)
    name_sims = nr.name_similarities(readings, cards)
    templates = pc.points_templates(cards)
    points_sims, patches = pc.read_signals(a.data, queries, templates)
    colors = pc.read_colors(*pc.frame_votes(patches, pc.frame_styles(cards)))
    matches = {
        "name": nr.name_matches(name_sims),
        "points": pc.points_matches(points_sims, list(templates), cards),
        "color": pc.color_matches(colors, cards),
    }
    images = {s: nr.image_similarities(s, a.data, queries, cards, device, a.batch) for s in a.images}
    result = {
        "settings": {
            **system.as_saved(vars(a)),
            "queries": len(queries),
            "order": ORDER,
            "weights": WEIGHTS,
            "score name threshold": SCORE_NAME_THRESHOLD,
        },
        "skipped": dict(skipped),
        "usage": usage_report(queries, cards, matches),
        "setups": {s: setup_report(queries, cards, i, name_sims, matches) for s, i in images.items()},
        "sweeps": sweeps(queries, cards, images, name_sims, matches),
    }
    md = markdown(result)
    print(md)
    system.write_text(f"{a.out}/report.json", json.dumps(result, indent=1))
    system.write_text(f"{a.out}/report.md", md)


if __name__ == "__main__":
    system.say_in_utf8()
    main()
