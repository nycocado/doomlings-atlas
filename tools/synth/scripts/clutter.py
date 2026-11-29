"""Table clutter: drinks, a phone, the game box, score paper and pens, snacks, and now and then the
photographer's shadow. Inside Blender, table.py places ITEMS on the game table; add_clutter, which scatters
them around a single play area, is no longer used by the scenes.

    add_clutter(rng, keep_out, table_z=0.0, density=1.0) -> list of the objects it created

The player is assumed to sit at -Y of the play area (scene.py's convention), so only flat things go on that side:
anything taller would stand between the camera and the cards.
"""

import glob
import math
import os

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector

S = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.normpath(f"{S}/../../assets/doomlings")
MODELS = f"{S}/dl/models"
CARD_W, CARD_H, CARD_T, CARD_R = 0.063, 0.088, 0.0003, 0.003
MAT_W, MAT_H, MAT_T = 0.56, 0.28, 0.002
STRIP = 0.03145
GAP = 0.006  # minimum gap between footprints, metres
FLAT = 0.03  # objects lower than this may sit on the player's side


# ---------------------------------------------------------------- 2D geometry


def hull(pts):
    """Convex hull, counter-clockwise (Andrew's monotone chain): Blender's Python has no shapely or scipy."""
    p = sorted(set((round(x, 5), round(y, 5)) for x, y in pts))
    if len(p) < 3:
        return p

    def half(seq):
        h = []
        for q in seq:
            while (
                len(h) >= 2
                and (h[-1][0] - h[-2][0]) * (q[1] - h[-2][1]) - (h[-1][1] - h[-2][1]) * (q[0] - h[-2][0]) <= 0
            ):
                h.pop()
            h.append(q)
        return h

    lo, up = half(p), half(reversed(p))
    return lo[:-1] + up[:-1]


def overlap(a, b, gap=GAP):
    """True unless a separating axis keeps the convex polygons at least `gap` apart."""
    for poly in (a, b):
        for i in range(len(poly)):
            (x1, y1), (x2, y2) = poly[i], poly[(i + 1) % len(poly)]
            n = (y1 - y2, x2 - x1)
            ln = math.hypot(*n) or 1
            pa = [(x * n[0] + y * n[1]) / ln for x, y in a]
            pb = [(x * n[0] + y * n[1]) / ln for x, y in b]
            if max(pa) + gap <= min(pb) or max(pb) + gap <= min(pa):
                return False
    return True


def rect(c, hw, hh, ang):
    ca, sa = math.cos(ang), math.sin(ang)
    return [(c[0] + x * ca - y * sa, c[1] + x * sa + y * ca) for x, y in ((-hw, -hh), (hw, -hh), (hw, hh), (-hw, hh))]


def as_poly(k):
    if len(k) == 4 and not hasattr(k[1], "__len__"):
        return hull(rect(*k))
    return hull([tuple(p[:2]) for p in k])


