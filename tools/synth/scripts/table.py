"""The game going on around the scene's own player: a finite table with chairs, 3 to 6 players' mats (each
facing its owner, loosely aligned) with their trait piles, the central mat with the draw pile, the Ages, the
catastrophes and the discard pile, stray cards, everyday objects and other players' arms at the frame edges.
Imported by scene.py inside Blender.

    T = layout(rng)                    the plan; seat 0 is the scene's own player, mat centred on the origin, sitting at -Y
    placed, arms = dress(T, h, rng, sc, cam, traits, pools, others, keep, mat_name)   # cam: one camera or a list

`h` is scene.py's module (card, deck, playmat, place_on_mat, constants): importing scene.py here would run its
main() a second time. `placed` holds (object, z_of, card) like scene.py's own, each object with an "owner"
property (player index or "central"; strays have none).
"""

import math
import os

import bpy
from bpy_extras.object_utils import world_to_camera_view
from mathutils import Matrix, Vector

import clutter as cl

S = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAT_W, MAT_H, MAT_T = 0.56, 0.28, 0.002
CARD_W, CARD_H, CARD_T = 0.063, 0.088, 0.0003
LEG = 0.75  # table height
COLORS = ["red", "purple", "green", "blue", "colorless"]
# Central mat slots, measured on the 3126 x 1524 image and mapped to 56 x 28 cm (metres from its top-left corner).
SLOT_Y = 0.136
SLOT_X = {"discard": 0.0616, "traits": 0.143, "ages": 0.254, "eras": (0.334, 0.415, 0.497)}


# ---------------------------------------------------------------- plan


def layout(rng):
    """Where every mat and seat goes. Rows along the long sides (near: seat 0's side, at -Y), one mat at each end
    turned 90 degrees, the central mat in the far row or, at big tables, between the rows."""
    n = rng.randint(3, 6)
    k = n - 1
    near_extra = 1 if n >= 5 or (n == 4 and rng.random() < 0.25) else 0
    ends = min(1 if n == 3 and rng.random() < 0.4 else 2, k - near_extra)
    far = k - near_extra - ends
    mid = far >= 2 or rng.random() < 0.2
    cramped = rng.random() < 0.4  # small tables where the mats crowd and touch
    gap = (lambda: rng.uniform(0.0, 0.02)) if cramped else (lambda: rng.uniform(0.0, 0.1))
    m0, m1 = (
        (rng.uniform(0.01, 0.03), rng.uniform(0.01, 0.03))
        if cramped
        else (rng.uniform(0.015, 0.08), rng.uniform(0.015, 0.08))
    )
    if mid:
        W = 3 * MAT_H + m0 + m1 + 2 * gap() + 0.03
    else:
        W = 2 * MAT_H + m0 + m1 + (rng.uniform(0.0, 0.12) if cramped else rng.uniform(0.2, 0.5))
    W = max(W, MAT_W + 0.04 + (0 if cramped else 0.1))  # the end mats lie across the table
    y0 = -MAT_H / 2 - m0
    y1 = y0 + W
    j = lambda: rng.gauss(0, 0.025)
    mats = [{"kind": "player", "owner": 0, "c": (0.0, 0.0), "a": 0.0, "side": "near"}]
    near_x = [0.0]
    if near_extra:
        x = rng.choice((-1, 1)) * (MAT_W + gap())
        near_x.append(x)
        mats.append({"kind": "player", "c": (x, rng.uniform(-0.015, 0.015)), "a": j(), "side": "near"})
    cx = sum(near_x) / len(near_x) + rng.uniform(-0.12, 0.12)
    row = ["P"] * far + ([] if mid else ["C"])
    rng.shuffle(row)
    gaps = [gap() for _ in row]
    x = cx - (len(row) * MAT_W + sum(gaps[:-1])) / 2
    yf = y1 - m1 - MAT_H / 2
    for item, g in zip(row, gaps):
        c = (x + MAT_W / 2, yf + rng.uniform(-0.015, 0.015))
        if item == "C":
            mats.append({"kind": "central", "c": c, "a": rng.choice((0, math.pi)) + j(), "side": "far"})
        else:
            mats.append({"kind": "player", "c": c, "a": math.pi + j(), "side": "far"})
        x += MAT_W + g
    if mid:
        mats.append(
            {
                "kind": "central",
                "c": (cx + rng.uniform(-0.1, 0.1), (y0 + m0 + MAT_H + yf - MAT_H / 2) / 2),
                "a": rng.choice((0, math.pi)) + j(),
                "side": "mid",
            }
        )
    xl = min(m["c"][0] for m in mats) - MAT_W / 2
    xr = max(m["c"][0] for m in mats) + MAT_W / 2
    sides = ["left", "right"] if ends == 2 else [rng.choice(["left", "right"])] if ends else []
    for s in sides:
        sg = -1 if s == "left" else 1
        c = ((xl if s == "left" else xr) + sg * (MAT_H / 2 + gap()), (y0 + y1) / 2 + rng.uniform(-0.04, 0.04))
        mats.append({"kind": "player", "c": c, "a": sg * math.pi / 2 + j(), "side": s})
    # Turned a few degrees, neighbours may cut into each other: slide each mat away until they only touch.
    polys = []
    for m in mats:
        for _ in range(40):
            p = cl.hull(cl.rect(m["c"], MAT_W / 2, MAT_H / 2, m["a"]))
            hit = [q for q in polys if cl.overlap(p, q[1], gap=-0.002)]
            if not hit:
                break
            o = hit[0][0]["c"]
            d = Vector((m["c"][0] - o[0], m["c"][1] - o[1]))
            if m["side"] in ("left", "right"):
                d = Vector((d.x, 0))
            elif m["side"] == hit[0][0]["side"]:
                d = Vector((d.x, 0))
            else:
                d = Vector((0, d.y))
            d = d.normalized() * 0.004 if d.length else Vector((0.004, 0))
            m["c"] = (m["c"][0] + d.x, m["c"][1] + d.y)
        polys.append((m, p))
    pts = [q for _, p in polys for q in p]
    x0 = min(q[0] for q in pts) - (rng.uniform(0.01, 0.06) if cramped or "left" in sides else rng.uniform(0.08, 0.35))
    x1 = max(q[0] for q in pts) + (rng.uniform(0.01, 0.06) if cramped or "right" in sides else rng.uniform(0.08, 0.35))
    y0 = min(y0, min(q[1] for q in pts) - 0.01)
    y1 = max(y1, max(q[1] for q in pts) + 0.01)
    # Owners go round the table.
    order = {"near": 0, "right": 1, "far": 2, "mid": 3, "left": 4}
    players = sorted(
        (m for m in mats[1:] if m["kind"] == "player"),
        key=lambda m: (order[m["side"]], -m["c"][0] if m["side"] == "far" else m["c"][0]),
    )
    for i, m in enumerate(players):
        m["owner"] = i + 1
    seats = []
    for m in mats:
        if m["kind"] != "player":
            continue
        p = {"near": (m["c"][0], y0), "far": (m["c"][0], y1), "left": (x0, m["c"][1]), "right": (x1, m["c"][1])}[
            m["side"]
        ]
        yaw = {"near": 0, "far": math.pi, "left": -math.pi / 2, "right": math.pi / 2}[m["side"]]
        seats.append({"owner": m["owner"], "p": p, "yaw": yaw})
    # Now and then nobody plays on mats: the same layout straight on the table.
    return {
        "n": n,
        "mats": mats,
        "seats": seats,
        "rect": (x0, x1, y0, y1),
        "centre": ((x0 + x1) / 2, (y0 + y1) / 2),
        "no_mats": rng.random() < 0.12,
    }


