"""Writes one frame of a part-two scene as JSON for index.html: export.py <scene> <frame> <file>"""
import json, pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[3] / "two"))
import bpy, scenes

name, frame, out = sys.argv[1], int(sys.argv[2]), sys.argv[3]
s = scenes.build(name); s.bake([frame, frame + 1]); s.scene.frame_set(frame)
graph = bpy.context.evaluated_depsgraph_get(); parts = []
for o in s.scene.objects:
    matrix = [list(r) for r in o.matrix_world]
    if o.type == "LIGHT":
        parts.append(dict(kind="light", m=matrix, energy=o.data.energy, color=list(o.data.color), w=getattr(o.data, "size", 1), h=getattr(o.data, "size_y", 1) or 1))
    elif o.type == "CAMERA": parts.append(dict(kind="camera", m=matrix, fov=o.data.angle))
    elif o.type in ("MESH", "CURVE", "FONT"):
        mesh = o.evaluated_get(graph).to_mesh(); mesh.calc_loop_triangles()
        if not mesh.loop_triangles: continue
        nodes = o.active_material.node_tree.nodes if o.active_material else []
        b = next((n for n in nodes if n.type == "BSDF_PRINCIPLED"), None)
        value = lambda key, other: b.inputs[key].default_value if b else other
        parts.append(dict(kind="mesh", v=[list(o.matrix_world @ v.co) for v in mesh.vertices], t=[list(t.vertices) for t in mesh.loop_triangles],
                          color=list(value("Base Color", (.5, .5, .5)))[:3], metal=value("Metallic", 0), rough=value("Roughness", .4),
                          glow=list(o.color)[:3] if any(n.type == "OBJECT_INFO" for n in nodes) else None))
pathlib.Path(out).write_text(json.dumps(parts))