def footprint(objs):
    bpy.context.view_layer.update()  # a `location` set since the last update is not in matrix_world yet
    pts = []
    for o in objs:
        if o.type != "MESH":
            continue
        n = len(o.data.vertices)
        co = np.empty(n * 3)
        o.data.vertices.foreach_get("co", co)
        co = co.reshape(-1, 3)
        if n > 4000:
            co = co[:: n // 4000]
        m = np.array(o.matrix_world)
        w = co @ m[:3, :3].T + m[:3, 3]
        pts += [tuple(v) for v in w[:, :2]]
    return hull(pts)


def bounds(objs):
    bpy.context.view_layer.update()
    lo, hi = np.full(3, 1e9), np.full(3, -1e9)
    for o in objs:
        if o.type != "MESH":
            continue
        n = len(o.data.vertices)
        co = np.empty(n * 3)
        o.data.vertices.foreach_get("co", co)
        m = np.array(o.matrix_world)
        w = co.reshape(-1, 3) @ m[:3, :3].T + m[:3, 3]
        lo, hi = np.minimum(lo, w.min(0)), np.maximum(hi, w.max(0))
    return lo, hi


# ---------------------------------------------------------------- materials and meshes


def link(o):
    bpy.context.scene.collection.objects.link(o)
    return o


def mat(name, base=(0.8, 0.8, 0.8), rough=0.5, metal=0.0, coat=0.0, trans=0.0, ior=1.45, spec=0.5):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*base, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    b.inputs["Coat Weight"].default_value = coat
    b.inputs["Transmission Weight"].default_value = trans
    b.inputs["IOR"].default_value = ior
    b.inputs["Specular IOR Level"].default_value = spec
    return m


def rounded_alpha(m, hw, hh, r):
    """Alpha from a rounded rectangle in object XY, like scene.py's card and mat corners."""
    nt = m.node_tree
    n = nt.nodes
    tc = n.new("ShaderNodeTexCoord")
    ab = n.new("ShaderNodeVectorMath")
    ab.operation = "ABSOLUTE"
    sub = n.new("ShaderNodeVectorMath")
    sub.operation = "SUBTRACT"
    sub.inputs[1].default_value = (hw - r, hh - r, 10)
    mx = n.new("ShaderNodeVectorMath")
    mx.operation = "MAXIMUM"
    mx.inputs[1].default_value = (0, 0, 0)
    ln = n.new("ShaderNodeVectorMath")
    ln.operation = "LENGTH"
    lt = n.new("ShaderNodeMath")
    lt.operation = "LESS_THAN"
    lt.inputs[1].default_value = r + 1e-4
    nt.links.new(tc.outputs["Object"], ab.inputs[0])
    nt.links.new(ab.outputs[0], sub.inputs[0])
    nt.links.new(sub.outputs[0], mx.inputs[0])
    nt.links.new(mx.outputs[0], ln.inputs[0])
    nt.links.new(ln.outputs["Value"], lt.inputs[0])
    nt.links.new(lt.outputs[0], n["Principled BSDF"].inputs["Alpha"])


def textured(name, path, rough, spec=0.5, coat=0.0):
    m = mat(name, rough=rough, spec=spec, coat=coat)
    t = m.node_tree.nodes.new("ShaderNodeTexImage")
    t.image = bpy.data.images.load(path, check_existing=True)
    t.interpolation = "Cubic"
    m.node_tree.links.new(t.outputs["Color"], m.node_tree.nodes["Principled BSDF"].inputs["Base Color"])
    return m


def prism(name, pts, h, mats, smooth=False):
    """Extrude a 2D outline from z=0 to z=h. Top face gets material 0 with planar UVs over the outline's box,
    sides and bottom material 1."""
    me = bpy.data.meshes.new(name)
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new()
    xs, ys = [p[0] for p in pts], [p[1] for p in pts]
    x0, y0, sx, sy = min(xs), min(ys), max(xs) - min(xs), max(ys) - min(ys)
    bot = [bm.verts.new((x, y, 0)) for x, y in pts]
    top = [bm.verts.new((x, y, h)) for x, y in pts]
    ft = bm.faces.new(top)
    ft.material_index = 0
    fb = bm.faces.new(list(reversed(bot)))
    fb.material_index = 1
    for i in range(len(pts)):
        j = (i + 1) % len(pts)
        f = bm.faces.new([bot[i], bot[j], top[j], top[i]])
        f.material_index = 1
        f.smooth = smooth
    for f in (ft, fb):
        for l in f.loops:
            l[uv].uv = ((l.vert.co.x - x0) / sx, (l.vert.co.y - y0) / sy)
    bm.normal_update()
    bm.to_mesh(me)
    bm.free()
    o = link(bpy.data.objects.new(name, me))
    for m in mats:
        o.data.materials.append(m)
    return o


def round_rect(hw, hh, r, seg=6):
    pts = []
    for cx, cy, a0 in ((hw - r, hh - r, 0), (-hw + r, hh - r, 90), (-hw + r, -hh + r, 180), (hw - r, -hh + r, 270)):
        for k in range(seg + 1):
            a = math.radians(a0 + 90 * k / seg)
            pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def circle(r, n=48):
    return [(r * math.cos(2 * math.pi * k / n), r * math.sin(2 * math.pi * k / n)) for k in range(n)]


def lathe(name, prof, mats, seg=48, mat_of=None):
    """Revolve a (radius, z) profile about Z; a point with radius 0 closes the surface. `mat_of(i)` gives the
    material index of the band between profile points i and i+1."""
    me = bpy.data.meshes.new(name)
    bm = bmesh.new()
    rings = []
    for r, z in prof:
        if r == 0:
            rings.append([bm.verts.new((0, 0, z))])
        else:
            rings.append(
                [
                    bm.verts.new((r * math.cos(2 * math.pi * k / seg), r * math.sin(2 * math.pi * k / seg), z))
                    for k in range(seg)
                ]
            )
    for i in range(len(rings) - 1):
        a, b = rings[i], rings[i + 1]
        for k in range(seg):
            k2 = (k + 1) % seg
            if len(a) == 1:
                vs = [a[0], b[k], b[k2]]
            elif len(b) == 1:
                vs = [a[k], b[0], a[k2]]
            else:
                vs = [a[k], b[k], b[k2], a[k2]]
            f = bm.faces.new(vs)
            f.smooth = True
            f.material_index = mat_of(i) if mat_of else 0
    bm.normal_update()
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(me)
    bm.free()
    o = link(bpy.data.objects.new(name, me))
    for m in mats:
        o.data.materials.append(m)
    return o


def bevel(o, w):
    md = o.modifiers.new("bevel", "BEVEL")
    md.width = w
    md.segments = 2
    md.limit_method = "ANGLE"
    md.harden_normals = False
    return o


def move(objs, tx=0.0, ty=0.0, tz=0.0, rz=0.0):
    M = Matrix.Translation((tx, ty, tz)) @ Matrix.Rotation(rz, 4, "Z")
    bpy.context.view_layer.update()
    for o in objs:
        o.matrix_world = M @ o.matrix_world
    return objs


def ground(objs):
    """Centre a group on the origin in XY with its lowest point at z=0."""
    lo, hi = bounds(objs)
    return move(objs, -(lo[0] + hi[0]) / 2, -(lo[1] + hi[1]) / 2, -lo[2])


def top_at(o, x, y):
    """Height of `o`'s upper surface at world (x, y), for stacking a cup on a saucer or a pen on paper."""
    dg = bpy.context.evaluated_depsgraph_get()
    inv = o.matrix_world.inverted()
    org = inv @ Vector((x, y, 5))
    d = (inv.to_3x3() @ Vector((0, 0, -1))).normalized()
    hit, loc, _, _ = o.evaluated_get(dg).ray_cast(org, d)
    return (o.matrix_world @ loc).z if hit else None


def rest_on(lower, upper, radius):
    lo, _ = bounds(upper)
    hs = [
        top_at(lower, radius * math.cos(a), radius * math.sin(a))
        for a in np.linspace(0, 2 * math.pi, 8, endpoint=False)
    ]
    hs = [h for h in hs if h is not None]
    move(upper, tz=(max(hs) if hs else bounds([lower])[1][2]) - lo[2] + 2e-4)


# ---------------------------------------------------------------- Poly Haven models

_lib = {}


def model(asset, part=None, scale=1.0):
    """A copy of one mesh (or all meshes) of a downloaded Poly Haven glTF, sharing its mesh data. The glTF is
    imported once per file reset into a collection that is not in the scene."""
    objs = _lib.get(asset)
    try:
        ok = objs and all(o.name for o in objs)
    except ReferenceError:
        ok = False
    if not ok:
        before = set(bpy.data.objects)
        bpy.ops.import_scene.gltf(filepath=glob.glob(f"{MODELS}/{asset}/*.gltf")[0])
        new = [o for o in bpy.data.objects if o not in before]
        col = bpy.data.collections.new("clutter_lib_" + asset)
        for o in new:
            for c in list(o.users_collection):
                c.objects.unlink(o)
            col.objects.link(o)
        objs = _lib[asset] = [o for o in new if o.type == "MESH"]
    out = []
    for o in objs:
        if part and not o.name.startswith(f"{asset}_{part}") and not o.name == part:
            continue
        c = o.copy()
        c.parent = None
        c.matrix_world = o.matrix_world.copy()
        out.append(link(c))
    if scale != 1.0:
        for o in out:
            o.matrix_world = Matrix.Scale(scale, 4) @ o.matrix_world
    return ground(out)


# ---------------------------------------------------------------- the things on the table


def mug(rng):
    r, h, w = rng.uniform(0.038, 0.044), rng.uniform(0.085, 0.10), 0.004
    col = rng.choice(
        [
            (0.85, 0.84, 0.8),
            (0.9, 0.88, 0.82),
            (0.03, 0.03, 0.035),
            (0.05, 0.12, 0.35),
            (0.5, 0.06, 0.05),
            (0.12, 0.3, 0.18),
            (0.75, 0.55, 0.2),
        ]
    )
    m = mat("mug", col, rough=0.12, coat=0.6)
    body = lathe("mug", [(0, 0), (r - 0.003, 0), (r, 0.003), (r, h), (r - w, h), (r - w, 0.008), (0, 0.008)], [m])
    bpy.ops.mesh.primitive_torus_add(
        major_radius=0.026, minor_radius=0.0055, location=(r + 0.008, 0, h * 0.52), rotation=(math.pi / 2, 0, 0)
    )
    hd = bpy.context.object
    hd.name = "mug_handle"
    hd.scale.x = 0.75
    hd.data.materials.append(m)
    for p in hd.data.polygons:
        p.use_smooth = True
    objs = [body, hd]
    if rng.random() < 0.6:
        liquid = (
            mat("coffee", (0.06, 0.025, 0.01), rough=0.05)
            if rng.random() < 0.7
            else mat("tea", (0.35, 0.12, 0.03), rough=0.05)
        )
        d = prism("coffee", circle(r - w - 1e-4), 0.0005, [liquid, liquid])
        d.location.z = h * rng.uniform(0.6, 0.85)
        objs.append(d)
    return objs


def glass(rng):
    rb, rt, h = rng.uniform(0.028, 0.032), rng.uniform(0.033, 0.038), rng.uniform(0.09, 0.12)
    g = mat("glass", (1, 1, 1), rough=0.02, trans=1.0, ior=1.5)
    w = 0.0025
    body = lathe("glass", [(0, 0), (rb, 0), (rt, h), (rt - w, h), (rb - w, 0.008), (0, 0.008)], [g])
    objs = [body]
    if rng.random() < 0.75:
        f = rng.uniform(0.3, 0.8) * (h - 0.008)
        kind = rng.choice([(1, 1, 1), (0.35, 0.12, 0.04), (1.0, 0.6, 0.15), (0.9, 0.95, 0.85)])
        liq = mat("drink", kind, rough=0.0, trans=1.0, ior=1.33)
        rr = rb - w + (rt - rb) * f / h - 2e-4
        objs.append(lathe("drink", [(0, 0.0082), (rb - w - 2e-4, 0.0082), (rr, 0.0082 + f), (0, 0.0082 + f)], [liq]))
    return objs


def can(rng):
    r, h = 0.033, 0.115
    col = rng.choice(
        [
            (0.6, 0.02, 0.02),
            (0.02, 0.1, 0.45),
            (0.85, 0.85, 0.85),
            (0.05, 0.05, 0.05),
            (0.1, 0.45, 0.15),
            (0.9, 0.6, 0.05),
        ]
    )
    paint = mat("can_paint", col, rough=0.25, metal=0.5, coat=0.5)
    alu = mat("can_alu", (0.8, 0.8, 0.82), rough=0.25, metal=1.0)
    prof = [
        (0, 0.004),
        (0.025, 0.0),
        (r - 0.002, 0.0),
        (r, 0.01),
        (r, h - 0.012),
        (0.027, h - 0.002),
        (0.0265, h),
        (0.025, h - 0.003),
        (0, h - 0.003),
    ]
    return [lathe("can", prof, [paint, alu], mat_of=lambda i: 0 if i in (3,) else 1)]


def coaster(rng):
    m = (
        mat("cork", (0.45, 0.28, 0.14), rough=0.9, spec=0.2)
        if rng.random() < 0.6
        else mat("coaster", (0.08, 0.08, 0.09), rough=0.6)
    )
    sq = rng.random() < 0.4
    return prism("coaster", round_rect(0.047, 0.047, 0.006) if sq else circle(0.05), 0.004, [m, m])


def on_coaster(rng, drink):
    c = coaster(rng)
    d = drink(rng)
    ground([c])
    ground(d)
    rest_on(c, d, 0.0)
    return [c] + d


def cup_saucer(rng):
    s = model("tea_set_01", "saucer_circular_03")
    c = model("tea_set_01", "cup_small_01")
    move(c, rz=rng.uniform(0, 2 * math.pi))
    rest_on(s[0], c, 0.025)
    return s + c


def phone(rng):
    hw, hh, t = rng.uniform(0.034, 0.038), rng.uniform(0.073, 0.08), 0.008
    screen = mat("screen", (0.004, 0.004, 0.005), rough=0.03, coat=1.0)
    back = mat(
        "phone_back",
        rng.choice([(0.02, 0.02, 0.02), (0.6, 0.6, 0.62), (0.08, 0.1, 0.2), (0.7, 0.55, 0.5), (0.15, 0.25, 0.2)]),
        rough=rng.uniform(0.2, 0.5),
        coat=0.5,
    )
    frame = mat("phone_frame", (0.4, 0.4, 0.42), rough=0.3, metal=1.0)
    face_down = rng.random() < 0.3
    o = prism("phone", round_rect(hw, hh, 0.009), t, [back if face_down else screen, frame])
    bevel(o, 0.0012)
    if face_down:
        # the face down phone shows its back on top; its camera bump sits near a top corner
        b = prism("phone_cam", round_rect(0.013, 0.013, 0.004), 0.0015, [frame, frame])
        b.location = (hw - 0.019, hh - 0.019, t)
        return [o, b]
    return [o]


def game_box(rng):
    # The real Doomlings box art is not reproduced: a plain dark purple/blue box with a lid, at roughly its size.
    w, d, h = 0.145, 0.105, 0.05
    col = rng.choice([(0.1, 0.05, 0.22), (0.06, 0.06, 0.2), (0.14, 0.05, 0.2), (0.05, 0.04, 0.12)])
    lid_m = mat("box_lid", col, rough=0.45, coat=0.15)
    base_m = mat("box_base", tuple(c * 0.7 for c in col), rough=0.6)
    base = bevel(
        prism("box_base", round_rect(w / 2 - 0.0015, d / 2 - 0.0015, 0.002), h - 0.001, [base_m, base_m]), 0.0006
    )
    lid = bevel(prism("box_lid", round_rect(w / 2, d / 2, 0.002), h * 0.42, [lid_m, lid_m]), 0.0008)
    lid.location.z = h * 0.58 + 0.0005
    objs = [base, lid]
    if rng.random() < 0.25:  # lid off, lying next to the box
        lid.location = (0, d + 0.02, 0)
        lid.rotation_euler.y = 0
    return objs


def score_paper(rng):
    w, h = rng.choice([(0.148, 0.21), (0.105, 0.148), (0.21, 0.297)])
    m = mat("paper", (0.85, 0.85, 0.83), rough=0.85, spec=0.3)
    if rng.random() < 0.6:  # ruled lines
        nt = m.node_tree
        n = nt.nodes
        tc = n.new("ShaderNodeTexCoord")
        wv = n.new("ShaderNodeTexWave")
        wv.wave_profile = "SAW"
        wv.bands_direction = "Y"
        wv.inputs["Scale"].default_value = 1 / 0.007 / 2
        wv.inputs["Distortion"].default_value = 0
        ramp = n.new("ShaderNodeValToRGB")
        ramp.color_ramp.elements[0].position = 0.92
        ramp.color_ramp.elements[0].color = (0.85, 0.85, 0.83, 1)
        ramp.color_ramp.elements[1].color = (0.45, 0.6, 0.8, 1)
        nt.links.new(tc.outputs["Object"], wv.inputs["Vector"])
        nt.links.new(wv.outputs["Fac"], ramp.inputs[0])
        nt.links.new(ramp.outputs[0], n["Principled BSDF"].inputs["Base Color"])
    p = prism("paper", [(-w / 2, -h / 2), (w / 2, -h / 2), (w / 2, h / 2), (-w / 2, h / 2)], 0.0002, [m, m])
    objs = [p]
    if rng.random() < 0.7:
        pen = pen_any(rng)
        move(pen, rng.uniform(-w / 4, w / 4), rng.uniform(-h / 4, h / 4), 0, rng.uniform(0, math.pi))
        move(pen, tz=0.0002)
        objs += pen
    return objs


def pen_any(rng):
    return model("stationery_supplies", rng.choice(["pen_red", "pen_blue", "pen_fancy", "pencil_new_a", "pencil_used"]))


def notepad(rng):
    return model("office_notepads", rng.choice(["sticky_stack", "note_stack", "yellow_pad"]))


def bowl(rng):
    return model("wooden_bowl_01", scale=rng.uniform(0.5, 0.65))


def plate_croissant(rng):
    p = model("carved_wooden_plate", scale=0.8)
    c = model("croissant", scale=0.75)
    move(c, rz=rng.uniform(0, math.pi))
    rest_on(p[0], c, 0.0)
    return p + c


def fruit(rng):
    a = rng.choice(["food_apple_01", "lemon", "food_lime_01"])
    objs = model(a)
    if a != "food_apple_01":  # citrus lies on its side
        for o in objs:
            o.matrix_world = Matrix.Rotation(math.pi / 2, 4, "X") @ o.matrix_world
        ground(objs)
    return objs


TALL = {"bottle", "thermos", "jug"}
ITEMS = [  # name, builder, weight, at most per scene
    ("mug", lambda r: on_coaster(r, mug) if r.random() < 0.3 else mug(r), 3, 2),
    ("glass", lambda r: on_coaster(r, glass) if r.random() < 0.3 else glass(r), 3, 2),
    ("can", can, 1.5, 2),
    ("cup", cup_saucer, 1.2, 1),
    ("bottle", lambda r: model("wine_bottles_01", r.choice(["bordeaux", "alsace", "burgundy", "champagne"])), 0.8, 1),
    ("thermos", lambda r: model("plastic_thermos"), 0.3, 1),
    ("jug", lambda r: model("jug_01", scale=0.8), 0.3, 1),
    ("phone", phone, 3, 2),
    ("box", game_box, 2, 1),
    ("paper", score_paper, 2, 1),
    ("pen", pen_any, 1.5, 2),
    ("notepad", notepad, 0.8, 1),
    ("notebook", lambda r: model("binder_notebook", "binder_notebook_closed"), 0.6, 1),
    ("bowl", bowl, 1.2, 1),
    ("croissant", plate_croissant, 0.4, 1),
    ("fruit", fruit, 0.6, 2),
    ("spectacles", lambda r: model("round_spectacles"), 0.4, 1),
    ("watch", lambda r: model("digital_wrist_watch"), 0.3, 1),
]


# ---------------------------------------------------------------- placement


def add_clutter(rng, keep_out, table_z=0.0, density=1.0):
    """Scatter table clutter around `keep_out` (world XY polygons, or (centre_xy, half_w, half_h, angle) rectangles;
    each is replaced by its convex hull) and return the new objects. Nothing overlaps the keep-out areas or each other."""
    blocked = [as_poly(k) for k in keep_out]
    allp = [p for poly in blocked for p in poly] or [(0, 0)]
    x0, x1 = min(p[0] for p in allp), max(p[0] for p in allp)
    y0, y1 = min(p[1] for p in allp), max(p[1] for p in allp)
    created = []

    def try_place(objs, sides, d_mean, flat):
        fp0 = footprint(objs)
        rad = max(math.hypot(x, y) for x, y in fp0)
        for _ in range(40):
            side = rng.choices([s for s, _ in sides], [w for _, w in sides])[0]
            d = GAP + rad + min(rng.expovariate(1 / d_mean), 0.45)
            if side == "far":
                x, y = rng.uniform(x0 - 0.25, x1 + 0.25), y1 + d
            elif side == "near":
                x, y = rng.uniform(x0 - 0.2, x1 + 0.2), y0 - d
            elif side == "left":
                x, y = x0 - d, rng.uniform(y0 - 0.15, y1 + 0.3)
            else:
                x, y = x1 + d, rng.uniform(y0 - 0.15, y1 + 0.3)
            a = rng.uniform(0, 2 * math.pi)
            ca, sa = math.cos(a), math.sin(a)
            fp = [(x + px * ca - py * sa, y + px * sa + py * ca) for px, py in fp0]
            if not flat and min(p[1] for p in fp) < y0 - 0.02 and x0 < x < x1:
                continue
            if any(overlap(fp, b) for b in blocked):
                continue
            move(objs, x, y, table_z, a)
            blocked.append(fp)
            return True
        return False

    def discard(objs):
        for o in objs:
            bpy.data.objects.remove(o, do_unlink=True)

    n = int(round(rng.triangular(0, 6.5, 3) * density))
    used = {}
    for _ in range(n):
        pool = [it for it in ITEMS if used.get(it[0], 0) < it[3]]
        name, build, _, _ = rng.choices(pool, [it[2] for it in pool])[0]
        objs = ground(build(rng))
        h = bounds(objs)[1][2]
        flat = h < FLAT
        sides = [("far", 3), ("left", 2), ("right", 2)] + ([("near", 2)] if flat else [])
        if try_place(objs, sides, 0.06 if name not in TALL else 0.15, flat):
            used[name] = used.get(name, 0) + 1
            created += objs
        else:
            discard(objs)

    if rng.random() < 0.12 * min(density, 2):
        # The photographer's body: unseen by the camera, it only throws a soft shadow over the near side.
        bpy.ops.mesh.primitive_uv_sphere_add(
            segments=24,
            ring_count=12,
            radius=1,
            location=(
                (x0 + x1) / 2 + rng.uniform(-0.25, 0.25),
                y0 - rng.uniform(0.1, 0.3),
                table_z + rng.uniform(0.45, 0.7),
            ),
        )
        b = bpy.context.object
        b.name = "clutter_shadow"
        b.scale = (rng.uniform(0.18, 0.25), rng.uniform(0.1, 0.15), rng.uniform(0.3, 0.4))
        b.data.materials.append(mat("shadow", (0.2, 0.2, 0.2), rough=1.0))
        b.visible_camera = b.visible_glossy = b.visible_transmission = False
        created.append(b)

    for o in created:
        o["clutter"] = True
    return created
