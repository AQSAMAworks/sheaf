// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/**
 * The programs that draw glass, each compiled the first time it is asked for. Everything about a pane is worked out in
 * one pass over its pixels: its outline, how its edge bends the page, its colour, the light along it. Whatever each
 * part costs is paid once a pixel, and nothing in it needs a second picture.
 */
internal object GlassShaders {
    /** One pane. */
    val pane by lazy(LazyThreadSafetyMode.NONE) { glassProgram(Outline + Material + OnePane + Main) }

    /** Two panes of colours of their own that run together as they come near. */
    val twin by lazy(LazyThreadSafetyMode.NONE) { glassProgram(Outline + Material + TwoPanes + Main) }

    /** What a pane, or two that run together, leave on the page under them. */
    val shadow by lazy(LazyThreadSafetyMode.NONE) { glassProgram(Outline + Joint + Shadow) }

    /** A page going out of focus towards its edge. */
    val edge by lazy(LazyThreadSafetyMode.NONE) { glassProgram(Edge) }
}

/** How far a point is from a rounded slab (x, under zero inside it) and which way is out of it (yz, nothing deep inside). */
private const val Outline = """
float3 slab(float2 p, float2 halfSize, float4 radii, float band) {
    float r = p.x > 0.0 ? (p.y > 0.0 ? radii.z : radii.y) : (p.y > 0.0 ? radii.w : radii.x);
    float2 a = abs(p);
    float2 q = a - halfSize + r;
    float apart = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    // The way out turns round a corner at least as wide as the band that bends, or it would break along the diagonal.
    float turn = min(max(r, band), min(halfSize.x, halfSize.y));
    float2 g = max(a - halfSize + turn, float2(0.0));
    return float3(apart, g / max(length(g), 0.001) * float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0));
}
"""

/**
 * The colour of glass over what is behind it; [GlassTone.over] is the same sums, and the tests hold those to account.
 * They are done on light and not on numbers in a file: the curve sets the very quantity that contrast is made of.
 */
private const val Material = """
uniform shader content;
uniform float2 size;
// Band, how far it bends, how far colours part, and the thickness of the line of light.
uniform float4 lens;
// Where the light comes from, how strong it is on the edge, and how much shade lies inside the edge.
uniform float4 light;
// How far the pane has formed: at nothing there is only the page.
uniform float form;

float3 toned(float3 c, float4 tint, float4 curve) {
    float3 l = c * c;
    float3 w = float3(0.2126, 0.7152, 0.0722);
    l = max(mix(float3(dot(l, w)), l, curve.z), float3(0.0));
    float y = dot(l, w);
    float far = (curve.y > 0.5 ? max(1.0 - y, 0.0) : y) / curve.x;
    float kept = inversesqrt(1.0 + far * far);
    l = curve.y > 0.5 ? mix(float3(1.0), l, kept) : l * kept;
    return sqrt(mix(min(l, float3(1.0)), tint.rgb, tint.a));
}
"""

private const val OnePane = """
uniform float4 box;
uniform float4 radii;
uniform float4 tint;
uniform float4 curve;

float3 field(float2 at) { return slab(at - box.xy, box.zw, radii, lens.x); }

float3 coloured(float2 at, float3 c) { return toned(c, tint, curve); }
"""

/**
 * Two outlines as one: where they are near, the distance to both is less than to either, so a neck grows between them.
 * The light and the bending follow the joint outline, and need not know that there are two.
 */
private const val Joint = """
uniform float4 box;
uniform float4 radii;
uniform float4 box2;
uniform float4 radii2;
uniform float fuse;

float3 joined(float2 at, float band) {
    float3 a = slab(at - box.xy, box.zw, radii, band);
    if (box2.z <= 0.0) return a;
    float3 b = slab(at - box2.xy, box2.zw, radii2, band);
    float k = max(fuse, 0.001);
    float h = clamp(0.5 + 0.5 * (b.x - a.x) / k, 0.0, 1.0);
    float2 way = mix(b.yz, a.yz, h);
    return float3(mix(b.x, a.x, h) - k * h * (1.0 - h), way / max(length(way), 0.001) * min(length(way) * 4.0, 1.0));
}
"""

private const val TwoPanes = Joint + """
uniform float4 tint;
uniform float4 curve;
uniform float4 tint2;
uniform float4 curve2;

float3 field(float2 at) { return joined(at, lens.x); }

float3 coloured(float2 at, float3 c) {
    float a = slab(at - box.xy, box.zw, radii, lens.x).x;
    float b = slab(at - box2.xy, box2.zw, radii2, lens.x).x;
    float run = max(fuse * 0.5, 1.0);
    float second = smoothstep(-run, run, a - b);
    if (second <= 0.0) return toned(c, tint, curve);
    if (second >= 1.0) return toned(c, tint2, curve2);
    return mix(toned(c, tint, curve), toned(c, tint2, curve2), second);
}
"""