def seat_matrix(seat):
    return Matrix.Translation((*seat["p"], 0)) @ Matrix.Rotation(seat["yaw"], 4, "Z")


# ---------------------------------------------------------------- cards


def tag(o, owner):
    if owner is not None:
        o["owner"] = owner
    return o


def fill_mat(h, mat, rng, traits, pools, owner, inverted=False, overflow=False, n_colors=None):
    """A player's trait pile on their mat: one column per colour, each new card on top and farther from the
    player, leaving the strip with the older card's points showing; then the Gene Pool and the dominants."""
    by_color = {}
    for c in traits:
        if not c["dominant"]:
            by_color.setdefault(h.color_of(c), []).append(c)
    used = rng.sample(COLORS, n_colors or rng.randint(2, 5))
    over = rng.choice(used) if overflow else None
    placed = []
    for ci, col in enumerate(COLORS):
        if col not in used:
            continue
        n = 8 if col == over else min(8, int(rng.triangular(1, 9, 3)))
        pile = rng.sample(by_color[col], min(n, len(by_color[col])))
        y_shift = 0.0
        for k, c in enumerate(pile):
            y_shift += STRIP_STEP(rng) if k else 0
            xm = h.COL_X[ci] + rng.uniform(-0.004, 0.004)
            ym = (h.GRID_BOTTOM - CARD_H / 2 - y_shift) if not inverted else (0.0138 + CARD_H / 2 + y_shift)
            o, z_of = h.card(c["image"], rng=rng)
            h.place_on_mat(o, mat, xm, ym, CARD_T / 2 + 2e-5 + k * (CARD_T + 4e-5), rng.uniform(-0.05, 0.05))
            placed.append((tag(o, owner), z_of, c))
    if rng.random() < 0.9:
        gp = rng.choice(pools)
        o, z_of = h.card(gp["image"], rng=rng)
        h.place_on_mat(
            o,
            mat,
            h.GENE_POOL_AT[0] + rng.uniform(-0.01, 0.01),
            h.GENE_POOL_AT[1] + rng.uniform(-0.01, 0.01),
            CARD_T / 2 + 2e-5,
            rng.uniform(-0.08, 0.08),
        )
        placed.append((tag(o, owner), z_of, gp))
    doms = [c for c in traits if c["dominant"]]
    for k in range(rng.choice([0, 1, 1, 2])):
        c = rng.choice(doms)
        o, z_of = h.card(c["image"], rng=rng)
        h.place_on_mat(
            o,
            mat,
            h.DOMINANT_AT[k][0] + rng.uniform(-0.005, 0.005),
            h.DOMINANT_AT[k][1] + rng.uniform(-0.005, 0.005),
            CARD_T / 2 + 2e-5,
            rng.uniform(-0.05, 0.05),
        )
        placed.append((tag(o, owner), z_of, c))
    return placed


def STRIP_STEP(rng):
    return 0.03145 * rng.uniform(0.85, 1.25)


