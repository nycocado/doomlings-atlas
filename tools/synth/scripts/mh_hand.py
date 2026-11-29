"""A MakeHuman (MPFB2, CC0) arm holding a card: thumb on the printed face, fingers behind it.

add_hand(card_obj, variant, rng, skin_tone, left=False, side=None, eye=None, shoulder=None, roll=(0, 0))
-> the arm, shoulder to fingertips, parented to the card.

The grip is solved in the rig's rest space (fingers flexed about anatomical axes onto a plane, the thumb fitted
onto the other side of it), then the wrist, elbow and shoulder are solved so the arm runs from the given
shoulder to the card, picking the card's turn about its normal (within `roll`) that is easiest on the wrist.
Needs Blender started through bl.py (the isolated profile where MPFB and its asset packs are installed).
"""

import math
import os

import bmesh
import bpy
from mathutils import Matrix, Quaternion, Vector

CARD_W, CARD_H, CARD_T = 0.063, 0.088, 0.0003
CONTACT_GAP = 0.0003  # air between skin and card, so skin never dips into it
PRESS = 0.0012  # how far a pad is squeezed flat against the card

# Natural skins of the Skins 01/02 packs, by tone.
SKINS = {
    "light": [
        "middleage_caucasian_male",
        "middleage_caucasian_female",
        "old_caucasian_male",
        "old_caucasian_female",
        "darthfurby_caucasian_female",
        "onlytheghosts_young_eurasian_female",
        "onlytheghosts_middle_aged_eurasian_female",
    ],
    "mid": [
        "middleage_asian_male",
        "middleage_asian_female",
        "old_asian_male",
        "old_asian_female",
        "cutoff3d_indian_female_skin",
        "callharvey3d_midtoned_female",
    ],
    "dark": [
        "middleage_african_male",
        "middleage_african_female",
        "old_african_male",
        "old_african_female",
        "mindfront_skin_male_african_middleage",
    ],
}
ARM = ["upperarm01.R", "upperarm02.R", "lowerarm01.R", "lowerarm02.R", "wrist.R"]
HAND = (
    ["wrist.R"]
    + [f"metacarpal{i}.R" for i in range(1, 5)]
    + [f"finger{f}-{k}.R" for f in range(1, 6) for k in (1, 2, 3)]
)
DEBUG = bool(os.environ.get("HAND_DEBUG"))


def _mpfb():
    if "bl_ext.user_default.mpfb" not in bpy.context.preferences.addons:
        bpy.ops.preferences.addon_enable(module="bl_ext.user_default.mpfb")
    from bl_ext.user_default.mpfb.services.humanservice import HumanService
    from bl_ext.user_default.mpfb.services.locationservice import LocationService

    return HumanService, LocationService


def _human(rng, skin_tone):
    HumanService, LocationService = _mpfb()
    tone = "light" if skin_tone < 0.45 else "mid" if skin_tone < 0.72 else "dark"
    race = {"light": (0.1, 0.85, 0.05), "mid": (0.8, 0.15, 0.05), "dark": (0.05, 0.1, 0.85)}[tone]
    macro = {
        "gender": rng.uniform(0, 1),
        "age": rng.uniform(0.35, 0.8),
        "muscle": rng.uniform(0.3, 0.7),
        "weight": rng.uniform(0.3, 0.7),
        "proportions": 0.5,
        "height": rng.uniform(0.3, 0.7),
        "cupsize": 0.5,
        "firmness": 0.5,
        "race": dict(zip(("asian", "caucasian", "african"), race)),
    }
    base = HumanService.create_human(scale=0.1, macro_detail_dict=macro)
    rig = HumanService.add_builtin_rig(base, "default")
    skins = LocationService.get_user_data("skins")
    names = [n for n in SKINS[tone] if os.path.exists(os.path.join(skins, n, n + ".mhmat"))]
    name = rng.choice(names)
    HumanService.set_character_skin(os.path.join(skins, name, name + ".mhmat"), base)
    # MPFB's skin defaults read as wax at this distance: light scatters 10 cm deep under a clear coat. Skin
    # scatters a few millimetres, is matter, and its pores show.
    rough = rng.uniform(0.52, 0.64)
    for mat in base.data.materials:
        group = mat.node_tree.nodes.get(mat.name) if mat and mat.node_tree else None
        if group is None:
            continue
        for key, value in (
            ("SSS radius scale", 0.008),
            ("Clearcoat", 0.0),
            ("Roughness", rough),
            ("Pore strength", 0.45),
        ):
            if key in group.inputs and "nail" not in mat.name:
                group.inputs[key].default_value = value
    return base, rig


