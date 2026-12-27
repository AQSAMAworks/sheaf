"""Renders one scene's frames as linear EXR, with a JSON of where the marks are: render.py <scene> <first> <end> <folder> [options]

Frames are the film's. --size 1920x1080, --spp 32, --step 1, --gpu. A frame that is already there is left alone.
"""
import argparse, json, os, pathlib, sys, time
sys.path.insert(0, str(pathlib.Path(__file__).parent))
import bpy, scenes, stage

a = argparse.ArgumentParser(); a.add_argument("scene"); a.add_argument("first", type=int); a.add_argument("end", type=int); a.add_argument("out")
a.add_argument("--size", default="1920x1080"); a.add_argument("--spp", type=int, default=32); a.add_argument("--step", type=int, default=1); a.add_argument("--frames"); a.add_argument("--gpu", action="store_true"); a.add_argument("--blur", type=float, default=.5)
a = a.parse_args(); out = pathlib.Path(a.out); out.mkdir(parents=True, exist_ok=True); began = time.time()
s = scenes.build(a.scene); frames = [int(x) for x in a.frames.split(",")] if a.frames else list(range(a.first, a.end, a.step)); s.bake(frames); sc = s.scene; r = sc.render; c = sc.cycles
r.engine = "CYCLES"; r.resolution_x, r.resolution_y = map(int, a.size.split("x")); r.fps = 60; r.use_motion_blur = a.blur > 0; r.motion_blur_shutter = a.blur; r.use_persistent_data = True
sc.view_settings.view_transform = "Raw" if False else "Standard"; r.image_settings.file_format = "OPEN_EXR"; r.image_settings.color_depth = "16"; r.image_settings.exr_codec = "ZIP"; r.image_settings.color_mode = "RGB"
c.samples = a.spp; c.use_adaptive_sampling = True; c.adaptive_threshold = .07; c.adaptive_min_samples = 8; c.max_bounces = 5; c.diffuse_bounces = 1; c.glossy_bounces = 3; c.transmission_bounces = 2; c.transparent_max_bounces = 24
c.caustics_reflective = c.caustics_refractive = False; c.sample_clamp_indirect = 4; c.blur_glossy = 1; c.use_light_tree = True
# What glows is seen, and seen in reflections; asking each of a thousand small lamps at every bounce buys nothing.
for m in bpy.data.materials:
    if len(bpy.data.objects) > 400 or a.scene == "tunnel": m.cycles.emission_sampling = "NONE"
c.use_denoising = True; c.denoiser = "OPENIMAGEDENOISE"; c.denoising_input_passes = "RGB_ALBEDO_NORMAL"; c.denoising_prefilter = "FAST"; c.denoising_quality = "BALANCED" if a.gpu else "FAST"
if a.gpu:
    p = bpy.context.preferences.addons["cycles"].preferences; p.compute_device_type = "OPTIX"; p.get_devices()
    for d in p.devices: d.use = d.type == "OPTIX"
    c.device = "GPU"; c.denoising_use_gpu = True
print(f"{a.scene}: built in {time.time() - began:.1f}s, {len(bpy.data.objects)} objects", flush=True)
marks = {}
for f in frames:
    p = out / f"{f:05d}.exr"; sc.frame_set(f); marks[f] = s.project(f / stage.FPS)
    if p.exists(): continue
    t = time.time(); r.filepath = str(out / f"tmp-{a.scene}-{a.first}.exr"); bpy.ops.render.render(write_still=True); os.rename(r.filepath, p); print(f"{a.scene} {f} {time.time() - t:.2f}s", flush=True)
(out / f"marks-{a.scene}-{a.first:05d}.json").write_text(json.dumps(marks))