def fill_central(h, mat, rng, traits, others):
    """Draw pile and Ages face down in their slots, 0 to 3 catastrophes face up in the eras, a messy discard pile."""
    placed = []

    def pile(slot_x, n, back):
        d = h.deck(n, rng, back)
        p = h.mat_to_local(slot_x + rng.uniform(-0.004, 0.004), SLOT_Y + rng.uniform(-0.004, 0.004))
        d.matrix_world = (
            mat.matrix_world
            @ Matrix.Translation((p.x, p.y, MAT_T / 2 + d["thickness"] / 2 + 1e-5))
            @ Matrix.Rotation(rng.gauss(0, 0.04), 4, "Z")
        )
        d["central_pile"] = 1
        return d

    pile(SLOT_X["traits"], rng.randint(25, 90), "traits")
    ages_deck = pile(SLOT_X["ages"], rng.randint(2, 12), "ages")
    if rng.random() < 0.4:  # the current Age turned face up on its pile
        c = rng.choice([o for o in others if o["type"] == "age"])
        o, z_of = h.card(c["image"], rng=rng)
        h.place_on_mat(
            o,
            mat,
            SLOT_X["ages"] + rng.uniform(-0.006, 0.006),
            SLOT_Y + rng.uniform(-0.006, 0.006),
            ages_deck["thickness"] + CARD_T / 2 + 3e-5,
            rng.gauss(0, 0.05),
        )
        placed.append((tag(o, "central"), z_of, c))
    cats = [o for o in others if o["type"] == "catastrophe"]
    for k in range(rng.choice([0, 1, 1, 2, 2, 3])):
        c = rng.choice(cats)
        o, z_of = h.card(c["image"], rng=rng)
        h.place_on_mat(
            o,
            mat,
            SLOT_X["eras"][k] + rng.uniform(-0.005, 0.005),
            SLOT_Y + rng.uniform(-0.005, 0.005),
            CARD_T / 2 + 2e-5,
            rng.gauss(0, 0.04),
        )
        placed.append((tag(o, "central"), z_of, c))
    for k in range(rng.randint(0, 10)):
        c = rng.choice(traits)
        o, z_of = h.card(c["image"], rng=rng)
        h.place_on_mat(
            o,
            mat,
            SLOT_X["discard"] + rng.gauss(0, 0.006),
            SLOT_Y + rng.gauss(0, 0.006),
            CARD_T / 2 + 2e-5 + k * (CARD_T + 4e-5),
            rng.gauss(0, 0.15),
        )
        placed.append((tag(o, "central"), z_of, c))
    return placed


# ---------------------------------------------------------------- geometry helpers


def poly_of(o):
    """Convex footprint of a card or mat object from its local bounding box."""
    return cl.hull([tuple((o.matrix_world @ Vector(b)).xy) for b in o.bound_box])


def inside(pt, poly):
    n = len(poly)
    return n > 2 and all(
        (poly[(i + 1) % n][0] - poly[i][0]) * (pt[1] - poly[i][1])
        - (poly[(i + 1) % n][1] - poly[i][1]) * (pt[0] - poly[i][0])
        >= 0
        for i in range(n)
    )


def in_frame(sc, cam, p, margin=0.0):
    co = world_to_camera_view(sc, cam, Vector(p))
    return co.z > 0 and -margin <= co.x <= 1 + margin and -margin <= co.y <= 1 + margin


# ---------------------------------------------------------------- furniture


def table_top(sc, rng, T):
    """Replace scene.py's 4 m surface plane with a real table of the plan's size, legs and a floor."""
    old = sc.objects["table"]
    m, rot, scale = old.data.materials[0], old.rotation_euler.z, 4.0
    bpy.data.objects.remove(old)
    x0, x1, y0, y1 = T["rect"]
    top = cl.prism("table", [(x0, y0), (x1, y0), (x1, y1), (x0, y1)], 0.03, [m, m])
    uv = top.data.uv_layers.active.data
    ca, sa = math.cos(-rot), math.sin(-rot)
    for poly in top.data.polygons:  # the same texture scale as the 4 m plane it replaces
        for li in poly.loop_indices:
            co = top.data.vertices[top.data.loops[li].vertex_index].co
            uv[li].uv = ((co.x * ca - co.y * sa) / scale + 0.5, (co.x * sa + co.y * ca) / scale + 0.5)
    top.matrix_world = Matrix.Translation((0, 0, -0.03))
    cl.bevel(top, 0.004)
    objs = [top]
    inset = rng.uniform(0.04, 0.1)
    for lx, ly in (
        (x0 + inset, y0 + inset),
        (x1 - inset, y0 + inset),
        (x1 - inset, y1 - inset),
        (x0 + inset, y1 - inset),
    ):
        leg = cl.prism("table_leg", cl.round_rect(0.03, 0.03, 0.006), LEG - 0.03, [m, m])
        leg.matrix_world = Matrix.Translation((lx, ly, -LEG))
        objs.append(leg)
    # Plain-coloured floors read as a void around the table: always a textured one.
    used = {n.image.name for n in m.node_tree.nodes if n.type == "TEX_IMAGE" and n.image}
    tex = rng.choice(
        [t for t in ["laminate_floor_02", "wood_table_worn", "wood_table_001"] if f"{t}_diff.jpg" not in used]
    )
    s = rng.uniform(4, 7)
    fm = h_principled(
        "floor",
        image=f"{S}/dl/tex/{tex}_diff.jpg",
        rough=0.55,
        uv_scale=(s, s, 1),
        normal_img=f"{S}/dl/tex/{tex}_nor.jpg",
        normal_strength=0.4,
    )
    bpy.ops.mesh.primitive_plane_add(size=12, location=(0, 0, -LEG))
    fl = bpy.context.object
    fl.name = "floor"
    fl.data.materials.append(fm)
    fl.rotation_euler.z = rng.uniform(0, math.pi)
    return objs + [fl]


