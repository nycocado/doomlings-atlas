"""Synthetic phone photos of Doomlings cards. Run inside Blender:

python3 scripts/bl.py -P scripts/scene.py -- --scene C --start 0 --count 4 --seed 7
"""

import json
import math
import os
import random
import sys

import bmesh
import bpy
from bpy_extras.object_utils import world_to_camera_view
from mathutils import Euler, Matrix, Vector

S = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.normpath(f"{S}/../../assets/doomlings")
sys.path.insert(0, S + "/scripts")

from draws import draw  # noqa: E402

CARD_W, CARD_H, CARD_T, CARD_R = 0.063, 0.088, 0.0003, 0.003
MAT_W, MAT_H, MAT_T = 0.56, 0.28, 0.002
# Measured with Hough circles on every trait image of every set: the same place in all of them.
POINTS_UV, POINTS_R = (0.193, 0.866), 0.125
RES = (2000, 1500)

LIGHTINGS = ["comfy_cafe", "combination_room", "cloudy_vondelpark", "aft_lounge"]
SURFACES = ["wood_table_worn", "wood_table_001", "black_plastic", "fabric_pattern_07", "laminate_floor_02"]
MATS = ["player-beach", "player-castle", "player-desert", "player-iceberg", "player-space", "player-tropical"]

# Player mat layout, measured on the 3125x1525 mat image and mapped to its 56 x 28 cm size:
# five columns of eight strips, a Gene Pool area top right and two dominant slots bottom right.
# The player sits at the mat's bottom edge (-Y).
COL_X = [0.0459, 0.1243, 0.2027, 0.2811, 0.3595]  # column centres, metres from the left edge
GRID_BOTTOM, STRIP = 0.2654, 0.03145  # metres from the top edge
GENE_POOL_AT = (0.476, 0.0674)
DOMINANT_AT = [(0.4368, 0.2058), (0.5152, 0.2058)]


def mat_to_local(xm, ym):
    return Vector((xm - MAT_W / 2, MAT_H / 2 - ym))


# ---------------------------------------------------------------- data


def load_cards():
    """Every set's cards: (traits, Gene Pools, every other kind). Only Classic prints Gene Pools."""
    import glob

    cards = [c for f in sorted(glob.glob(f"{ASSETS}/*/cards.json")) for c in json.load(open(f))]
    traits = [c for c in cards if c["type"] == "trait"]
    pools = [c for c in cards if c["type"] == "gene-pool"]
    others = [c for c in cards if c["type"] not in ("trait", "gene-pool")]
    return traits, pools, others


def color_of(card):
    return card["colors"][0] if card["colors"] else "colorless"


# ---------------------------------------------------------------- scene setup

DEVICES = ["OPTIX", "CUDA", "HIP", "ONEAPI", "METAL"]
_device = []


def pick_device():
    """The first of DEVICES this machine has, or the one SYNTH_DEVICE names (CPU included); "GPU" or "CPU"."""
    prefs = bpy.context.preferences.addons["cycles"].preferences
    if not _device:
        want = os.environ.get("SYNTH_DEVICE", "").upper()
        if want and want not in DEVICES + ["CPU"]:
            sys.exit(f"SYNTH_DEVICE={want}: expected one of {', '.join(DEVICES + ['CPU'])}")
        found = next((t for t in ([want] if want else DEVICES) if t != "CPU" and prefs.get_devices_for_type(t)), "CPU")
        if want and found != want:
            sys.exit(f"SYNTH_DEVICE={want}: Blender finds no such device here")
        _device.append(found)
        print("DEVICE", found, flush=True)
    t = _device[0]
    if t == "CPU":
        return "CPU"
    prefs.compute_device_type = t
    prefs.get_devices()
    for d in prefs.devices:
        d.use = d.type == t
    return "GPU"


def reset(samples):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.device = pick_device()
    sc.cycles.samples = samples
    sc.cycles.use_denoising = True
    sc.cycles.denoiser = "OPENIMAGEDENOISE"
    sc.cycles.max_bounces = 6
    sc.render.resolution_x, sc.render.resolution_y = RES
    sc.render.image_settings.file_format = "PNG"
    sc.view_settings.view_transform = "AgX"
    # Plain AgX fades bright colours like film; phones keep them punchy.
    sc.view_settings.look = "AgX - Punchy"
    return sc


def img(path):
    return bpy.data.images.load(path, check_existing=True)


def rounded_mask(nt, half_w, half_h, r):
    """Alpha 1 inside a rounded rectangle in object XY, 0 outside: rounds card and mat corners."""
    n = nt.nodes
    tc = n.new("ShaderNodeTexCoord")
    ab = n.new("ShaderNodeVectorMath")
    ab.operation = "ABSOLUTE"
    nt.links.new(tc.outputs["Object"], ab.inputs[0])
    sub = n.new("ShaderNodeVectorMath")
    sub.operation = "SUBTRACT"
    sub.inputs[1].default_value = (half_w - r, half_h - r, 10)
    nt.links.new(ab.outputs[0], sub.inputs[0])
    mx = n.new("ShaderNodeVectorMath")
    mx.operation = "MAXIMUM"
    mx.inputs[1].default_value = (0, 0, 0)
    nt.links.new(sub.outputs[0], mx.inputs[0])
    ln = n.new("ShaderNodeVectorMath")
    ln.operation = "LENGTH"
    nt.links.new(mx.outputs[0], ln.inputs[0])
    lt = n.new("ShaderNodeMath")
    lt.operation = "LESS_THAN"
    lt.inputs[1].default_value = r + 1e-4  # side faces sit exactly on the edge: keep them inside
    nt.links.new(ln.outputs["Value"], lt.inputs[0])
    return lt.outputs[0]


