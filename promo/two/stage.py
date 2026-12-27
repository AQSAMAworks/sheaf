"""The stage of the second film: materials, letters, screens and motion for Blender, all as functions of time.

A scene builds its objects once and gives each a pose as a function of the film's time. `bake` writes those poses as
keyframes for the frames being rendered, so any piece of the film renders by itself and comes out the same.
"""
import math, pathlib, random
import bpy, numpy as np
from mathutils import Euler, Matrix, Quaternion, Vector
import uharfbuzz as hb
from fontTools.pens.basePen import BasePen
from fontTools.ttLib import TTFont

FPS = 60
HERE = pathlib.Path(__file__).parent
FONTS = HERE.parents[1] / "core/designsystem/src/commonMain/composeResources/files/fonts"
CLIPS = [HERE / "clips", HERE.parent / "clips"]

# ── time ────────────────────────────────────────────────────
def clamp(x, a=0., b=1.): return max(a, min(b, x))
def lerp(a, b, u): return a + (b - a) * u
def mix(a, b, u): return tuple(lerp(x, y, u) for x, y in zip(a, b))
def sm(t, a, b): u = clamp((t - a) / (b - a)); return u * u * u * (u * (6 * u - 15) + 10)
def out(t, a, d, p=3): return 1 - (1 - clamp((t - a) / d)) ** p
def into(t, a, d, p=3): return clamp((t - a) / d) ** p
def spring(t, a, resp=.5, damp=.8):
    """0 before `a`, then a spring to 1. `resp` is its period, `damp` how soon it settles."""
    if t <= a: return 0.
    w = 2 * math.pi / resp; x = t - a
    if damp >= 1: return 1 - math.exp(-w * x) * (1 + w * x)
    wd = w * math.sqrt(1 - damp * damp)
    return 1 - math.exp(-damp * w * x) * (math.cos(wd * x) + damp * w / wd * math.sin(wd * x))
def path(t, keys):
    """Smooth through (time, value) keys; values may be tuples. Speed carries through the keys (monotone cubic)."""
    ts = [k[0] for k in keys]; vs = [np.atleast_1d(np.asarray(k[1], float)) for k in keys]
    if t <= ts[0]: v = vs[0]
    elif t >= ts[-1]: v = vs[-1]
    else:
        i = max(j for j in range(len(ts)) if ts[j] <= t); h = ts[i + 1] - ts[i]; u = (t - ts[i]) / h
        def slope(j):
            if j == 0 or j == len(ts) - 1: return np.zeros_like(vs[0])
            a = (vs[j] - vs[j - 1]) / (ts[j] - ts[j - 1]); b = (vs[j + 1] - vs[j]) / (ts[j + 1] - ts[j])
            return np.where(a * b <= 0, 0, 2 * a * b / np.where(a + b == 0, 1, a + b))
        m0, m1 = slope(i) * h, slope(i + 1) * h
        v = (2*u**3 - 3*u*u + 1) * vs[i] + (u**3 - 2*u*u + u) * m0 + (3*u*u - 2*u**3) * vs[i + 1] + (u**3 - u*u) * m1
    return float(v[0]) if np.ndim(keys[0][1]) == 0 else tuple(float(x) for x in v)