def _about(point, rot3):
    return Matrix.Translation(point) @ rot3.to_4x4() @ Matrix.Translation(-point)


def _axis_rot(axis, deg):
    return Matrix.Rotation(math.radians(deg), 3, axis)


class Rest:
    """The rig's rest pose in armature space: joints, anatomical axes and the skin points each bone carries."""

    def __init__(self, base, rig):
        B = rig.data.bones
        self.head = {b.name: b.head_local.copy() for b in B}
        self.tail = {b.name: b.tail_local.copy() for b in B}
        mask = base.modifiers.get("Hide helpers")
        if mask:
            mask.show_viewport = False
        dg = bpy.context.evaluated_depsgraph_get()
        dg.update()
        ev = base.evaluated_get(dg)
        me = ev.to_mesh()
        names = {g.index: g.name for g in base.vertex_groups}
        self.verts = {n: [] for n in HAND}
        for v in me.vertices:
            gs = [g for g in v.groups if names.get(g.group) in B]
            if not gs:
                continue
            g = max(gs, key=lambda g: g.weight)
            n = names.get(g.group)
            if n in self.verts:
                self.verts[n].append(v.co.copy())
        ev.to_mesh_clear()
        if mask:
            mask.show_viewport = True
        h, t = self.head, self.tail
        W = h["wrist.R"]
        along = (h["finger3-1.R"] - W).normalized()
        across = (h["finger2-1.R"] - h["finger5-1.R"]).normalized()
        n = across.cross(along).normalized()
        d1 = (t["finger2-1.R"] - h["finger2-1.R"]).normalized()
        d3 = (t["finger2-3.R"] - h["finger2-3.R"]).normalized()
        if n.dot(d3 - d3.dot(d1) * d1) < 0:
            n = -n  # the index's rest curl bends towards the palm
        self.along, self.npalm = along, n
        self.wrist_flex = along.cross(n).normalized()
        # One hinge for all four fingers, so they curl side by side; `close` is the turn about the palm's
        # normal that brings a finger parallel to the middle one (at rest they are fanned out).
        self.flex, self.dir, self.close = {}, {}, {}
        proj = lambda v: (v - v.dot(n) * n).normalized()
        d3_ = (t["finger3-3.R"] - h["finger3-1.R"]).normalized()
        for f in range(2, 6):
            d = (t[f"finger{f}-3.R"] - h[f"finger{f}-1.R"]).normalized()
            self.dir[f] = d
            self.flex[f] = d3_.cross(n).normalized()  # turning about it brings the fingertip towards the palm
            self.close[f] = math.degrees(math.atan2(n.dot(proj(d).cross(proj(d3_))), proj(d).dot(proj(d3_))))
        t2 = (t["finger1-2.R"] - h["finger1-2.R"]).normalized()
        t3 = (t["finger1-3.R"] - h["finger1-3.R"]).normalized()
        # The thumb's last phalanx is wider than it is thick: its pad faces along the thin direction, on the
        # side of the palm and the fingers. (The rest bones' own bend is not a reliable hinge.)
        hh = h["finger1-3.R"]
        L = (t["finger1-3.R"] - hh).length
        e1 = t3.cross(n).normalized()
        e2 = t3.cross(e1)
        pts = [(v - hh) for v in self.verts["finger1-3.R"] if 0.2 * L < (v - hh).dot(t3) < 0.9 * L]
        xs = [p.dot(e1) for p in pts]
        ys = [p.dot(e2) for p in pts]
        mx, my = sum(xs) / len(xs), sum(ys) / len(ys)
        sxx = sum((x - mx) ** 2 for x in xs)
        syy = sum((y - my) ** 2 for y in ys)
        sxy = sum((x - mx) * (y - my) for x, y in zip(xs, ys))
        th = 0.5 * math.atan2(2 * sxy, sxx - syy) + math.pi / 2  # the axis of least spread
        pn = (math.cos(th) * e1 + math.sin(th) * e2).normalized()
        if pn.dot(n - across) < 0:
            pn = -pn
        if DEBUG:
            print(
                "REST thumb pad normal vs bone-bend estimate: %.0f deg" % math.degrees(pn.angle(t2.cross(t3).cross(t3)))
            )
        self.t_dir, self.t_pad_n = t3, pn
        self.t_flex = t3.cross(pn).normalized()
        mid = [v for v in self.verts["finger1-3.R"] if 0.35 * L < (v - hh).dot(t3) < 0.8 * L] or self.verts[
            "finger1-3.R"
        ]
        self.t_pad = max(mid, key=lambda v: (v - hh).dot(self.t_pad_n)).copy()