def principled(
    name,
    base=None,
    image=None,
    rough=0.5,
    coat=0.0,
    coat_rough=0.1,
    mask=None,
    normal_img=None,
    normal_scale=None,
    normal_strength=0.2,
    uv_scale=None,
):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    bsdf = nt.nodes["Principled BSDF"]
    bsdf.inputs["Roughness"].default_value = rough
    bsdf.inputs["Coat Weight"].default_value = coat
    bsdf.inputs["Coat Roughness"].default_value = coat_rough
    vec = None
    if uv_scale:
        tc = nt.nodes.new("ShaderNodeTexCoord")
        mp = nt.nodes.new("ShaderNodeMapping")
        mp.inputs["Scale"].default_value = uv_scale
        nt.links.new(tc.outputs["UV"], mp.inputs["Vector"])
        vec = mp.outputs[0]
    if image:
        t = nt.nodes.new("ShaderNodeTexImage")
        t.image = img(image)
        t.interpolation = "Cubic"
        if vec:
            nt.links.new(vec, t.inputs[0])
        nt.links.new(t.outputs["Color"], bsdf.inputs["Base Color"])
    elif base:
        bsdf.inputs["Base Color"].default_value = (*base, 1)
    if normal_img:
        t = nt.nodes.new("ShaderNodeTexImage")
        t.image = img(normal_img)
        t.image.colorspace_settings.name = "Non-Color"
        if normal_scale:
            tc = nt.nodes.new("ShaderNodeTexCoord")
            mp = nt.nodes.new("ShaderNodeMapping")
            mp.inputs["Scale"].default_value = normal_scale
            nt.links.new(tc.outputs["UV"], mp.inputs["Vector"])
            nt.links.new(mp.outputs[0], t.inputs[0])
        elif vec:
            nt.links.new(vec, t.inputs[0])
        nm = nt.nodes.new("ShaderNodeNormalMap")
        nm.inputs["Strength"].default_value = normal_strength
        nt.links.new(t.outputs["Color"], nm.inputs["Color"])
        nt.links.new(nm.outputs[0], bsdf.inputs["Normal"])
    if mask is not None:
        out = rounded_mask(nt, *mask)
        nt.links.new(out, bsdf.inputs["Alpha"])
    return m


def world(sc, name, strength, rot):
    w = bpy.data.worlds.new("w")
    sc.world = w
    w.use_nodes = True
    nt = w.node_tree
    env = nt.nodes.new("ShaderNodeTexEnvironment")
    env.image = img(f"{S}/dl/hdri/{name}.hdr")
    tc = nt.nodes.new("ShaderNodeTexCoord")
    mp = nt.nodes.new("ShaderNodeMapping")
    mp.inputs["Rotation"].default_value = (0, 0, rot)
    nt.links.new(tc.outputs["Generated"], mp.inputs[0])
    nt.links.new(mp.outputs[0], env.inputs[0])
    bg = nt.nodes["Background"]
    bg.inputs["Strength"].default_value = strength
    nt.links.new(env.outputs["Color"], bg.inputs["Color"])


def surface(sc, name, rng):
    bpy.ops.mesh.primitive_plane_add(size=4, location=(0, 0, 0))
    o = bpy.context.object
    o.name = "table"
    # Tiles across the 4 m plane, sized to real objects: wood tiles of 1-1.6 m, tablecloth checks of 2-3 cm.
    s = rng.uniform(14, 20) if name.startswith("fabric") else rng.uniform(2.5, 4.0)
    if name == "black_plastic":
        m = principled("table", base=(0.012, 0.012, 0.013), rough=0.42)
    else:
        t = f"{S}/dl/tex/{name}"
        m = principled(
            "table",
            image=f"{t}_diff.jpg",
            rough=0.6,
            normal_img=f"{t}_nor.jpg",
            uv_scale=(s, s, 1),
            normal_strength=0.5,
        )
        rt = m.node_tree.nodes.new("ShaderNodeTexImage")
        rt.image = img(f"{t}_rough.jpg")
        rt.image.colorspace_settings.name = "Non-Color"
        mp = [n for n in m.node_tree.nodes if n.type == "MAPPING"][0]
        m.node_tree.links.new(mp.outputs[0], rt.inputs[0])
        m.node_tree.links.new(rt.outputs["Color"], m.node_tree.nodes["Principled BSDF"].inputs["Roughness"])
    o.data.materials.append(m)
    o.rotation_euler.z = rng.uniform(0, math.pi)
    return o