private const val Main = """
float3 seen(float2 at) {
    half4 c = content.eval(clamp(at, float2(0.5), size - 0.5));
    // Past the end of the page there is nothing to see through to, so the glass is only its own colour there.
    return float3(c.rgb) + (1.0 - float(c.a)) * sqrt(tint.rgb);
}

half4 plain(float2 at) {
    float3 c = seen(at);
    return half4(half3(mix(c, coloured(at, c), form)), 1.0);
}

half4 main(float2 at) {
    float3 f = field(at);
    float inside = -f.x;
    float cover = clamp(inside + 0.5, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0);
    // Flat glass, which is most of a pane: there is only its colour to see to.
    if (inside > lens.x) return plain(at) * half(min(form * 3.0, 1.0));
    inside = max(inside, 0.0);

    // The edge is a drop's: it stretches what lies a little further in out to the rim, less and less to where it is flat.
    float rise = 1.0 - clamp(inside / lens.x, 0.0, 1.0);
    float push = lens.y * pow(rise, 2.2) * form;
    float3 c = seen(at - f.yz * push);
    float apart = push * lens.z;
    if (apart > 0.4) {
        c.r = seen(at - f.yz * (push - apart)).r;
        c.b = seen(at - f.yz * (push + apart)).b;
    }
    c = mix(c, coloured(at, c), form);

    // The light: a fine line where the edge faces it, a weaker one where it leaves on the far side, almost none between.
    float facing = dot(f.yz, light.xy);
    float line = lens.w;
    float bead = exp(-(inside - line) * (inside - line) / (line * line * 0.8));
    float lit = 0.08 + pow(max(facing, 0.0), 2.0) + 0.5 * pow(max(-facing, 0.0), 3.0);
    float body = rise * rise * rise * (0.10 + 0.12 * max(facing, 0.0));
    // The far side is in the pane's own shade, which is what gives it an edge on a white page.
    float shade = light.w * exp(-inside / (line * 3.2)) * (0.62 - 0.38 * facing);
    c *= 1.0 - shade * form;
    c = mix(c, float3(1.0), clamp((bead * lit + body) * light.z * form, 0.0, 1.0));
    // Where it has hardly formed the page itself is still seen, for the glass shows it a little out of focus.
    return half4(half3(c), 1.0) * half(cover * min(form * 3.0, 1.0));
}
"""

private const val Shadow = """
// How soft it is, how far it falls, and how dark the wide and the close one are.
uniform float4 fall;

half4 main(float2 at) {
    float wide = joined(at - float2(0.0, fall.y), 0.0).x;
    float near = joined(at - float2(0.0, fall.y * 0.2), 0.0).x;
    float dark = fall.z / (1.0 + exp(1.7 * wide / fall.x)) + fall.w / (1.0 + exp(1.7 * near / (fall.x * 0.16)));
    return half4(0.0, 0.0, 0.0, half(dark));
}
"""

/**
 * Laid over the page that it blurs. The picture it reads is out of focus already, so a few points spread wider towards
 * the edge make it steadily more so, where a blur of its own would read many times as many and still show their pattern.
 */
private const val Edge = """
uniform shader content;
uniform float2 size;
uniform float bottom;
uniform float reach;
uniform float4 ground;

half4 main(float2 at) {
    float down = at.y / size.y;
    float near = bottom > 0.5 ? down : 1.0 - down;
    float shown = smoothstep(0.0, 0.42, near);
    if (shown <= 0.0) return half4(0.0);
    float wide = reach * smoothstep(0.15, 1.0, near);
    half4 page = content.eval(at);
    if (wide > 0.5) {
        float2 last = size - 0.5;
        page = page * 0.28
            + content.eval(clamp(at + float2(0.38, 0.92) * wide, float2(0.5), last)) * 0.18
            + content.eval(clamp(at + float2(-0.92, 0.38) * wide, float2(0.5), last)) * 0.18
            + content.eval(clamp(at + float2(-0.38, -0.92) * wide, float2(0.5), last)) * 0.18
            + content.eval(clamp(at + float2(0.92, -0.38) * wide, float2(0.5), last)) * 0.18;
    }
    float cover = ground.a * smoothstep(0.1, 1.0, near);
    // A little noise, below what an eye can see, keeps the slow fade from breaking into bands.
    float grain = (fract(sin(dot(at, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    float3 c = mix(float3(page.rgb), ground.rgb * float(page.a), cover) + grain * cover;
    return half4(half3(c), page.a) * half(shown);
}
"""
