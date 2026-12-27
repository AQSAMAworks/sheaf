"""Times two frames of a part-two scene in Cycles or EEVEE, without motion blur: still.py <scene> <frame> CYCLES|BLENDER_EEVEE <picture>"""
import pathlib, sys, time
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[3] / "two"))
import bpy, scenes

name, frame, engine, out = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4]
s = scenes.build(name); s.bake([frame, frame + 1]); r = s.scene.render
r.engine = engine; r.resolution_x, r.resolution_y = 1600, 900; r.use_motion_blur = False; r.image_settings.file_format = "PNG"
if engine == "CYCLES":
    c = s.scene.cycles; c.samples = 16; c.use_adaptive_sampling = True; c.adaptive_threshold = .07; c.use_denoising = True; c.denoiser = "OPENIMAGEDENOISE"
else: s.scene.eevee.taa_render_samples = 16; s.scene.eevee.use_raytracing = True
for f in (frame, frame + 1):
    s.scene.frame_set(f); r.filepath = f"{out}-{f}.png"; t = time.time(); bpy.ops.render.render(write_still=True); print(name, engine, f, f"{time.time() - t:.1f}s", flush=True)