def slab(name, w, h, t, nx, ny, bend=0.0, bend_axis="x"):
    """A thin box as a subdivided grid, top at +t/2. Faces: 0 top, 1 bottom, 2 sides.
    `bend` is the sag in metres at the far edges along `bend_axis` (a parabola)."""
    me = bpy.data.meshes.new(name)
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new()

    def z_of(x, y):
        a = (x / (w / 2)) if bend_axis == "x" else (y / (h / 2))
        return bend * a * a

    grids = {}
    for side, sz in (("top", t / 2), ("bot", -t / 2)):
        g = [
            [
                bm.verts.new(
                    (-w / 2 + w * i / nx, -h / 2 + h * j / ny, sz + z_of(-w / 2 + w * i / nx, -h / 2 + h * j / ny))
                )
                for j in range(ny + 1)
            ]
            for i in range(nx + 1)
        ]
        grids[side] = g
    bm.verts.ensure_lookup_table()
    for side, mi in (("top", 0), ("bot", 1)):
        g = grids[side]
        for i in range(nx):
            for j in range(ny):
                vs = [g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1]]
                if side == "bot":
                    vs.reverse()
                f = bm.faces.new(vs)
                f.material_index = mi
                for l in f.loops:
                    x, y = l.vert.co.x, l.vert.co.y
                    u = x / w + 0.5
                    l[uv].uv = (u if side == "top" else 1 - u, y / h + 0.5)
    t_, b_ = grids["top"], grids["bot"]
    ring = (
        [(i, 0) for i in range(nx)]
        + [(nx, j) for j in range(ny)]
        + [(i, ny) for i in range(nx, 0, -1)]
        + [(0, j) for j in range(ny, 0, -1)]
    )
    for k, (i, j) in enumerate(ring):
        i2, j2 = ring[(k + 1) % len(ring)]
        f = bm.faces.new([t_[i][j], b_[i][j], b_[i2][j2], t_[i2][j2]])
        f.material_index = 2
    bm.normal_update()
    bm.to_mesh(me)
    bm.free()
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    # Smooth the faces so a bent card shades evenly, but keep the 0.3 mm sides flat: smoothing them
    # into the face makes the card look bevelled and puffy.
    for p in o.data.polygons:
        p.use_smooth = p.material_index != 2
    return o, z_of


_card_mats = {}


def card(image_rel, back="traits", bend=0.0, rng=None):
    key = image_rel
    if key not in _card_mats:
        face = principled(
            "face_" + key,
            image=f"{ASSETS}/{image_rel}",
            rough=0.32,
            coat=0.35,
            coat_rough=0.12,
            mask=(CARD_W / 2, CARD_H / 2, CARD_R),
        )
        _card_mats[key] = face
    if "back_" + back not in _card_mats:
        _card_mats["back_" + back] = principled(
            "back_" + back,
            image=f"{ASSETS}/classic/backs/{back}.jpg",
            rough=0.32,
            coat=0.35,
            coat_rough=0.12,
            mask=(CARD_W / 2, CARD_H / 2, CARD_R),
        )
        _card_mats["edge"] = principled(
            "edge", base=(0.75, 0.75, 0.72), rough=0.7, mask=(CARD_W / 2, CARD_H / 2, CARD_R)
        )
    axis = rng.choice("xy") if (bend and rng) else "x"
    o, z_of = slab("card", CARD_W, CARD_H, CARD_T, 12 if bend else 1, 16 if bend else 1, bend, axis)
    o["bend"], o["bend_axis"] = bend, axis
    for m in (_card_mats[key], _card_mats["back_" + back], _card_mats["edge"]):
        o.data.materials.append(m)
    o["z_of"] = 0  # marker
    o["image"] = image_rel
    o.pass_index = 1
    return o, z_of


def deck(n, rng, back="traits"):
    """A face-down draw pile built card by card, each slightly off and turned, so its sides show the
    uneven layered edges of a real deck. Returns an empty at the pile's centre; its children are the cards."""
    gap = 0.00002
    t = n * (CARD_T + gap)
    if "deck_back_" + back not in _card_mats:
        _card_mats["deck_back_" + back] = principled(
            "deck_back",
            image=f"{ASSETS}/classic/backs/{back}.jpg",
            rough=0.32,
            coat=0.35,
            coat_rough=0.12,
            mask=(CARD_W / 2, CARD_H / 2, CARD_R),
        )
    if "deck_edge" not in _card_mats:
        e = principled("deck_edge", base=(0.8, 0.8, 0.77), rough=0.9, mask=(CARD_W / 2, CARD_H / 2, CARD_R))
        e.node_tree.nodes["Principled BSDF"].inputs["Specular IOR Level"].default_value = 0.15
        _card_mats["deck_edge"] = e
    root = bpy.data.objects.new("deck", None)
    bpy.context.scene.collection.objects.link(root)
    me = None
    for k in range(n):
        if me is None:
            proto, _ = slab("deck_card", CARD_W, CARD_H, CARD_T, 1, 1)
            for m in (_card_mats["deck_back_" + back], _card_mats["deck_back_" + back], _card_mats["deck_edge"]):
                proto.data.materials.append(m)
            me, c = proto.data, proto
        else:
            c = bpy.data.objects.new("deck_card", me)
            bpy.context.scene.collection.objects.link(c)
        # A squared-up deck is still off by a fraction of a millimetre per card, with the odd card further out.
        far = rng.random() < 0.06
        c.location = (
            rng.gauss(0, 0.0012 if far else 0.0004),
            rng.gauss(0, 0.0012 if far else 0.0004),
            -t / 2 + CARD_T / 2 + k * (CARD_T + gap),
        )
        c.rotation_euler.z = rng.gauss(0, 0.012 if far else 0.004)
        c.parent = root
    root["thickness"] = t
    return root


def playmat(name, rng):
    o, _ = slab("mat", MAT_W, MAT_H, MAT_T, 1, 1)
    top = principled(
        "mat",
        image=f"{ASSETS}/playmats/{name}.jpg",
        rough=0.9,
        normal_img=f"{S}/dl/tex/fabric_pattern_07_nor.jpg",
        normal_scale=(40, 20, 1),
        normal_strength=0.25,
        mask=(MAT_W / 2, MAT_H / 2, 0.012),
    )
    # Neoprene cloth is matte: keep its specular low so it never glares like plastic.
    top.node_tree.nodes["Principled BSDF"].inputs["Specular IOR Level"].default_value = 0.15
    rubber = principled("rubber", base=(0.02, 0.02, 0.02), rough=0.9, mask=(MAT_W / 2, MAT_H / 2, 0.012))
    for m in (top, rubber, rubber):
        o.data.materials.append(m)
    o.location.z = MAT_T / 2
    return o