h_principled = None  # set by dress(): scene.py's principled()

FABRICS = [
    (0.62, 0.55, 0.43),
    (0.5, 0.5, 0.48),
    (0.18, 0.18, 0.19),
    (0.2, 0.26, 0.36),
    (0.25, 0.33, 0.22),
    (0.42, 0.28, 0.18),
    (0.75, 0.72, 0.65),
    (0.45, 0.12, 0.1),
]


def chair(rng):
    """An upholstered dining chair at the origin, seat top at z=0, its back towards -Y. (Thin wooden or plastic
    seats and backs read as flat boards at a distance, so they were left out.)"""
    w = rng.uniform(0.42, 0.48)
    m = cl.mat("chair_fabric", rng.choice(FABRICS), rough=0.95, spec=0.2)
    nt = m.node_tree
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image = bpy.data.images.load(f"{S}/dl/tex/fabric_pattern_07_nor.jpg", check_existing=True)
    t.image.colorspace_settings.name = "Non-Color"
    tc = nt.nodes.new("ShaderNodeTexCoord")
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (30, 30, 30)
    nm = nt.nodes.new("ShaderNodeNormalMap")
    nm.inputs["Strength"].default_value = 0.6
    nt.links.new(tc.outputs["Object"], mp.inputs[0])
    nt.links.new(mp.outputs[0], t.inputs[0])
    nt.links.new(t.outputs["Color"], nm.inputs["Color"])
    nt.links.new(nm.outputs[0], nt.nodes["Principled BSDF"].inputs["Normal"])
    legm = cl.mat(
        "chair_leg",
        rng.choice([(0.05, 0.035, 0.025), (0.02, 0.02, 0.02), (0.6, 0.6, 0.6)]),
        rough=0.4,
        metal=rng.choice([0.0, 1.0]),
    )
    seat_t, back_t, back_h, bev = 0.08, rng.uniform(0.07, 0.1), rng.uniform(0.48, 0.62), 0.025
    seat = cl.bevel(cl.prism("chair", cl.round_rect(w / 2, w / 2, 0.03), seat_t, [m, m]), bev)
    seat.matrix_world = Matrix.Translation((0, 0, -seat_t))
    back = cl.bevel(cl.prism("chair", cl.round_rect(w / 2, back_t / 2, 0.03), back_h, [m, m]), bev)
    back.modifiers["bevel"].segments = 4
    back.matrix_world = Matrix.Translation((0, -w / 2 + back_t / 2, -0.01)) @ Matrix.Rotation(
        rng.uniform(0.08, 0.2), 4, "X"
    )
    objs = [seat, back]
    for sx in (-1, 1):
        for sy in (-1, 1):
            leg = cl.prism("chair", cl.circle(0.014, 12), 0.46 - seat_t, [legm, legm])
            leg.matrix_world = Matrix.Translation((sx * (w / 2 - 0.04), sy * (w / 2 - 0.04), -0.46))
            objs.append(leg)
    return objs


# ---------------------------------------------------------------- objects


def phone_cased(rng):
    """A phone, often in a case: clear, with or without a magnetic charging ring, or coloured silicone."""
    objs = cl.phone(rng)
    if rng.random() < 0.35:
        return objs
    body = objs[0]
    lo, hi = cl.bounds([body])
    hw, hh, t = (hi[0] - lo[0]) / 2, (hi[1] - lo[1]) / 2, hi[2] - lo[2]
    clear = rng.random() < 0.55
    m = (
        cl.mat("case", (0.95, 0.95, 0.95), rough=0.15, trans=1.0, ior=1.5)
        if clear
        else cl.mat(
            "case",
            rng.choice([(0.03, 0.03, 0.03), (0.5, 0.1, 0.1), (0.1, 0.2, 0.4), (0.7, 0.6, 0.5), (0.2, 0.35, 0.25)]),
            rough=0.6,
        )
    )
    # The rim: a slightly bigger block whose top stays just under the phone's, so only its edge shows.
    rim = cl.bevel(cl.prism("case", cl.round_rect(hw + 0.0015, hh + 0.0015, 0.011), t - 0.0004, [m, m]), 0.001)
    rim.location = (body.location.x, body.location.y, -0.0008)
    objs.append(rim)
    face_down = body.data.materials[0].name.startswith("phone_back")
    if face_down:
        plate = cl.prism("case", cl.round_rect(hw + 0.0015, hh + 0.0015, 0.011), 0.0008, [m, m])
        plate.location.z = t + 0.0001
        objs.append(plate)
        if clear and rng.random() < 0.6:
            ring = cl.lathe(
                "case_ring",
                [(0.0225, t + 0.00005), (0.0265, t + 0.00005)],
                [cl.mat("ring", (0.9, 0.9, 0.9), rough=0.4)],
            )
            ring.location.y = -0.005
            objs.append(ring)
    return objs