# ── the scene ───────────────────────────────────────────────
class Stage:
    def __init__(self, seed=1):
        bpy.ops.wm.read_factory_settings(use_empty=True)
        self.scene = bpy.context.scene; self.moves = []; self.values = []; self.marks = {}; self.mats = {}; self.rnd = random.Random(seed)
        self.still = []
        w = bpy.data.worlds.new("w"); self.scene.world = w; w.use_nodes = True
        w.node_tree.nodes["Background"].inputs[0].default_value = (.0016, .0004, .0006, 1)
        cam = bpy.data.cameras.new("cam"); self.cam = bpy.data.objects.new("cam", cam); self.link(self.cam); self.scene.camera = self.cam
        cam.sensor_width = 36; cam.dof.use_dof = True; cam.dof.aperture_blades = 0
    def link(self, o): self.scene.collection.objects.link(o); return o

    # motion: `pose(t)` gives any of loc, rot (xyz angles or a Quaternion), scale, color
    def move(self, o, pose): self.moves.append((o, pose)); return o
    def value(self, block, data_path, f, index=-1): self.values.append((block, data_path, index, f))
    def mark(self, name, f):
        """A point the letters of the film can hang on: `f(t)` gives it in the world."""
        self.marks[name] = f if callable(f) else (lambda t, p=Vector(f): p)
    def camera(self, eye, at, lens=45, stop=2.8, focus=None, roll=0.):
        c = self.cam.data; g = lambda v, t: v(t) if callable(v) else v
        def pose(t):
            e, a = Vector(g(eye, t)), Vector(g(at, t)); q = (a - e).to_track_quat("-Z", "Y")
            return dict(loc=e, rot=q @ Quaternion((0, 0, 1), g(roll, t)))
        self.eye = lambda t: Vector(g(eye, t)); self.move(self.cam, pose)
        def dist(t):
            e, a = Vector(g(eye, t)), Vector(g(at, t)); p = Vector(g(focus, t)) if focus is not None else a
            return max(.1, (p - e).dot((a - e).normalized()))
        self.value(c, "dof.focus_distance", dist); self.value(c, "lens", lambda t: g(lens, t)); self.value(c, "dof.aperture_fstop", lambda t: g(stop, t))

    # materials ------------------------------------------------
    def mat(self, name, color=(.5, .01, .012), rough=.35, metal=0., coat=0., glow=0., glow_color=None, by_object=False, bump=0., bump_scale=3.):
        """`by_object`: the object's own colour multiplies the glow, and its alpha the base, so many objects share one."""
        if name in self.mats: return self.mats[name]
        m = bpy.data.materials.new(name); m.use_nodes = True; nt = m.node_tree; b = nt.nodes["Principled BSDF"]
        b.inputs["Base Color"].default_value = (*color, 1); b.inputs["Roughness"].default_value = rough; b.inputs["Metallic"].default_value = metal
        b.inputs["Coat Weight"].default_value = coat; b.inputs["Coat Roughness"].default_value = .12
        b.inputs["Emission Color"].default_value = (*(glow_color or color), 1); b.inputs["Emission Strength"].default_value = glow
        if by_object:
            i = nt.nodes.new("ShaderNodeObjectInfo"); mul = nt.nodes.new("ShaderNodeVectorMath"); mul.operation = "SCALE"; mul.inputs["Scale"].default_value = 1
            nt.links.new(i.outputs["Color"], b.inputs["Emission Color"]); b.inputs["Emission Strength"].default_value = glow or 1.
        if bump:
            n = nt.nodes.new("ShaderNodeTexNoise"); n.inputs["Scale"].default_value = bump_scale; n.inputs["Detail"].default_value = 4
            k = nt.nodes.new("ShaderNodeBump"); k.inputs["Strength"].default_value = bump; k.inputs["Distance"].default_value = .05
            g = nt.nodes.new("ShaderNodeNewGeometry"); nt.links.new(g.outputs["Position"], n.inputs["Vector"]); nt.links.new(n.outputs[0], k.inputs["Height"]); nt.links.new(k.outputs[0], b.inputs["Normal"])
        self.mats[name] = m; return m
    def red(self): return self.mat("red", (.36, .006, .010), .30, coat=.8)
    def dark(self): return self.mat("dark", (.020, .0035, .005), .34, coat=.5)
    def gold(self): return self.mat("gold", (1., .50, .13), .20, 1.)
    def iron(self): return self.mat("iron", (.60, .13, .105), .30, 1.)
    def neon(self, k=7.): return self.mat(f"neon{k}", (1., .012, .014), .4, glow=k)
    def amber(self, k=5.): return self.mat(f"amber{k}", (1., .42, .07), .4, glow=k)
    def pale(self, k=1.6): return self.mat(f"pale{k}", (1., .74, .64), .4, glow=k)
    def lit(self, base=(.02, .003, .004), rough=.35, metal=0., name="lit", coat=.3): return self.mat(name, base, rough, metal, coat=coat, glow=1., by_object=True)
    def glass(self, tint=(1., .25, .22), k=.10):
        n = f"glass{tint}{k}"
        if n in self.mats: return self.mats[n]
        m = bpy.data.materials.new(n); m.use_nodes = True; nt = m.node_tree; nt.nodes.clear(); o = nt.nodes.new("ShaderNodeOutputMaterial")
        a = nt.nodes.new("ShaderNodeBsdfTransparent"); a.inputs[0].default_value = (*mix((1, 1, 1), tint, .25), 1); g = nt.nodes.new("ShaderNodeBsdfGlossy"); g.inputs["Roughness"].default_value = .06; g.inputs[0].default_value = (*tint, 1)
        f = nt.nodes.new("ShaderNodeLayerWeight"); f.inputs["Blend"].default_value = .25; r = nt.nodes.new("ShaderNodeMath"); r.operation = "MULTIPLY_ADD"; r.inputs[1].default_value = .75; r.inputs[2].default_value = k
        x = nt.nodes.new("ShaderNodeMixShader"); L = nt.links.new
        L(f.outputs["Facing"], r.inputs[0]); L(r.outputs[0], x.inputs[0]); L(a.outputs[0], x.inputs[1]); L(g.outputs[0], x.inputs[2]); L(x.outputs[0], o.inputs[0])
        self.mats[n] = m; return m
    def screen(self, clip, frame, k=1.35, gain=None):
        """The recorded app as light. `frame(t)` is the clip's frame at film time t; `gain(t)` dims it."""
        f = next(d / f"{clip}.mp4" for d in CLIPS if (d / f"{clip}.mp4").exists())
        m = bpy.data.materials.new("screen " + clip); m.use_nodes = True; nt = m.node_tree; b = nt.nodes["Principled BSDF"]
        img = bpy.data.images.load(str(f), check_existing=False); img.source = "MOVIE"; tex = nt.nodes.new("ShaderNodeTexImage"); tex.image = img; tex.extension = "EXTEND"
        u = tex.image_user; n = img.frame_duration; u.frame_duration = 1000000; u.use_auto_refresh = True; u.frame_start = 1
        b.inputs["Base Color"].default_value = (.004, .001, .001, 1); b.inputs["Roughness"].default_value = .12
        nt.links.new(tex.outputs[0], b.inputs["Emission Color"]); b.inputs["Emission Strength"].default_value = k
        # Blender shows clip frame (scene frame - frame_start + 1 + offset), once the first part is held to the duration.
        self.values.append((nt, f'nodes["{tex.name}"].image_user.frame_offset', -1, lambda t: float(int(clamp(math.floor(frame(t) + .5), 0, n - 1)) - round(t * FPS))))
        if gain: self.values.append((nt, f'nodes["Principled BSDF"].inputs[{list(b.inputs).index(b.inputs["Emission Strength"])}].default_value', -1, lambda t: k * gain(t)))
        return m

    # light ----------------------------------------------------
    def area(self, at, to, size, power, color=(1., .30, .22), spread=math.pi, f=None, wet=False):
        """Lamps stay out of the floor and the screens, where they would show as bright tiles, unless `wet`."""
        l = bpy.data.lights.new("area", "AREA"); l.shape = "RECTANGLE"; l.size, l.size_y = size; l.energy = power; l.color = color; l.spread = spread
        o = self.link(bpy.data.objects.new("area", l)); o.location = at; o.rotation_mode = "QUATERNION"; o.rotation_quaternion = (Vector(to) - Vector(at)).to_track_quat("-Z", "Y")
        o.visible_camera = False
        if not wet: o["dry"] = True
        if f: self.value(l, "energy", lambda t: power * f(t))
        return o
    def floor(self, z=0., rough=.20, bump=.10, scale=1.4, color=(.010, .0018, .0028)):
        o = self.mesh([(-90, -90, z), (90, -90, z), (90, 90, z), (-90, 90, z)], [(0, 1, 2, 3)], self.mat(f"floor{rough}{bump}", color, rough, bump=bump, bump_scale=scale), smooth=False); self.still.append(o); return o

    # shapes ---------------------------------------------------
    def obj(self, data, mat=None, name="o", parent=None):
        o = self.link(bpy.data.objects.new(name, data)); o.rotation_mode = "QUATERNION"
        if mat and not data.materials: data.materials.append(mat)
        elif mat: o.material_slots[0].link = "OBJECT"; o.material_slots[0].material = mat
        if parent: o.parent = parent
        return o
    def empty(self, parent=None, loc=(0, 0, 0)):
        o = self.link(bpy.data.objects.new("e", None)); o.rotation_mode = "QUATERNION"; o.location = loc; o.parent = parent; return o
    def mesh(self, v, f, mat, smooth=True, parent=None, uv=None, name="m"):
        m = bpy.data.meshes.new(name); m.from_pydata([tuple(p) for p in v], [], f)
        if uv:
            l = m.uv_layers.new(name="uv")
            for i, p in enumerate(m.loops): l.data[i].uv = uv[p.vertex_index]
        if smooth: m.shade_smooth()
        m.update(); return self.obj(m, mat, parent=parent)
    def outline(self, w, h, r, n=8):
        p = []
        for cx, cz, a in ((w/2-r, h/2-r, 0), (-w/2+r, h/2-r, 90), (-w/2+r, -h/2+r, 180), (w/2-r, -h/2+r, 270)):
            for k in range(n + 1): q = math.radians(a + 90 * k / n); p.append((cx + r * math.cos(q), cz + r * math.sin(q)))
        return p
    def curve(self, loops, depth, bevel, mat, parent=None, name="c", res=2):
        """Closed outlines in x and z, filled and `depth` thick along y, facing -y."""
        c = bpy.data.curves.new(name, "CURVE"); c.dimensions = "2D"; c.fill_mode = "BOTH"; c.extrude = max(0, depth / 2 - bevel); c.bevel_depth = bevel; c.bevel_resolution = res; c.resolution_u = 6; c.offset = -bevel
        for L in loops:
            if len(L[0]) == 2:
                s = c.splines.new("POLY"); s.points.add(len(L) - 1); s.points.foreach_set("co", [q for x, z in L for q in (x, z, 0, 1)])
            else:                                                     # (left handle, point, right handle)
                s = c.splines.new("BEZIER"); s.bezier_points.add(len(L) - 1)
                for b, (l, p, r) in zip(s.bezier_points, L): b.handle_left_type = b.handle_right_type = "FREE"; b.co = (*p, 0); b.handle_left = (*l, 0); b.handle_right = (*r, 0)
            s.use_cyclic_u = True
        # Stand it up: the curve's y becomes z, and its front looks at the camera (-y).
        dg = bpy.context.evaluated_depsgraph_get(); tmp = self.link(bpy.data.objects.new("tmp", c)); dg.update()
        m = bpy.data.meshes.new_from_object(tmp.evaluated_get(dg)); bpy.data.objects.remove(tmp); bpy.data.curves.remove(c)
        m.transform(Matrix.Rotation(math.pi / 2, 4, "X")); m.name = name
        try: m.shade_auto_smooth  # noqa
        except AttributeError: pass
        for p in m.polygons: p.use_smooth = False
        return self.obj(m, mat, name, parent)
    def slab(self, w, h, d, r, mat, bevel=.02, parent=None): return self.curve([self.outline(w, h, r)], d, bevel, mat, parent, "slab")
    def frame(self, w, h, d, r, edge, mat, bevel=.008, parent=None): return self.curve([self.outline(w, h, r), self.outline(w - 2*edge, h - 2*edge, max(.01, r - edge))[::-1]], d, bevel, mat, parent, "frame")
    def panel(self, w, h, r, mat, parent=None, y=0., crop=(0, 0, 1, 1)):
        """A flat rounded picture facing -y, with `crop` (u0, v0, u1, v1) of its image, v from the foot."""
        p = self.outline(w, h, r, 10); u = lambda x, z: (lerp(crop[0], crop[2], x / w + .5), lerp(crop[1], crop[3], z / h + .5))
        return self.mesh([(x, y, z) for x, z in p], [tuple(range(len(p)))], mat, False, parent, [u(x, z) for x, z in p])
    def tube(self, pts, r, mat, parent=None, cyclic=False, smooth=True, taper=None):
        c = bpy.data.curves.new("tube", "CURVE"); c.dimensions = "3D"; c.bevel_depth = r; c.bevel_resolution = 3; c.use_fill_caps = True
        s = c.splines.new("NURBS" if smooth else "POLY"); s.points.add(len(pts) - 1)
        for q, p in zip(s.points, pts): q.co = (*p, 1)
        if smooth: s.order_u = 4; s.use_endpoint_u = True; c.resolution_u = 8
        s.use_cyclic_u = cyclic; return self.obj(c, mat, parent=parent)
    def prim(self, kind, mat, parent=None, seg=48, key=None):
        """Shared unit meshes: ball, cube (with soft edges), rod (up z, radius 1, from 0 to 1), ring."""
        import bmesh
        name = f"{kind}{seg}{mat.name if mat else ''}{key or ''}"; m = bpy.data.meshes.get(name)
        if not m:
            b = bmesh.new()
            if kind == "ball": bmesh.ops.create_uvsphere(b, u_segments=seg, v_segments=seg // 2, radius=1)
            if kind == "cube":
                bmesh.ops.create_cube(b, size=1); bmesh.ops.bevel(b, geom=b.edges[:], offset=.06, segments=3, affect="EDGES", profile=.5)
            if kind == "rod": bmesh.ops.create_cone(b, cap_ends=True, segments=seg, radius1=1, radius2=1, depth=1, matrix=Matrix.Translation((0, 0, .5)))
            m = bpy.data.meshes.new(name); b.to_mesh(m); b.free()
            if kind != "cube": m.shade_smooth()
            if kind == "rod":
                for p in m.polygons: p.use_smooth = abs(p.normal.z) < .5
            m.materials.append(mat)
        o = self.link(bpy.data.objects.new(kind, m)); o.rotation_mode = "QUATERNION"; o.parent = parent; return o

    # letters --------------------------------------------------
    def glyphs(self, text, font="newsreader_bold", size=1., track=0., rtl=False):
        """Shapes `text`: [(outline loops, x, y, cluster, glyph name)], and its width."""
        raw = (FONTS / f"{font}.ttf").read_bytes(); hf = hb.Font(hb.Face(raw)); tf = _font(font); gs = tf.getGlyphSet(); order = tf.getGlyphOrder(); k = size / tf["head"].unitsPerEm
        buf = hb.Buffer(); buf.add_str(text); buf.guess_segment_properties(); hb.shape(hf, buf); x = 0.; res = []
        for i, p in zip(buf.glyph_infos, buf.glyph_positions):
            pen = _Loops(gs); _whole(gs, order[i.codepoint], pen)
            res.append(([[tuple((a * k, b * k) for a, b in q) for q in L] for L in pen.loops], x + p.x_offset * k, p.y_offset * k, i.cluster, order[i.codepoint])); x += p.x_advance * k + track * size
        return res, x - track * size
    def letters(self, text, size=1., depth=.12, mat=None, font="newsreader_bold", parent=None, align=.5, bevel=None, track=0.):
        """One object a glyph, standing on z = 0 and facing -y. Returns [(object, resting place)] and the width."""
        g, w = self.glyphs(text, font, size, track); r = []
        for loops, x, y, cl, name in g:
            if not loops: continue
            xs = [q[1][0] for L in loops for q in L]; mid = (min(xs) + max(xs)) / 2
            loops = [[tuple((a - mid, b) for a, b in q) for q in L] for L in loops]
            o = self.curve(loops, depth, min(depth * .22, size * .012) if bevel is None else bevel, mat, parent, name); at = Vector((x + mid - w * align, 0, y)); o.location = at; o["cluster"] = cl; r.append((o, at))
        return r, w

    def joined(self, text, size, depth, mat, font, parent=None, keep=lambda name: True, bevel=None):
        """The glyphs `keep` takes, as one solid with no seams between them: for a script whose letters join."""
        import pathops
        g, w = self.glyphs(text, font, size); gs = _font(font).getGlyphSet(); k = size / _font(font)["head"].unitsPerEm; whole = pathops.Path()
        from fontTools.pens.transformPen import TransformPen
        for _, x, y, _, name in g:
            if keep(name):
                one = pathops.Path(); gs[name].draw(TransformPen(one.getPen(glyphSet=gs), (1, 0, 0, 1, x / k, y / k))); whole = pathops.op(whole, one, pathops.PathOp.UNION, fix_winding=True)
        pen = _Loops(gs); whole.draw(pen); return self.curve([[tuple((a * k - w * .5, b * k) for a, b in q) for q in L] for L in pen.loops], depth, size * .012 if bevel is None else bevel, mat, parent, "joined"), w

    # out ------------------------------------------------------
    def bake(self, frames):
        fr = sorted({g for f in frames for g in (f - 1, f, f + 1)}); ts = [f / FPS for f in fr]
        dry = [o for o in self.scene.objects if o.get("dry")]
        if dry and self.still:
            only = bpy.data.collections.new("no lamps")
            for o in self.still: only.objects.link(o)
            for c in only.collection_objects: c.light_linking.link_state = "EXCLUDE"
            for o in dry: o.light_linking.receiver_collection = only
        def keys(block, path_, index, vals):
            ad = block.animation_data_create()
            if not ad.action: ad.action = bpy.data.actions.new("a"); ad.action_slot = ad.action.slots.new(block.id_type, block.name)
            a = ad.action; lay = a.layers[0] if a.layers else a.layers.new("l"); st = lay.strips[0] if lay.strips else lay.strips.new(type="KEYFRAME"); bag = st.channelbag(ad.action_slot, ensure=True)
            fc = bag.fcurves.new(path_, index=max(0, index)); fc.keyframe_points.add(len(fr)); co = np.empty(2 * len(fr)); co[::2] = fr; co[1::2] = vals; fc.keyframe_points.foreach_set("co", co)
            fc.keyframe_points.foreach_set("interpolation", [1] * len(fr)); fc.update()
        for o, pose in self.moves:
            P = [pose(t) for t in ts]
            for k, dp, n in (("loc", "location", 3), ("scale", "scale", 3), ("rot", "rotation_quaternion", 4), ("color", "color", 4)):
                if k not in P[0]: continue
                V = []
                for p in P:
                    v = p[k]
                    if k == "scale" and not hasattr(v, "__len__"): v = (v,) * 3
                    if k == "color" and len(v) == 3: v = (*v, 1)
                    if k == "rot":
                        o.rotation_mode = "QUATERNION"; v = v if isinstance(v, Quaternion) else Euler(v).to_quaternion()
                        if V and Quaternion(V[-1]).dot(v) < 0: v = -v
                    V.append(tuple(v))
                V = np.array(V, float)
                for i in range(n):
                    if np.ptp(V[:, i]) < 1e-7: getattr(o, dp)[i] = V[0, i]
                    else: keys(o, dp, i, V[:, i])
        for b, dp, i, f in self.values:
            keys(b, dp, i, np.array([f(t) for t in ts], float))
    def project(self, t):
        """Where the marks are on the picture at time t: x and y from its top left as shares, and depth."""
        c = self.cam.data; e = self.cam.matrix_world.copy(); asp = 16 / 9; res = {}
        for n, f in self.marks.items():
            p = e.inverted() @ Vector(f(t)); z = -p.z
            res[n] = (.5 + p.x / z * c.lens / 36, .5 - p.y / z * c.lens / 36 * asp, z) if z > .01 else None
        return res

_fonts = {}
def _font(n):
    if n not in _fonts: _fonts[n] = TTFont(FONTS / f"{n}.ttf")
    return _fonts[n]
def _whole(gs, name, pen):
    """Draws a glyph with its overlapping strokes joined, since an outline that crosses itself fills with holes."""
    import pathops
    p = pathops.Path(); gs[name].draw(p.getPen(glyphSet=gs)); p.simplify(fix_winding=True, keep_starting_points=False); p.draw(pen)
class _Loops(BasePen):
    """Outlines as Blender wants them: loops of (left handle, point, right handle)."""
    def __init__(self, gs): super().__init__(gs); self.loops = []
    def _moveTo(self, p): self.c = [[p, p, p]]
    def _lineTo(self, p):
        a = self.c[-1][1]; self.c[-1][2] = mix(a, p, 1/3); self.c.append([mix(p, a, 1/3), p, p])
    def _curveToOne(self, a, b, p): self.c[-1][2] = a; self.c.append([b, p, p])
    def _closePath(self):
        c = self.c
        if len(c) > 1 and abs(c[0][1][0] - c[-1][1][0]) + abs(c[0][1][1] - c[-1][1][1]) < 1e-6: c[0][0] = c[-1][0]; c.pop()
        else: a, b = c[-1][1], c[0][1]; c[-1][2] = mix(a, b, 1/3); c[0][0] = mix(b, a, 1/3)
        if len(c) > 1: self.loops.append([tuple(q) for q in c])
    _endPath = _closePath

def rod(a, b, r):
    """The pose that lays a unit rod from a to b."""
    a, b = Vector(a), Vector(b); d = b - a; n = d.length
    return dict(loc=a, rot=d.to_track_quat("Z", "Y") if n > 1e-6 else Quaternion(), scale=(r, r, max(n, 1e-5)))