def camera(sc, loc, target, rng, focus_obj=None, lens=26):
    cd = bpy.data.cameras.new("cam")
    cd.lens = lens
    cd.sensor_width = 36
    cd.clip_start = 0.01  # Blender clips at 10 cm by default; a hand that close shows its inside
    cd.dof.use_dof = True
    # A phone's tiny sensor at f/1.8 has about the depth of field of full frame at f/8-f/11.
    cd.dof.aperture_fstop = rng.uniform(7, 11)
    cam = bpy.data.objects.new("cam", cd)
    sc.collection.objects.link(cam)
    sc.camera = cam
    cam.location = loc
    q = (Vector(target) - Vector(loc)).to_track_quat("-Z", "Y")
    cam.rotation_euler = (
        (q @ Euler((0, 0, rng.uniform(-0.15, 0.15))).to_quaternion()).to_euler() if False else q.to_euler()
    )
    cam.rotation_euler.rotate_axis("Z", rng.uniform(-0.12, 0.12))
    cd.dof.focus_distance = (Vector(target) - Vector(loc)).length
    return cam


def lights(sc, lighting, rng):
    strength = {"comfy_cafe": 1.4, "combination_room": 1.0, "cloudy_vondelpark": 0.9, "aft_lounge": 1.0}[lighting]
    world(sc, lighting, strength * rng.uniform(0.7, 1.3), rng.uniform(0, 2 * math.pi))
    if lighting == "aft_lounge":
        # Hard light: a small bright source that makes the card coating glare.
        ld = bpy.data.lights.new("sun", "SUN")
        ld.energy = rng.uniform(2.5, 4.5)
        ld.angle = math.radians(1)
        sun = bpy.data.objects.new("sun", ld)
        sc.collection.objects.link(sun)
        sun.rotation_euler = (rng.uniform(0.3, 0.8), 0, rng.uniform(0, 2 * math.pi))
    if lighting == "comfy_cafe" and rng.random() < 0.7:
        # Night at home: a warm ceiling lamp above the table.
        ld = bpy.data.lights.new("lamp", "POINT")
        ld.energy = rng.uniform(40, 90)
        ld.shadow_soft_size = 0.08
        ld.color = (1.0, 0.78, 0.55)
        lamp = bpy.data.objects.new("lamp", ld)
        sc.collection.objects.link(lamp)
        lamp.location = (rng.uniform(-0.6, 0.6), rng.uniform(-0.3, 0.6), rng.uniform(1.0, 1.5))


def flash(sc, cam, target, lighting, rng):
    """The phone's flash, in some photos: more often in the dim night scene, where phones fire it on their own.
    A tiny LED next to the lens gives hard shadows and a strong glare on the card coating; the phone then
    exposes for the flash, so the room goes darker."""
    if os.environ.get("FLASH") != "1" and rng.random() >= (0.45 if lighting == "comfy_cafe" else 0.12):
        return False
    ld = bpy.data.lights.new("flash", "SPOT")
    d = (Vector(target) - cam.matrix_world.translation).length
    ld.energy = rng.uniform(25, 55) * d * d  # keeps the flash about as strong on the subject at any distance
    ld.shadow_soft_size = 0.002
    ld.spot_size = math.radians(110)
    ld.spot_blend = 0.6
    ld.color = (1.0, 0.97, 0.93)
    f = bpy.data.objects.new("flash", ld)
    sc.collection.objects.link(f)
    f.matrix_world = cam.matrix_world @ Matrix.Translation((rng.choice((-1, 1)) * 0.008, 0.006, 0))
    bg = sc.world.node_tree.nodes["Background"].inputs["Strength"]
    bg.default_value *= rng.uniform(0.35, 0.7)
    for o in sc.objects:
        if o.type == "LIGHT" and o.name != "flash":
            o.data.energy *= rng.uniform(0.35, 0.7)
    return True


# ---------------------------------------------------------------- labels


def face_point(o, z_of, x, y):
    return o.matrix_world @ Vector((x, y, CARD_T / 2 + z_of(x, y) + 1e-5))


def in_rounded(x, y):
    dx, dy = max(abs(x) - (CARD_W / 2 - CARD_R), 0), max(abs(y) - (CARD_H / 2 - CARD_R), 0)
    return math.hypot(dx, dy) <= CARD_R


def visible(sc, dg, cam, p, target):
    co = world_to_camera_view(sc, cam, p)
    if not (0 <= co.x <= 1 and 0 <= co.y <= 1 and co.z > 0):
        return False, None
    o = cam.matrix_world.translation
    d = p - o
    hit, loc, _, _, obj, _ = sc.ray_cast(dg, o, d.normalized(), distance=d.length + 1e-3)
    if not hit:
        return True, None
    if obj.name == target.name and (loc - p).length < 1.5e-3:
        return True, None
    return False, obj.name


def to_px(sc, cam, p):
    co = world_to_camera_view(sc, cam, p)
    return [round(co.x * RES[0], 1), round((1 - co.y) * RES[1], 1)]