def token(rng):
    """A game token: a gold coin or a plain coloured counter."""
    if rng.random() < 0.6:
        m = cl.mat("coin", (1.0, 0.75, 0.35), rough=0.3, metal=1.0)
        r = rng.uniform(0.011, 0.015)
    else:
        m = cl.mat(
            "counter", rng.choice([(0.6, 0.05, 0.05), (0.05, 0.2, 0.6), (0.9, 0.9, 0.85), (0.05, 0.4, 0.1)]), rough=0.4
        )
        r = rng.uniform(0.008, 0.012)
    return [cl.bevel(cl.prism("token", cl.circle(r, 32), rng.uniform(0.0025, 0.004), [m, m]), 0.0006)]


def stick(rng):
    """A small capped tube: lip balm, glue stick, marker."""
    r, hgt = rng.uniform(0.007, 0.011), rng.uniform(0.06, 0.1)
    body = cl.mat(
        "stick",
        rng.choice([(0.85, 0.85, 0.85), (0.6, 0.05, 0.08), (0.1, 0.25, 0.6), (0.05, 0.05, 0.05), (0.9, 0.7, 0.1)]),
        rough=0.35,
        coat=0.4,
    )
    cap = cl.mat(
        "stick_cap", rng.choice([(0.85, 0.85, 0.85), (0.05, 0.05, 0.05), (0.7, 0.1, 0.1)]), rough=0.35, coat=0.4
    )
    o = cl.lathe(
        "stick",
        [(0, 0), (r, 0), (r, hgt * 0.6), (r * 1.03, hgt * 0.6), (r * 1.03, hgt), (0, hgt)],
        [body, cap],
        mat_of=lambda i: 0 if i < 2 else 1,
    )
    o.matrix_world = Matrix.Rotation(math.pi / 2, 4, "X")  # lying on its side
    return [o]


def laptop(rng):
    w, d = rng.uniform(0.3, 0.36), rng.uniform(0.21, 0.24)
    shell = cl.mat(
        "laptop", rng.choice([(0.55, 0.56, 0.58), (0.08, 0.08, 0.09), (0.75, 0.72, 0.7)]), rough=0.3, metal=0.8
    )
    keys = cl.mat("keys", (0.02, 0.02, 0.02), rough=0.6)
    screen = cl.mat("lscreen", (0.01, 0.01, 0.012), rough=0.05, coat=1.0)
    base = cl.bevel(cl.prism("laptop", cl.round_rect(w / 2, d / 2, 0.008), 0.012, [shell, shell]), 0.002)
    kb = cl.prism("laptop", cl.round_rect(w / 2 - 0.02, d / 4, 0.003), 0.0003, [keys, keys])
    kb.location = (0, d / 2 - d / 4 - 0.015, 0.012)
    lid = cl.bevel(cl.prism("laptop", cl.round_rect(w / 2, d / 2, 0.008), 0.006, [screen, shell]), 0.002)
    ang = rng.uniform(1.75, 2.0)  # open about 100 to 115 degrees
    # Closed, the screen faces down with the hinge at y=0; then it opens about the hinge at the base's back edge.
    lid.matrix_world = (
        Matrix.Translation((0, d / 2, 0.012))
        @ Matrix.Rotation(-ang, 4, "X")
        @ Matrix.Translation((0, -d / 2, 0.006))
        @ Matrix.Rotation(math.pi, 4, "Y")
    )
    return [base, kb, lid]


def cable(rng, start, end, z):
    """A charging cable lying in loose curves from `start` to `end` (world XY), with a plug at the end."""
    cu = bpy.data.curves.new("cable", "CURVE")
    cu.dimensions = "3D"
    r = rng.uniform(0.0015, 0.0022)
    cu.bevel_depth = r
    cu.bevel_resolution = 3
    sp = cu.splines.new("BEZIER")
    a, b = Vector((*start, 0)), Vector((*end, 0))
    n = 5
    side = (b - a).cross(Vector((0, 0, 1))).normalized()
    sp.bezier_points.add(n - 1)
    for i, bp in enumerate(sp.bezier_points):
        f = i / (n - 1)
        p = a.lerp(b, f) + side * (0 if i in (0, n - 1) else rng.gauss(0, 0.05))
        bp.co = (p.x, p.y, z + r)
        bp.handle_left_type = bp.handle_right_type = "AUTO"
    o = cl.link(bpy.data.objects.new("cable", cu))
    m = cl.mat("cable", rng.choice([(0.85, 0.85, 0.85), (0.02, 0.02, 0.02), (0.3, 0.3, 0.32)]), rough=0.5)
    cu.materials.append(m)
    plug = cl.bevel(cl.prism("plug", cl.round_rect(0.006, 0.012, 0.002), 0.006, [m, m]), 0.001)
    d = (b - a).normalized()
    plug.matrix_world = Matrix.Translation((b.x, b.y, z)) @ Matrix.Rotation(math.atan2(d.y, d.x) - math.pi / 2, 4, "Z")
    return [o, plug]


EXTRA = [  # name, builder, weight, at most per table
    ("phone", phone_cased, 3, 3),
    ("token", token, 1.5, 3),
    ("stick", stick, 0.8, 1),
    ("laptop", laptop, 0.4, 1),
]


# ---------------------------------------------------------------- arms