def _finger(R, f, mcp, pip, dip, spread=0.0):
    out = {}
    d = Matrix.Identity(4)
    for k, ang in zip((1, 2, 3), (mcp, pip, dip)):
        n = f"finger{f}-{k}.R"
        rot = _axis_rot(R.flex[f], ang)
        if k == 1:
            rot = rot @ _axis_rot(R.npalm, 0.85 * R.close[f] + spread)
        d = d @ _about(R.head[n], rot)
        out[n] = d
    return out


def _thumb(R, x):
    e1, e2, e3 = R.t_flex, R.t_pad_n, (R.tail["finger1-1.R"] - R.head["finger1-1.R"]).normalized()
    rv = e1 * math.radians(x[0]) + e2 * math.radians(x[1]) + e3 * math.radians(x[2])
    rot = Matrix.Rotation(rv.length, 3, rv.normalized()) if rv.length > 1e-6 else Matrix.Identity(3)
    d1 = _about(R.head["finger1-1.R"], rot)
    d2 = d1 @ _about(R.head["finger1-2.R"], _axis_rot(R.t_flex, x[3]))
    d3 = d2 @ _about(R.head["finger1-3.R"], _axis_rot(R.t_flex, x[4]))
    return {"finger1-1.R": d1, "finger1-2.R": d2, "finger1-3.R": d3}


def _pts(R, D, names):
    return [D[n] @ v for n in names for v in R.verts[n]]