def label_card(sc, cam, o, z_of, card_id, face_up, has_points, hand_names):
    dg = bpy.context.evaluated_depsgraph_get()
    hw, hh = CARD_W / 2, CARD_H / 2
    corners = [to_px(sc, cam, face_point(o, z_of, x, y)) for x, y in ((-hw, hh), (hw, hh), (hw, -hh), (-hw, -hh))]
    tot = vis = 0
    by_hand = False
    for i in range(21):
        for j in range(29):
            x, y = -hw + CARD_W * (i + 0.5) / 21, -hh + CARD_H * (j + 0.5) / 29
            if not in_rounded(x, y):
                continue
            tot += 1
            ok, blocker = visible(sc, dg, cam, face_point(o, z_of, x, y), o)
            vis += ok
            by_hand |= blocker in hand_names
    pc = None
    if face_up and has_points:
        cx, cy = (POINTS_UV[0] - 0.5) * CARD_W, (0.5 - POINTS_UV[1]) * CARD_H
        r = POINTS_R * CARD_W
        c_px = to_px(sc, cam, face_point(o, z_of, cx, cy))
        e_px = to_px(sc, cam, face_point(o, z_of, cx + r, cy))
        n = ok_n = 0
        for k in range(48):
            rr = r * math.sqrt((k + 0.5) / 48)
            a = k * 2.39996
            ok, _ = visible(sc, dg, cam, face_point(o, z_of, cx + rr * math.cos(a), cy + rr * math.sin(a)), o)
            n += 1
            ok_n += ok
        pc = {"center": c_px, "radius_px": round(math.dist(c_px, e_px), 1), "visible": ok_n / n >= 0.6}
    return {
        "id": card_id,
        "face_up": face_up,
        "corners": corners,
        "height_mm": round(face_point(o, z_of, 0, 0).z * 1000, 2),
        "visible_fraction": round(vis / max(tot, 1), 3),
        "points_circle": pc,
        "occluded_by_hand": by_hand,
    }


def render(sc, name, labels):
    """Render the photo and write its label. Both are moved into place once whole, the label last, so a run cut off
    anywhere leaves no half file, and an image with a label is always finished."""
    raw, label = f"{S}/out/raw/{name}.png", f"{S}/out/labels/{name}.json"
    part = f"{S}/out/raw/.{name}.png"  # hidden from phone_cam.py --all; Blender adds .png to any other extension
    sc.render.filepath = part
    bpy.ops.render.render(write_still=True)
    with open(label + ".part", "w") as f:
        json.dump(labels, f, indent=1)
    os.replace(part, raw)
    os.replace(label + ".part", label)


# ---------------------------------------------------------------- scenes


def place_on_mat(o, mat_obj, xm, ym, z, rot):
    p = mat_to_local(xm, ym)
    o.matrix_world = mat_obj.matrix_world @ Matrix.Translation((p.x, p.y, MAT_T / 2 + z)) @ Matrix.Rotation(rot, 4, "Z")


def photo_look(seed, scene, idx):
    """(pick, light, surface, playmat) of a photo, each drawn on its own. pick(what, options) draws anything else that
    results may be split by, such as the shot, so it isn't tied to the light or the mat either."""

    def pick(what, options):
        return draw(seed, scene, idx, what, options)

    return pick, pick("light", LIGHTINGS), pick("surface", SURFACES), pick("playmat", MATS)


def mat_away(mat, placed):
    """No mats at this table: the same layout straight on it."""
    bpy.data.objects.remove(mat)
    for o, _, _ in placed:
        o.location.z -= MAT_T


C_MODES = ["overview", "close", "seat", "neighbour", "overview", "close", "above", "neighbour"]


def scene_C(sc, rng, pick, traits, pools, mat_name, tbl):
    """A player's trait pile on their mat during a game: one column per colour, each new card on top and farther
    from the player, leaving the strip with the older card's points showing (table.fill_mat). The rest of the
    table (table.py) is built around it afterwards. The camera shows the whole table from a standing player,
    another player's mat from their neighbour's seat, or this pile from the seat, from above or close up."""
    import table

    mat = playmat(mat_name, rng)
    mat.rotation_euler.z = rng.uniform(-0.04, 0.04)
    bpy.context.view_layer.update()
    # some players stack the other way and leave the names showing
    placed = table.fill_mat(
        helpers(),
        mat,
        rng,
        traits,
        pools,
        0,
        inverted=pick("inverted", (True, False, False, False)),
        overflow=pick("overflow", (True, False, False)),
        n_colors=rng.randint(3, 5),
    )
    mat_mw = mat.matrix_world.copy()
    if tbl["no_mats"]:
        mat_away(mat, placed)
    bpy.context.view_layer.update()
    mode = pick("shot", C_MODES)
    if mode == "overview":
        loc, target = overview_view(rng, tbl)
    elif mode == "neighbour":
        # Another player's mat, from the seat beside theirs.
        m = rng.choice([m for m in tbl["mats"] if m["kind"] == "player" and m["owner"] != 0])
        M = Matrix.Translation((*m["c"], 0)) @ Matrix.Rotation(m["a"], 4, "Z")
        loc = M @ Vector(
            (rng.choice((-1, 1)) * rng.uniform(0.3, 0.55), -rng.uniform(0.15, 0.4), rng.uniform(0.35, 0.6))
        )
        target = M @ Vector((rng.uniform(-0.12, 0.12), rng.uniform(-0.05, 0.05), 0))
    elif mode == "close":
        # Close-up of the columns: the cards fill the frame.
        cols = [o.matrix_world.translation for o, _, c in placed if c["type"] == "trait" and not c["dominant"]]
        target = sum(cols, Vector()) / len(cols) + Vector((rng.uniform(-0.03, 0.03), rng.uniform(-0.03, 0.03), 0))
        dist, tilt, az = rng.uniform(0.22, 0.32), math.radians(rng.uniform(20, 50)), rng.uniform(-2.0, -1.1)
        loc = target + Vector((math.cos(az) * math.sin(tilt), math.sin(az) * math.sin(tilt), math.cos(tilt))) * dist
    else:
        centre = mat_mw @ mat_to_local(0.22, 0.16).to_3d()
        if mode == "seat":
            loc = centre + Vector((rng.uniform(-0.08, 0.08), -rng.uniform(0.26, 0.36), rng.uniform(0.26, 0.36)))
        else:  # held above the table, looking almost straight down
            loc = centre + Vector((rng.uniform(-0.04, 0.04), -rng.uniform(0.02, 0.10), rng.uniform(0.44, 0.52)))
        target = centre + Vector((rng.uniform(-0.03, 0.03), rng.uniform(-0.02, 0.03), 0))
    cam = camera(sc, loc, target, rng)
    cam["shot"] = mode
    return cam, placed, []