def arm(rng, seat, sc, cams, lift_at):
    """Another player's forearm and hand resting on the table at `seat`, sleeve or bare, solved with mh_hand's
    rig in the seat's frame (person at -Y facing +Y) and moved into place. None if it would show the cut
    shoulder in any of `cams` or shows in none of them; the caller removes what a failed arm leaves in the scene."""
    import mh_hand as mh

    M = seat_matrix(seat)
    right = rng.random() < 0.6
    b = rng.uniform(-0.15, 0.15)
    Sh = Vector((b + 0.19, -rng.uniform(0.18, 0.32), rng.uniform(0.28, 0.40)))
    Wt = Vector((b + rng.uniform(0.0, 0.2), rng.uniform(0.07, 0.22), 0))
    Mx = Matrix.Scale(-1, 4, Vector((1, 0, 0)))
    world = M if right else M @ Mx
    sh_w, w_w = world @ Sh, world @ Wt
    mid_w = world @ Sh.lerp(Wt, 0.7)
    lift = lift_at(w_w.x, w_w.y)
    if any(in_frame(sc, c, sh_w, 0.03) for c in cams) or not any(
        in_frame(sc, c, w_w) or in_frame(sc, c, mid_w) for c in cams
    ):
        return None
    for c in cams:
        cp = c.matrix_world.translation
        if min((p - cp).length for p in (sh_w, mid_w, w_w)) < 0.5:  # an arm right at the lens fills the photo
            return None
    base, rig = mh._human(rng, rng.random())
    bpy.context.view_layer.update()
    R = mh.Rest(base, rig)
    t = Sh - R.head["upperarm01.R"]
    d = Vector((Wt.x - Sh.x, Wt.y - Sh.y, 0)).normalized()
    d = Matrix.Rotation(rng.uniform(0.15, 0.6), 3, "Z") @ d  # the hand turned in a little
    a2 = (d - Vector((0, 0, math.sin(0.08)))).normalized()
    n2 = Vector((0, 0, -1))
    n2 = (n2 - n2.dot(a2) * a2).normalized()
    Rot = mh._frame3(a2, n2) @ mh._frame3(R.along, R.npalm).transposed()
    D = {}
    for f in range(2, 6):
        D.update(mh._finger(R, f, rng.uniform(5, 20), rng.uniform(10, 30), rng.uniform(5, 15)))
    W0 = R.head["wrist.R"]
    pts = [Rot @ (p - W0) for p in mh._pts(R, {n: D.get(n, Matrix.Identity(4)) for n in mh.HAND}, mh.HAND)]
    # The drawn skin ends 5 to 9 mm above the lowest of these points (measured on 67 hands), so a hand clears every pile
    # (3.4 mm at most) even straight on the table.
    Wt.z = lift + 0.001 - min(p.z for p in pts)
    Hfull = Matrix.Translation(Wt - t) @ Rot.to_4x4() @ Matrix.Translation(-W0)
    res = mh._arm(R, Hfull, Sh.z, Vector((0, 0, 50)), t, rng)
    if res is None:
        return None
    _, Darm, _ = res
    E = Darm["lowerarm01.R"] @ R.head["lowerarm01.R"] + t
    full = dict(Darm)
    for nm in mh.HAND:
        full[nm] = Hfull @ D.get(nm, Matrix.Identity(4))
    mh._apply(rig, full)
    a, _ = mh._bake(base, rig, t)
    a.name = "arm"
    objs = [a]
    sl = sleeve(a, Sh, E, Wt, rng)
    if sl:
        objs.append(sl)
    for o in objs:
        o.data.transform(world)
        if not right:
            o.data.flip_normals()
    return objs


def sleeve(a, Sh, E, W, rng):
    """A long sleeve (maybe pushed up), a short one or none: the arm's own skin from the shoulder down to the
    cuff, pushed out a few millimetres and given a cloth material."""
    r = rng.random()
    if r < 0.25:
        return None
    cut = rng.uniform(1.55, 1.88) if r < 0.75 else rng.uniform(0.35, 0.7)
    import bmesh

    def along(p):
        best = None
        for k, (u, v) in enumerate(((Sh, E), (E, W))):
            uv = v - u
            s = max(0, min(1, (p - u).dot(uv) / uv.length_squared))
            q = u + uv * s
            dd = (p - q).length
            if best is None or dd < best[0]:
                best = (dd, k + s, q)
        return best

    bm = bmesh.new()
    bm.from_mesh(a.data)
    info = {v: along(v.co) for v in bm.verts}
    bmesh.ops.delete(bm, geom=[f for f in bm.faces if any(info[v][1] > cut for v in f.verts)], context="FACES")
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context="VERTS")
    if not bm.faces:
        bm.free()
        return None
    loose = rng.uniform(0.004, 0.009)
    for v in bm.verts:
        dd, s, q = info[v]
        v.co = q + (v.co - q).normalized() * (dd + loose * (0.7 + 0.5 * s / 2))
    me = bpy.data.meshes.new("sleeve")
    bm.to_mesh(me)
    bm.free()
    o = cl.link(bpy.data.objects.new("sleeve", me))
    me.materials.clear()
    col = rng.choice(FABRICS + [(0.05, 0.05, 0.06), (0.8, 0.8, 0.8), (0.1, 0.15, 0.35), (0.55, 0.1, 0.12)])
    me.materials.append(cl.mat("sleeve", col, rough=0.95, spec=0.25))
    for p in me.polygons:
        p.use_smooth = True
        p.material_index = 0
    so = o.modifiers.new("solid", "SOLIDIFY")
    so.thickness = 0.0015
    o.modifiers.new("subd", "SUBSURF").levels = 1
    return o


