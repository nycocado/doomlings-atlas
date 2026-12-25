"""The choices that must not depend on each other: light, table top, playmat, kind of shot. Standard library only."""

import random


def draw(seed, scene, idx, what, options):
    """One of `options` for photo `idx` of `scene`. Each `what` has a generator of its own, so no choice follows
    another, and the same arguments always give the same answer."""
    return random.Random(f"{seed}/{scene}/{idx}/{what}").choice(options)