def overview_view(rng, tbl):
    """Standing at some seat, the phone held 0.8 to 1.5 m over the table, looking down at all of it."""
    import table

    seat = rng.choice(tbl["seats"])
    x0, x1, y0, y1 = tbl["rect"]
    high = min(1.5, max(0.8, rng.uniform(0.55, 0.75) * max(x1 - x0, y1 - y0) + 0.2))  # about filling the frame
    loc = table.seat_matrix(seat) @ Vector((rng.uniform(-0.2, 0.2), -rng.uniform(0.0, 0.25), high))
    cx, cy = tbl["centre"]
    target = Vector((cx + rng.uniform(-0.12, 0.12), cy + rng.uniform(-0.12, 0.12), 0)).lerp(
        loc.xy.to_3d(), rng.uniform(0.1, 0.3)
    )
    return loc, target


def mat_view(rng, m):
    """A shot that frames one mat of the plan (`m`, from table.layout): from its owner's seat or held just above it,
    the owner's edge at the bottom of the picture and the mat filling most of a landscape frame."""
    M = Matrix.Translation((*m["c"], 0)) @ Matrix.Rotation(m["a"], 4, "Z")
    if rng.random() < 0.5:
        shot, loc = "seat", M @ Vector((rng.uniform(-0.06, 0.06), -rng.uniform(0.3, 0.4), rng.uniform(0.3, 0.38)))
    else:  # a little towards the owner, so the camera's up still points away from them
        shot, loc = "above", M @ Vector((rng.uniform(-0.03, 0.03), -rng.uniform(0.07, 0.12), rng.uniform(0.46, 0.54)))
    return shot, loc, M @ Vector((rng.uniform(-0.02, 0.02), rng.uniform(-0.02, 0.02), 0))


def main_views(a, traits, pools, others):
    """--views: one scene C table photographed from several cameras, to compare scoring from a whole-table photo
    with scoring mat by mat. 1 or 2 overviews, then one shot per mat; all landscape, no flash (it belongs to one
    camera). Every view gets its own labels with "view_of" and the table's shared "group"."""
    import table

    global RES
    RES = (2000, 1500)
    for idx in range(a.start, a.start + a.count):
        rng = random.Random(a.seed * 10007 + idx * 31 + ord("C"))
        sc = reset(a.samples)
        _card_mats.clear()
        pick, lighting, surf, mat_name = photo_look(a.seed, "C", idx)
        surface(sc, surf, rng)
        lights(sc, lighting, rng)
        tbl = table.layout(rng)
        own_cam, placed, hands = scene_C(sc, rng, pick, traits, pools, mat_name, tbl)
        bpy.data.objects.remove(own_cam)
        cams = []
        for _ in range(rng.choice((1, 2))):
            c = camera(sc, *overview_view(rng, tbl), rng)
            c["shot"], c["view_of"] = "overview", "table"
            cams.append(c)
        for m in tbl["mats"]:
            shot, loc, target = mat_view(rng, m)
            c = camera(sc, loc, target, rng)
            c["shot"] = shot
            c["view_of"] = "central" if m["kind"] == "central" else m["owner"]
            cams.append(c)
        bpy.context.view_layer.update()
        keep = [
            [(p.x, p.y) for p in (o.matrix_world @ Vector(b) for b in o.bound_box)]
            for o in sc.objects
            if o.type == "MESH" and o.name != "table"
        ]
        more, arms = table.dress(tbl, helpers(), rng, sc, cams, traits, pools, others, keep, mat_name)
        placed += more
        hands = hands + arms
        bpy.context.view_layer.update()
        group = f"c_{idx:03d}"
        has_mat = any(o.name.startswith("mat") for o in bpy.data.objects)
        for k, cam in enumerate(cams):
            sc.camera = cam
            name = f"{group}_v{k}"
            labels = {
                "image": name + ".jpg",
                "scene": "C",
                "width": RES[0],
                "height": RES[1],
                "lighting": lighting,
                "surface": surf,
                "playmat": mat_name if has_mat else None,
                "flash": False,
                "players": tbl["n"],
                "shot": cam["shot"],
                "group": group,
                "view_of": cam["view_of"],
                "views": len(cams),
                "cards": [],
            }
            for o, z_of, c in placed:
                lab = label_card(sc, cam, o, z_of, c["id"], True, c["type"] == "trait", set(hands))
                lab["owner"] = o.get("owner")
                if lab["visible_fraction"] > 0:
                    labels["cards"].append(lab)
            render(sc, name, labels)
            print("DONE", name, cam["shot"], cam["view_of"])