def _grip(R, rng, style, mode=None):
    """Finger poses (deltas from rest, per bone) and the card's frame, in rest space."""
    j = rng.uniform
    D = {}
    # Two ways to hold it. Angles are added to the rest pose, which already has the knuckles bent by about
    # 28 degrees and the other two joints by about 10.
    # "key": a loose fist, the card's back against the thumb side of the index finger, the thumb on its face.
    #   The viewer sees the back of the thumb and the side of the hand.
    # "support": index and middle fingers straightened behind the card, which lies along them (a straight
    #   finger touches a plane along its whole length, a bent one with its tip only), ring and little finger
    #   tucked into the palm; the knuckles are bent enough to turn the palm away from the viewer.
    # The tucked fingers need room beside the card, which they only have below its bottom edge: with the hand
    # under the card ("bottom") they would have to pass through it, so that style is always a key grip.
    mode = mode or rng.choices(["key", "support"], [1, 0] if style == "bottom" else [0.5, 0.5])[0]
    bone_dir = lambda n: (D[n].to_3x3() @ (R.tail[n] - R.head[n])).normalized()
    if mode == "key":
        mcp, pip, dip = j(22, 45), j(45, 72), j(12, 35)
        D.update(_finger(R, 2, mcp, pip, dip, j(-3, 3)))
        for f in (3, 4, 5):
            D.update(
                _finger(R, f, mcp + (f - 2) * j(2, 9), pip + (f - 2) * j(0, 6), dip + j(-5, 10), (f - 3) * j(-1, 1))
            )
        side_n = D["finger2-2.R"].to_3x3() @ R.flex[2]  # out of the index's thumb side
        pad_n = side_n.cross(bone_dir("finger2-2.R"))
        b = math.radians(j(5, 40))  # how far round towards its pad
        m = (math.cos(b) * side_n + math.sin(b) * pad_n).normalized()
        P = max(_pts(R, D, ["finger2-2.R", "finger2-3.R"]), key=lambda p: p.dot(m))
        s = lambda p: (p - P).dot(m)
    else:
        mcp, pip, dip = j(44, 62), j(-10, -3), j(-11, -5)
        D.update(_finger(R, 2, mcp, pip, dip, j(-3, 3)))
        m = (
            D["finger2-3.R"].to_3x3() @ R.flex[2].cross((R.tail["finger2-3.R"] - R.head["finger2-3.R"]).normalized())
        ).normalized()
        m = (_axis_rot(D["finger2-3.R"].to_3x3() @ R.dir[2], j(-8, 8)) @ m).normalized()
        P = max(_pts(R, D, ["finger2-3.R"]), key=lambda p: p.dot(m))
        s = lambda p: (p - P).dot(m)
        # The middle finger is brought up to the plane by its knuckle, straight like the index.
        names = ["finger3-2.R", "finger3-3.R"]
        spread, p2, p3 = j(-1, 2), pip + j(-3, 5), dip + j(0, 6)
        lo, hi = mcp - 45, mcp + 25
        for _ in range(12):
            a_ = (lo + hi) / 2
            if max(s(p) for p in _pts(R, _finger(R, 3, a_, p2, p3, spread), names)) > 0:
                hi = a_
            else:
                lo = a_
        D.update(_finger(R, 3, lo, p2, p3, spread))
        # Ring and little finger are tucked into the palm, beside the card rather than behind it.
        for f in (4, 5):
            D.update(_finger(R, f, mcp + j(2, 14) + (f - 4) * j(0, 6), j(68, 88), j(25, 45), (f - 3) * j(-1, 1)))
    # Thumb: on the other side of the card, its pad over skin the card rests on (index or middle finger).
    patch = [p for p in _pts(R, D, [f"finger{f}-{k}.R" for f in (2, 3) for k in (1, 2, 3)]) if s(p) > -0.004]
    patch = patch[:: max(1, len(patch) // 40)]
    # The skin the card must lie on: the two outer phalanges (the first one reaches back to the palm, past the card's edge).
    rest_on = [
        p
        for p in _pts(R, D, [f"finger{f}-{k}.R" for f in ((2,) if mode == "key" else (2, 3)) for k in (2, 3)])
        if s(p) > -0.004
    ]
    t_skin = R.verts["finger1-3.R"][::3]
    t_skin2 = R.verts["finger1-2.R"][::4]
    want_s = CARD_T + 2 * CONTACT_GAP - PRESS

    def parts(x):
        d = _thumb(R, x)["finger1-3.R"]
        pad = d @ R.t_pad
        pn = d.to_3x3() @ R.t_pad_n
        miss = min(((pad - q) - (pad - q).dot(m) * m).length for q in patch)
        td = d.to_3x3() @ R.t_dir
        pitch = math.degrees(math.asin(max(-1, min(1, -td.dot(m)))))  # how steeply the thumb comes down on the card
        side = (td.cross(m)).normalized()
        roll = math.degrees(math.asin(max(-1, min(1, pn.dot(side)))))  # how far it lies on its side
        low = min(s(d @ v) for v in t_skin)  # the lowest skin of the last phalanx is what touches
        d2 = _thumb(R, x)["finger1-2.R"]
        dig = max(0, want_s - min(s(d2 @ v) for v in t_skin2))  # the phalanx before it must not press into the card
        return max(0, miss - 0.004), low - want_s, pitch, roll, dig

    def cost(x):
        miss, depth, pitch, roll, dig = parts(x)
        c = (
            (miss / 0.003) ** 2
            + (depth / 0.0007) ** 2
            + ((pitch - 6) / 12) ** 2
            + (roll / 14) ** 2
            + (dig / 0.003) ** 2
        )
        # A relaxed thumb is a little bent at both joints.
        c += (x[0] / 50) ** 2 + (x[1] / 50) ** 2 + (x[2] / 60) ** 2 + ((x[3] - 14) / 12) ** 2 + ((x[4] - 22) / 12) ** 2
        for v, lo, hi in ((x[0], -90, 90), (x[1], -90, 90), (x[2], -115, 115), (x[3], -5, 50), (x[4], 0, 60)):
            c += 50 * (max(0, lo - v, v - hi) / 10) ** 2
        return c

    best = None
    for start in range(8):
        x = [j(-50, 50), j(-50, 50), j(-90, 90), j(0, 30), j(0, 30)]
        c = cost(x)
        step = 16.0
        while step > 0.2:
            moved = False
            for i in range(5):
                for sg in (1, -1):
                    y = list(x)
                    y[i] += sg * step
                    cy = cost(y)
                    if cy < c:
                        x, c, moved = y, cy, True
            if not moved:
                step /= 2
        if best is None or c < best[0]:
            best = (c, x)
    tx_ = best[1]
    D.update(_thumb(R, tx_))
    if DEBUG:
        print(
            "GRIP thumb miss %.1f mm, depth %.2f mm, pitch %.0f roll %.0f"
            % (parts(tx_)[0] * 1000, parts(tx_)[1] * 1000, parts(tx_)[2], parts(tx_)[3])
        )
    if DEBUG:
        pd = lambda f: (
            D[f"finger{f}-1.R"].to_3x3() @ (R.tail[f"finger{f}-1.R"] - R.head[f"finger{f}-1.R"])
        ).normalized()
        rd = lambda f: (R.tail[f"finger{f}-1.R"] - R.head[f"finger{f}-1.R"]).normalized()
        print(
            "GRIP close",
            {f: round(v) for f, v in R.close.items()},
            "angle to index, rest",
            [round(math.degrees(rd(2).angle(rd(f)))) for f in (3, 4, 5)],
            "posed",
            [round(math.degrees(pd(2).angle(pd(f)))) for f in (3, 4, 5)],
        )
    if DEBUG:
        print(
            "GRIP thumb cost %.2f x %s idx %.0f/%.0f/%.0f %s" % (best[0], [round(v) for v in tx_], mcp, pip, dip, mode)
        )
    d3 = D["finger1-3.R"]
    pad = d3 @ R.t_pad
    tdir = d3.to_3x3() @ R.t_dir
    tdir = (tdir - tdir.dot(m) * m).normalized()
    centre_s = CONTACT_GAP + CARD_T / 2
    contact = pad - (s(pad) - centre_s) * m
    thumb_pts = _pts(R, D, [f"finger1-{k}.R" for k in (1, 2, 3)])
    finger_pts = _pts(R, D, [f"finger{f}-{k}.R" for f in range(2, 6) for k in (1, 2, 3)])
    palm_pts = [v for n in HAND[:5] for v in R.verts[n]]

    # In the card's plane, `out` points the way the thumb does in a key grip and the way the index does in a
    # support grip: the card lies that way, clear of the palm.
    out = tdir if mode == "key" else bone_dir("finger2-3.R")
    out = (out - out.dot(m) * m).normalized()

    def frame(turn, tx, ty):
        x_dir = _axis_rot(m, -turn) @ out
        y_dir = m.cross(x_dir)
        G = Matrix((x_dir, y_dir, m)).transposed().to_4x4()
        G.translation = contact - tx * x_dir - ty * y_dir
        return G

    def backed(G):
        """How much of the finger skin the card should rest on is really behind it."""
        inv = G.inverted()
        return sum(1 for p in rest_on if abs((inv @ p).x) < CARD_W / 2 and abs((inv @ p).y) < CARD_H / 2) / len(rest_on)

    def bad(G):
        inv = G.inverted()
        n = 0
        for pts, lo, hi in ((thumb_pts, -1, -0.0022), (finger_pts, 0.0028, 1), (palm_pts, 0.001, 0.012)):
            for p in pts:
                q = inv @ p
                if abs(q.x) < CARD_W / 2 and abs(q.y) < CARD_H / 2 and lo < q.z < hi:
                    n += 1
        return n

    NEED = 0.85
    key = mode == "key"
    best = None
    for _ in range(6 if key else 12):
        deep = (
            j(0.009, 0.015) if style == "corner" else j(0.006, 0.015)
        )  # the corner grip is the one meant to cover the points circle
        while deep > 0.004:
            if style == "side":  # the palm beside a long edge, the thumb between its middle and its lower third
                turn, tx, ty = (
                    164 + (j(-14, 12) if key else j(-20, 24)),
                    CARD_W / 2 - deep,
                    (j(-0.034, -0.002) if key else j(-0.036, 0.012)),
                )
            elif style == "corner":  # the palm below a bottom corner, the thumb pointing diagonally into the card
                turn, tx, ty = (
                    135 + (j(-12, 12) if key else j(-20, 24)),
                    CARD_W / 2 - deep,
                    -CARD_H / 2 + deep * j(0.8, 1.3),
                )
            else:  # "bottom": the palm below the card, the thumb pointing up it
                turn, tx, ty = (
                    112 + j(-14, 14),
                    j(-0.004, 0.022),
                    -CARD_H / 2 + deep,
                )  # leaning inwards, as a thumb does on an upright card
            G = frame(turn, tx, ty)
            b = bad(G)
            b = max(0, b - 2)  # a vertex or two is squeezed flat by the clamp, not a crossing
            # A card the fingers are not behind is held by nothing: it would float over an open hand.
            b += round(40 * max(0, NEED - backed(G)))
            if best is None or b < best[0]:
                best = (b, G, tx, ty, deep)
            if b == 0:
                break
            deep -= 0.002
        if best[0] == 0:
            break
    if DEBUG:
        print("GRIP backed %.2f bad %d" % (backed(best[1]), best[0]))
        inv = best[1].inverted()
        inside = lambda q: abs(q.x) < CARD_W / 2 and abs(q.y) < CARD_H / 2
        print(
            "GRIP",
            style,
            "crossing verts",
            best[0],
            "thumb %.0f mm in" % (best[4] * 1000),
            "thumb/finger/palm",
            [
                sum(1 for p in pts if inside(inv @ p) and lo < (inv @ p).z < hi)
                for pts, lo, hi in ((thumb_pts, -1, -0.0022), (finger_pts, 0.0028, 1), (palm_pts, 0.001, 0.012))
            ],
            "finger max z %.1f mm" % (1000 * max((inv @ p).z for p in finger_pts)),
        )
        for n in HAND:
            qs = [inv @ ((D[n] if n in D else Matrix.Identity(4)) @ v) for v in R.verts[n]]
            ins = [q for q in qs if inside(q)]
            if ins:
                print(
                    "GRIP   %-14s in footprint %3d of %3d, z %.1f .. %.1f mm"
                    % (n, len(ins), len(qs), 1000 * min(q.z for q in ins), 1000 * max(q.z for q in ins))
                )
        print("GRIP   thumb dir . out %.2f, contact at %.0f, %.0f mm" % (tdir.dot(out), best[2] * 1000, best[3] * 1000))
    return (
        D,
        best[1],
        best[0] + (1 if best[4] < 0.0055 else 0),
        (best[2], best[3]),
    )  # a thumb on the very edge counts against the grip


def _frame3(a, h):
    return Matrix((a, h, a.cross(h))).transposed()


def _arm(R, Hfull, shoulder_z, eye, t, rng):
    """Elbow position and forearm twist for a wrist at Hfull @ rest wrist. Returns (cost, deltas)."""
    S, E0, M0, W0 = R.head["upperarm01.R"], R.head["lowerarm01.R"], R.head["lowerarm02.R"], R.head["wrist.R"]
    L1, L2 = (E0 - S).length, (W0 - E0).length
    W = Hfull @ W0
    d = (W - S).length
    if not (abs(L1 - L2) + 0.03 < d < L1 + L2 - 0.012):
        return None
    ax = (W - S) / d
    x = (d * d + L1 * L1 - L2 * L2) / (2 * d)
    rad = math.sqrt(max(L1 * L1 - x * x, 0))
    c = S + ax * x
    down = Vector((0, 0, -1))
    down = down - down.dot(ax) * ax
    if down.length < 1e-3:
        return None
    down.normalize()
    out = ax.cross(down)
    if out.x < 0:
        out = -out
    u0, f0 = (E0 - S).normalized(), (W0 - E0).normalized()
    h0 = u0.cross(f0).normalized()
    H = Hfull.to_3x3()
    best = None
    for phi in range(-20, 91, 10):
        E = c + rad * (math.cos(math.radians(phi)) * down + math.sin(math.radians(phi)) * out)
        u, f = (E - S).normalized(), (W - E).normalized()
        h = u.cross(f).normalized()
        Ru = _frame3(u, h) @ _frame3(u0, h0).transposed()
        Rf = _frame3(f, h) @ _frame3(f0, h0).transposed()
        q = (H @ Rf.transposed()).to_quaternion()
        v = Vector((q.x, q.y, q.z))
        pr = v.dot(f) * f
        tw = Quaternion((q.w, pr.x, pr.y, pr.z))
        if tw.magnitude < 1e-6:
            continue
        tw.normalize()
        if tw.w < 0:
            tw = -tw
        tau = 2 * math.atan2(Vector((tw.x, tw.y, tw.z)).dot(f), tw.w)
        sw = q @ tw.inverted()
        if sw.w < 0:
            sw = -sw
        rv = Vector(sw.axis) * sw.angle
        A = tw.to_matrix() @ Rf
        flex = math.degrees(rv.dot(A @ R.wrist_flex))
        dev = math.degrees(rv.dot(A @ R.npalm))
        tau_d = math.degrees(tau)
        cost = ((flex + 18) / 30) ** 2 + (dev / 14) ** 2 + (tau_d / 60) ** 2 + ((phi - 25) / 60) ** 2
        # The forearm climbs to the card from an elbow below it; level with the card, the elbow is held out sideways.
        cost += 6 * max(0, 0.38 - (W.z - E.z) / L2) ** 2 / 0.38**2
        if not -62 < flex < 40:
            cost += 100
        if abs(dev) > 27:
            cost += 100
        if abs(tau_d) > 95:
            cost += 100
        if E.z + t.z < 0.035:
            cost += 100  # the elbow would be inside the table
        if E.z > S.z + 0.02:
            cost += 20  # elbow lifted above the shoulder
        if E.x < S.x - 0.10 and E.y < S.y + 0.15:
            cost += 100  # elbow inside the torso
        for a, b in ((E, W), (S, E)):
            ab = b - a
            k = max(0, min(1, (eye - a).dot(ab) / ab.length_squared))
            if (a + ab * k - eye).length < 0.075:
                cost += 100  # the arm would pass through the phone
        if best is None or cost < best[0]:
            Tw = lambda fr: Quaternion(f, tau * fr).to_matrix()
            D = {
                "upperarm01.R": _about(S, Ru),
                "upperarm02.R": _about(S, Ru),
                "lowerarm01.R": Matrix.Translation(E) @ (Tw(0.3) @ Rf).to_4x4() @ Matrix.Translation(-E0),
                "lowerarm02.R": Matrix.Translation(E + f * (M0 - E0).length)
                @ (Tw(0.75) @ Rf).to_4x4()
                @ Matrix.Translation(-M0),
            }
            best = (cost, D, (flex, dev, tau_d, phi))
    return best


def _apply(rig, D):
    """Set every posed bone from its delta (rest space to posed space, in armature space)."""
    I = Matrix.Identity(4)
    for pb in rig.pose.bones:
        if pb.name not in D:
            continue
        rest = pb.bone.matrix_local
        Dp = D.get(pb.parent.name, I) if pb.parent else I
        pb.matrix_basis = rest.inverted() @ Dp.inverted() @ D[pb.name] @ rest


def _bake(base, rig, offset):
    """The posed arm as a plain mesh in world space, cut at the shoulder; also which vertices are thumb or finger."""
    bpy.context.view_layer.update()
    dg = bpy.context.evaluated_depsgraph_get()
    ev = base.evaluated_get(dg)
    me = bpy.data.meshes.new_from_object(ev, preserve_all_data_layers=True, depsgraph=dg)
    me.transform(Matrix.Translation(offset) @ base.matrix_world)
    names = {g.index: g.name for g in base.vertex_groups}
    keep = set(ARM) | set(HAND)
    bm = bmesh.new()
    bm.from_mesh(me)
    dl = bm.verts.layers.deform.verify()
    kind = bm.verts.layers.int.new("kind")
    drop = []
    for v in bm.verts:
        w = {names.get(g, ""): x for g, x in v[dl].items()}
        if sum(x for n, x in w.items() if n in keep) < 0.5:
            drop.append(v)
            continue
        th = sum(x for n, x in w.items() if n.startswith("finger1-"))
        fi = sum(x for n, x in w.items() if n.startswith("finger") and not n.startswith("finger1-"))
        v[kind] = 1 if th > 0.45 else 2 if fi > 0.45 else 0
    bmesh.ops.delete(bm, geom=drop, context="VERTS")
    edges = [e for e in bm.edges if e.is_boundary]
    if edges:
        uv = bm.loops.layers.uv.active
        # Each vertex's UV from a face it already had, so the cap samples skin and not the texture's empty corner.
        old_uv = {l.vert: l[uv].uv.copy() for f in bm.faces for l in f.loops} if uv else {}
        for f in bmesh.ops.holes_fill(bm, edges=edges, sides=0)["faces"]:
            f.material_index = 0
            if uv:
                for l in f.loops:
                    l[uv].uv = old_uv.get(l.vert, l[uv].uv)
    bm.verts.ensure_lookup_table()
    kinds = [v[kind] for v in bm.verts]
    bm.to_mesh(me)
    bm.free()
    hand = bpy.data.objects.new("hand", me)
    bpy.context.scene.collection.objects.link(hand)
    for p in me.polygons:
        p.use_smooth = True
    sub = hand.modifiers.new("subd", "SUBSURF")
    sub.levels = 1
    sub.render_levels = 2
    bpy.data.objects.remove(base)
    bpy.data.objects.remove(rig)
    return hand, kinds


def _clamp(me, kinds, z_of):
    """In the card's frame: thumb skin stays above the printed face, finger skin behind the back."""
    for v, k in zip(me.vertices, kinds):
        p = v.co
        if not k or abs(p.x) > CARD_W / 2 + 0.0015 or abs(p.y) > CARD_H / 2 + 0.0015:
            continue
        z = z_of(p.x, p.y)
        if k == 1 and p.z < z + CARD_T / 2 + CONTACT_GAP:
            p.z = z + CARD_T / 2 + CONTACT_GAP
        elif k == 2 and p.z > z - CARD_T / 2 - CONTACT_GAP:
            p.z = z - CARD_T / 2 - CONTACT_GAP


def add_hand(card_obj, variant, rng, skin_tone, left=False, side=None, eye=None, shoulder=None, roll=(0.0, 0.0)):
    """variant: "edge" (a long side edge), "art" (from below, the thumb up over the art) or "points"
    (a left hand at the bottom-left corner, over the points circle). `eye` is the phone, `shoulder` the
    shoulder of the holding arm, both in world space; `roll` the range, in radians, the card may be turned
    about its normal to suit the arm (it may go half as far again when the wrist needs it). hand["cost"] tells how strained the result is (under 4 is relaxed)."""
    left = left or variant == "points"
    style = side or {"edge": "side", "art": "bottom", "points": "corner"}.get(variant, "side")
    Mx = Matrix.Scale(-1, 4, Vector((1, 0, 0)))
    bpy.context.view_layer.update()
    C0 = card_obj.matrix_world.copy()
    loc, rot, _ = C0.decompose()
    C0 = Matrix.Translation(loc) @ rot.to_matrix().to_4x4()
    if eye is None:
        eye = loc + C0.to_3x3() @ Vector((0, 0, 0.28))
    if shoulder is None:
        shoulder = Vector(eye) + Vector((-0.2 if left else 0.2, -0.15, 0.0))
    eye, shoulder = Vector(eye), Vector(shoulder)
    # A left hand is solved as a right hand in a mirrored world.
    if left:
        C0, eye, shoulder = Mx @ C0 @ Mx, Mx @ eye, Mx @ shoulder
    base, rig = _human(rng, skin_tone)
    bpy.context.view_layer.update()
    R = Rest(base, rig)
    t = shoulder - R.head["upperarm01.R"]  # armature space to world
    eye_a = eye - t
    best = None
    for attempt in range(4):
        # If nothing sound came out so far, the last try is the key grip, whose card always lies on the index.
        D, G, crossing, _ = _grip(R, rng, style, "key" if attempt == 3 and (best is None or best[0] >= 3) else None)
        Ginv = G.inverted()
        # The turn is scanned half as far again as asked: a card tilted a little more is better than a wrist
        # bent past what it can do, but it costs.
        for k in range(-6, 7):
            r = (roll[0] + roll[1]) / 2 + (roll[1] - roll[0]) / 2 * k / 4
            if left:
                r = -r
            Hfull = Matrix.Translation(-t) @ C0 @ Matrix.Rotation(r, 4, "Z") @ Ginv
            res = _arm(R, Hfull, shoulder.z, eye_a, t, rng)
            if res is None:
                continue
            cost = res[0] + 3 * crossing + 0.15 * abs(k) + max(0, abs(k) - 4)
            if best is None or cost < best[0]:
                best = (cost, D, res[1], Hfull, r, res[2])
            if roll[0] == roll[1]:
                break
        if best and best[0] < 3:
            break
    if best is None:
        bpy.data.objects.remove(base)
        bpy.data.objects.remove(rig)
        raise ValueError("the arm cannot reach the card")
    cost, D, Darm, Hfull, r, info = best
    if DEBUG:
        print("ARM cost %.2f flex %.0f dev %.0f twist %.0f swivel %.0f roll %.0f" % (cost, *info, math.degrees(r)))
    full = dict(Darm)
    for n in HAND:
        full[n] = Hfull @ D.get(n, Matrix.Identity(4))
    _apply(rig, full)
    hand, kinds = _bake(base, rig, t)
    C = C0 @ Matrix.Rotation(r, 4, "Z")
    hand.data.transform(C.inverted())
    bend = card_obj.get("bend", 0.0)
    axis = card_obj.get("bend_axis", "x")
    z_of = lambda x, y: bend * ((x / (CARD_W / 2)) if axis == "x" else (y / (CARD_H / 2))) ** 2
    _clamp(hand.data, kinds, z_of)
    if left:
        hand.data.transform(Mx)
        hand.data.flip_normals()
        C = Mx @ C @ Mx
    card_obj.matrix_world = C
    hand.parent = card_obj
    hand.matrix_parent_inverse = Matrix.Identity(4)
    hand.matrix_basis = Matrix.Identity(4)
    hand["cost"] = cost
    return hand