# ---------------------------------------------------------------- everything


def dress(T, h, rng, sc, cam, traits, pools, others, keep, mat_name):
    """Build the table, the other players' mats and cards, the central mat, strays, chairs, objects and arms.
    `keep` are world-XY polygons the scene's own things already cover."""
    global h_principled
    h_principled = h.principled
    placed = []
    blocked = [cl.as_poly(k) for k in keep]
    areas = []  # every player's place and the central one, with or without a mat
    laid = []  # (footprint, height) of the mats really there
    own = sc.objects.get("mat")
    names = [m for m in h.MATS if m != mat_name]
    rng.shuffle(names)
    for spec in T["mats"]:
        poly = cl.hull(cl.rect(spec["c"], MAT_W / 2, MAT_H / 2, spec["a"]))
        if spec.get("owner") == 0:
            areas.append(poly)
            if own:
                laid.append((poly_of(own), 0.0))
            continue
        z = MAT_T * sum(1 for p, _ in laid if cl.overlap(poly, p, gap=0))
        if spec["kind"] == "central":
            o = h.playmat("central", rng)
            o.name = "central_mat"
        else:
            o = h.playmat(names.pop(), rng)
            o.name = "omat"
        o.matrix_world = Matrix.Translation((*spec["c"], MAT_T / 2 + z)) @ Matrix.Rotation(spec["a"], 4, "Z")
        areas.append(poly)
        before = len(placed)
        if spec["kind"] == "central":
            placed += fill_central(h, o, rng, traits, others)
        else:
            placed += fill_mat(
                h, o, rng, traits, pools, spec["owner"], inverted=rng.random() < 0.15, overflow=rng.random() < 0.3
            )
        if T["no_mats"]:
            piles = [d for d in bpy.data.objects if d.get("central_pile")] if spec["kind"] == "central" else []
            for c in [p[0] for p in placed[before:]] + piles:
                c.location.z -= MAT_T + z
            bpy.data.objects.remove(o)
        else:
            laid.append((poly, z))
    bpy.context.view_layer.update()
    blocked += areas + [poly_of(o) for o, _, _ in placed]
    x0, x1, y0, y1 = T["rect"]

    def on_table(poly, margin=0.01):
        return all(x0 + margin < x < x1 - margin and y0 + margin < y < y1 - margin for x, y in poly)

    def height_at(x, y):
        return max([z + MAT_T for p, z in laid if inside((x, y), p)] + [0.0])

    # Strays: a face-up card or a small face-down hand put down, beside some mat.
    players = [m for m in T["mats"] if m["kind"] == "player"]
    for _ in range(rng.choice([0, 1, 1, 2, 3])):
        m = rng.choice(players)
        for _ in range(30):
            ang = rng.uniform(0, 2 * math.pi)
            c = (m["c"][0] + math.cos(ang) * rng.uniform(0.3, 0.45), m["c"][1] + math.sin(ang) * rng.uniform(0.18, 0.3))
            a = rng.uniform(0, 2 * math.pi)
            poly = cl.hull(cl.rect(c, CARD_W / 2 + 0.01, CARD_H / 2 + 0.01, a))
            if on_table(poly) and not any(cl.overlap(poly, b, gap=0.003) for b in blocked):
                break
        else:
            continue
        if rng.random() < 0.6:
            card = rng.choice(traits + others)
            o, z_of = h.card(card["image"], rng=rng)
            o.matrix_world = Matrix.Translation((*c, CARD_T / 2 + 2e-5)) @ Matrix.Rotation(a, 4, "Z")
            placed.append((o, z_of, card))
        else:
            for k in range(rng.randint(2, 6)):
                o, _ = h.card("classic/backs/traits.jpg", rng=rng)
                o.matrix_world = Matrix.Translation(
                    (c[0] + rng.gauss(0, 0.004), c[1] + rng.gauss(0, 0.004), CARD_T / 2 + 2e-5 + k * (CARD_T + 3e-5))
                ) @ Matrix.Rotation(a + rng.gauss(0, 0.08), 4, "Z")
        blocked.append(poly)

    created = table_top(sc, rng, T)
    # One camera, or several photographing the same table (scene.py --views): every check holds for all of them.
    cams = cam if isinstance(cam, list) else [cam]
    views = [
        (c.matrix_world.translation.copy(), c.matrix_world @ Vector((0, 0, -c.data.dof.focus_distance))) for c in cams
    ]
    for seat in T["seats"]:
        # no chair where the photographer stands
        if rng.random() < 0.85 and all(
            (seat_matrix(seat) @ Vector((0, -0.35, 0)) - cp).xy.length > 0.45 for cp, _ in views
        ):
            objs = chair(rng)
            M = (
                seat_matrix(seat)
                @ Matrix.Translation((rng.uniform(-0.12, 0.12), -rng.uniform(0.25, 0.5), -0.28 - rng.uniform(0, 0.03)))
                @ Matrix.Rotation(rng.gauss(0, 0.2), 4, "Z")
            )
            for o in objs:
                o.matrix_world = M @ o.matrix_world
            created += objs

    # Other players' arms resting on the table, at seats away from the photographer.
    arm_names = []
    seats = [s for s in T["seats"] if all(math.hypot(s["p"][0] - cp.x, s["p"][1] - cp.y) > 0.5 for cp, _ in views)]
    rng.shuffle(seats)
    want = rng.choice([0, 1, 1, 2, 2])
    for seat in seats:
        if want <= 0:
            break
        before = {o.name for o in bpy.data.objects}
        try:
            objs = arm(rng, seat, sc, cams, lambda x, y: height_at(x, y) + (0.003 if height_at(x, y) else 0.0))
        except Exception as e:  # never lose an image over a background arm
            print("NO ARM", e)
            objs = None
        if not objs:  # whatever it had built by then: a body, a rig, an arm not yet moved to its seat
            for o in [o for o in bpy.data.objects if o.name not in before]:
                bpy.data.objects.remove(o)
        if objs:
            arm_names += [o.name for o in objs]
            blocked.append(cl.footprint(objs))
            want -= 1
    # Everyday objects in the gaps. Tall ones never stand on the camera's line of sight to its target.

    def blocks_view(fp, rad, cam_p, tgt):
        cx, cy = sum(p[0] for p in fp) / len(fp), sum(p[1] for p in fp) / len(fp)
        a, b = Vector((cam_p.x, cam_p.y)), Vector((tgt.x, tgt.y))
        ab = b - a
        if ab.length < 1e-6:
            return (Vector((cx, cy)) - a).length < rad + 0.15
        s = max(0, min(1.3, (Vector((cx, cy)) - a).dot(ab) / ab.length_squared))
        return (a + ab * s - Vector((cx, cy))).length < rad + 0.12

    def place(objs, small=False):
        fp0 = cl.footprint(objs)
        rad = max(math.hypot(x, y) for x, y in fp0)
        tall = cl.bounds(objs)[1][2] > 0.03
        for _ in range(60):
            x, y = rng.uniform(x0 + rad, x1 - rad), rng.uniform(y0 + rad, y1 - rad)
            a = rng.uniform(0, 2 * math.pi)
            ca, sa = math.cos(a), math.sin(a)
            fp = [(x + px * ca - py * sa, y + px * sa + py * ca) for px, py in fp0]
            if not on_table(fp, 0.005):
                continue
            if tall and any(blocks_view(fp, rad, cp, tg) for cp, tg in views):
                continue
            # right under the lens it fills the photo
            if any(math.hypot(x - cp.x, y - cp.y) < rad + 0.35 for cp, _ in views):
                continue
            # small flat things (tokens) may lie on a mat, never on a card
            obstacles = blocked
            if small:
                obstacles = [b for b in blocked if not any(b is p for p in areas)]
            if any(cl.overlap(fp, b) for b in obstacles):
                continue
            cl.move(objs, x, y, height_at(x, y) if small else 0.0, a)
            blocked.append(fp)
            return fp
        return None

    pool = [it for it in cl.ITEMS if it[0] != "phone"] + EXTRA
    used = {}
    phones = []
    for _ in range(rng.randint(3, 10)):
        cands = [it for it in pool if used.get(it[0], 0) < it[3]]
        name, build, _, _ = rng.choices(cands, [it[2] for it in cands])[0]
        objs = cl.ground(build(rng))
        fp = place(objs, small=name == "token")
        if fp is None:
            for o in objs:
                bpy.data.objects.remove(o, do_unlink=True)
            continue
        used[name] = used.get(name, 0) + 1
        created += objs
        if name == "phone":
            phones.append(fp)
    if phones and rng.random() < 0.4:
        # A charger cable from the nearest table edge to a phone, if it can lie without crossing cards or mats.
        fp = rng.choice(phones)
        px, py = sum(p[0] for p in fp) / len(fp), sum(p[1] for p in fp) / len(fp)
        ex, ey = min(((x0, py), (x1, py), (px, y0), (px, y1)), key=lambda e: math.hypot(e[0] - px, e[1] - py))
        line = cl.hull([(ex, ey), (px, py), (ex + 0.004, ey + 0.004), (px + 0.004, py + 0.004)])
        if not any(cl.overlap(line, b, gap=0.002) for b in blocked if b is not fp):
            created += cable(rng, (ex, ey), (px + (ex - px) * 0.1, py + (ey - py) * 0.1), 0.0)
    if len(cams) == 1 and rng.random() < 0.1:
        cam_p, tgt = views[0]
        # The photographer's body: unseen by the camera, it only throws a soft shadow.
        # Behind the camera and clear of it: the labels' ray casts would hit it too.
        back = (cam_p - tgt).xy.normalized() if (cam_p - tgt).xy.length > 1e-3 else Vector((0, -1))
        bpy.ops.mesh.primitive_uv_sphere_add(
            segments=24, ring_count=12, radius=1, location=(cam_p.x + back.x * 0.5, cam_p.y + back.y * 0.5, cam_p.z)
        )
        b = bpy.context.object
        b.name = "clutter_shadow"
        b.scale = (rng.uniform(0.18, 0.25), rng.uniform(0.1, 0.15), rng.uniform(0.3, 0.4))
        b.data.materials.append(cl.mat("shadow", (0.2, 0.2, 0.2), rough=1.0))
        b.visible_camera = b.visible_glossy = b.visible_transmission = False

    return placed, arm_names