def helpers():
    """This module's functions and constants for table.py, which cannot import scene.py (that would run main again)."""
    import types

    return types.SimpleNamespace(**globals())


def scene_B(sc, rng, pick, traits, pools, mat_name, tbl):
    """One card lying on the table or mat, with the draw pile and another card nearby to get in the way. Where they
    overlap they lie on top of each other: either card may be the upper one, and the pile is above both."""
    on_mat = pick("on_mat", (True, False)) and not tbl["no_mats"]
    if on_mat:
        mat = playmat(mat_name, rng)
        mat.rotation_euler.z = rng.uniform(-0.05, 0.05)
    base_z = MAT_T if on_mat else 0
    import clutter as cl
    import table

    c = rng.choice(traits)
    o, z_of = card(c["image"], rng=rng)
    o.location = (rng.uniform(-0.05, 0.05), rng.uniform(-0.03, 0.03), base_z + CARD_T / 2 + 2e-5)
    o.rotation_euler.z = rng.uniform(-0.5, 0.5)
    placed = [(o, z_of, c)]
    other = rng.choice([t for t in traits if t["name"] != c["name"]])
    o2, z2 = card(other["image"], rng=rng)
    ang = rng.uniform(0, 2 * math.pi)
    o2.location = (math.cos(ang) * 0.09, math.sin(ang) * 0.1, base_z + CARD_T / 2 + 2e-5)
    o2.rotation_euler.z = rng.uniform(-0.6, 0.6)
    placed.append((o2, z2, other))
    if on_mat:
        o["owner"] = o2["owner"] = 0
    d = deck(rng.randint(30, 80), rng)
    d.location = (-math.cos(ang) * 0.11, -math.sin(ang) * 0.12, base_z + d["thickness"] / 2)
    d.rotation_euler.z = rng.uniform(-0.4, 0.4)
    bpy.context.view_layer.update()
    layer = CARD_T + 4e-5  # a card and a hair, as in table.fill_mat
    lower, upper = rng.sample((o, o2), 2)
    crossed = cl.overlap(table.poly_of(lower), table.poly_of(upper), gap=0)
    if crossed:
        upper.location.z += layer
    under = [p for p in (lower, upper) if cl.overlap(cl.footprint(d.children), table.poly_of(p), gap=0)]
    if under:
        d.location.z += layer * (2 if crossed and upper in under else 1)
    bpy.context.view_layer.update()
    dist = rng.uniform(0.22, 0.38)
    tilt = math.radians(rng.uniform(0, 40))
    az = rng.uniform(-2.4, -0.7)
    target = o.location + Vector((rng.uniform(-0.01, 0.01), rng.uniform(-0.01, 0.01), 0))
    loc = target + Vector((math.cos(az) * math.sin(tilt), math.sin(az) * math.sin(tilt), math.cos(tilt))) * dist
    cam = camera(sc, loc, target, rng)
    return cam, placed, []


def scene_A(sc, rng, pick, traits, pools, mat_name, tbl):
    """A card held up over the table, shown to the phone to look it up. Background: the table and a mat."""
    import table

    mat = playmat(mat_name, rng)
    mat.rotation_euler.z = rng.uniform(-0.05, 0.05)
    bpy.context.view_layer.update()
    # The player's own trait pile in the background; it shows in the photo, so it is labelled.
    background = table.fill_mat(helpers(), mat, rng, [t for t in traits if t["type"] == "trait"], pools, 0)
    if tbl["no_mats"]:
        mat_away(mat, background)
        bpy.context.view_layer.update()
    c = rng.choice([t for t in traits])
    o, z_of = card(c["image"], bend=rng.uniform(0.0004, 0.0015), rng=rng)
    # One person, sitting at the mat's bottom edge (-Y) and facing +Y, holds the phone in one hand and the card
    # in the other. Table top at z = 0. The phone is in front of the chest; the card 20 to 36 cm beyond it,
    # lower, on the side of the hand that holds it, and within reach of that arm's shoulder.
    variant = pick("variant", ("edge", "art", "points"))
    left = variant == "points" or rng.random() < 0.4
    sx = -1 if left else 1
    body_x = rng.uniform(-0.06, 0.06)
    for _ in range(200):
        shoulder = Vector((body_x + sx * rng.uniform(0.15, 0.22), rng.uniform(-0.46, -0.36), rng.uniform(0.30, 0.44)))
        eye = Vector((body_x - sx * rng.uniform(0.0, 0.10), rng.uniform(-0.34, -0.20), rng.uniform(0.30, 0.48)))
        pitch, yaw = math.radians(rng.uniform(10, 45)), math.radians(sx * rng.uniform(-5, 22))
        view = Vector((math.sin(yaw) * math.cos(pitch), math.cos(yaw) * math.cos(pitch), -math.sin(pitch)))
        at = eye + view * rng.uniform(0.20, 0.36)
        # High enough over the table for the forearm to come up to it from an elbow near the table.
        if at.z > 0.15 and 0.30 < (at - shoulder).length < 0.47:
            break
    target = at + Vector((rng.uniform(-0.01, 0.01), rng.uniform(-0.01, 0.01), rng.uniform(-0.01, 0.01)))
    cam = camera(sc, eye, target, rng)
    bpy.context.view_layer.update()
    cam_rot = cam.matrix_world.to_3x3()
    # The card faces the phone, give or take 25 degrees, its top towards the top of the picture.
    z = (Euler((rng.uniform(-0.4, 0.4), rng.uniform(-0.4, 0.4), 0)).to_matrix() @ (eye - at).normalized()).normalized()
    y = cam_rot @ Vector((0, 1, 0))
    y = (y - y.dot(z) * z).normalized()
    m = Matrix((y.cross(z), y, z)).transposed().to_4x4()
    m.translation = at
    o.matrix_world = m
    hands = []
    import mh_hand as hand

    try:
        # The hand may turn the card up to 25 degrees either way, whatever is easiest on the wrist.
        h = hand.add_hand(o, variant, rng, rng.random(), left=left, eye=eye, shoulder=shoulder, roll=(-0.44, 0.44))
        hands = [h.name] + [ch.name for ch in h.children_recursive]
        o["hand_cost"] = h["cost"]
    except ValueError as e:
        print("NO HAND", e)
        o["hand_cost"] = 1e9
    return cam, [(o, z_of, c)] + background, hands


def main():
    argv = sys.argv[sys.argv.index("--") + 1 :] if "--" in sys.argv else []
    import argparse

    ap = argparse.ArgumentParser()
    ap.add_argument("--scene", default="C")
    ap.add_argument("--start", type=int, default=0)
    ap.add_argument("--count", type=int, default=1)
    ap.add_argument("--seed", type=int, default=1)
    ap.add_argument("--samples", type=int, default=128)
    ap.add_argument("--views", action="store_true", help="scene C only: each table from an overview and from every mat")
    a = ap.parse_args(argv)
    if a.views and a.scene != "C":
        ap.error(f"--views is for scene C only, not {a.scene}")
    traits, pools, others = load_cards()
    if a.views:
        for d in ("raw", "labels"):
            os.makedirs(f"{S}/out/{d}", exist_ok=True)
        return main_views(a, traits, pools, others)
    # Piles hold traits only; a card looked up, in the hand or on the table, can be of any kind.
    cards = traits if a.scene == "C" else traits + others
    for d in ("raw", "labels"):
        os.makedirs(f"{S}/out/{d}", exist_ok=True)
    global RES
    for idx in range(a.start, a.start + a.count):
        # People hold the phone upright to look a card up, and turn it sideways to fit a mat or a table; now and
        # then they don't, so each scene keeps some of the other orientation.
        portrait = random.Random(a.seed * 7919 + idx).random() < {"A": 0.85, "B": 0.85, "C": 0.15}[a.scene]
        RES = (1500, 2000) if portrait else (2000, 1500)
        for attempt in range(10 if a.scene == "A" else 6):  # A redraws more: an arm that fits takes a few tries
            rng = random.Random(a.seed * 10007 + idx * 31 + ord(a.scene) + attempt * 7919)
            sc = reset(a.samples)
            _card_mats.clear()
            pick, lighting, surf, mat_name = photo_look(a.seed, a.scene, idx)
            surface(sc, surf, rng)
            lights(sc, lighting, rng)
            import table

            tbl = table.layout(rng)
            cam, placed, hands = {"A": scene_A, "B": scene_B, "C": scene_C}[a.scene](
                sc, rng, pick, cards, pools, mat_name, tbl
            )
            bpy.context.view_layer.update()
            # A game in progress around the player: the table and chairs, the other players' mats and piles, the
            # central mat, strays, everyday objects and other players' arms. Their cards are labelled too.
            keep = [
                [(p.x, p.y) for p in (o.matrix_world @ Vector(b) for b in o.bound_box)]
                for o in sc.objects
                if o.type == "MESH" and o.name != "table"
            ]
            more, arms = table.dress(tbl, helpers(), rng, sc, cam, traits, pools, others, keep, mat_name)
            placed += more
            hands = hands + arms
            bpy.context.view_layer.update()
            used_flash = flash(sc, cam, cam.matrix_world @ Vector((0, 0, -cam.data.dof.focus_distance)), lighting, rng)
            name = f"{a.scene.lower()}_{idx:03d}"
            has_mat = any(o.name.startswith("mat") for o in bpy.data.objects)
            labels = {
                "image": name + ".jpg",
                "scene": a.scene,
                "width": RES[0],
                "height": RES[1],
                "lighting": lighting,
                "surface": surf,
                "playmat": mat_name if has_mat else None,
                "flash": used_flash,
                "players": tbl["n"],
                # What the photo is of: "card" (a lookup, scenes A and B), or for scene C "overview" (the whole
                # table), "neighbour" (another player's mat), "close", "seat" or "above" (the player's own mat).
                "shot": cam.get("shot", "card"),
                "cards": [],
            }
            for k, (o, z_of, c) in enumerate(placed):
                lab = label_card(sc, cam, o, z_of, c["id"], True, c["type"] == "trait", set(hands))
                lab["owner"] = o.get("owner")  # player index, "central", or None for a held or stray card
                # Cards wholly out of frame or covered are left out; scene A's held card is always first.
                if lab["visible_fraction"] > 0 or (a.scene == "A" and k == 0):
                    labels["cards"].append(lab)
            # A held card the arm hides is not a lookup photo anyone would take: compose it again.
            # nor one where the arm would have to strain to hold it.
            if a.scene != "A" or (labels["cards"][0]["visible_fraction"] >= 0.55 and placed[0][0]["hand_cost"] < 6):
                break
            print("RETRY", name, labels["cards"][0]["visible_fraction"], placed[0][0]["hand_cost"])
        render(sc, name, labels)
        print("DONE", name, lighting, surf)


main()
