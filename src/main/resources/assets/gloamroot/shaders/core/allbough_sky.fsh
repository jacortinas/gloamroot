#version 330
#extension GL_ARB_separate_shader_objects : require

// What lies outside the tree. The picture holds the far leaves and branches; wherever it is clear, this draws the void.
// How solid the picture is says how near: 1.0, 0.8 or 0.6.
// GameTime runs from 0 to 1 in twenty minutes and starts again, so everything here makes a whole number of turns in that time.

#include <minecraft:globals.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec3 toward;

layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;
const float GRAIN = 512.0; // half of `side` in skybox.clj, so that the void has pixels the size of the leaves'

float turns(float n) { return TAU * GameTime * n; }

mat3 about(vec3 axis, float angle) {
    float s = sin(angle), c = cos(angle);
    vec3 a = axis * (1.0 - c), b = axis * s;
    return mat3(a.x * axis + vec3(c, b.z, -b.y), a.y * axis + vec3(-b.z, c, b.x), a.z * axis + vec3(b.y, -b.x, c));
}

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float haze(vec3 p) { return 0.64 * noise(p) + 0.36 * noise(p * 2.03 + 9.0); }

float clouds(vec3 p) {
    return 0.5 * noise(p) + 0.26 * noise(p * 2.03 + 9.0) + 0.14 * noise(p * 4.1 + 21.0) + 0.1 * noise(p * 8.3 + 5.0);
}

// --- far away ---------------------------------------------------------------

vec3 stars(vec3 d, float many) {
    vec3 p = d * 150.0, cell = floor(p);
    float luck = hash(cell + 11.0);
    if (luck < 1.0 - many) return vec3(0.0);
    vec3 at = cell + 0.3 + 0.4 * vec3(hash(cell + 1.7), hash(cell + 5.1), hash(cell + 8.3));
    float kind = hash(cell + 3.9);
    float shine = smoothstep(0.42, 0.05, length(p - at)) * (0.03 + 1.6 * pow(kind, 9.0));
    shine *= 0.8 + 0.2 * sin(turns(floor(150.0 + 350.0 * luck * kind)) + 40.0 * kind);
    return shine * mix(vec3(1.0, 0.72, 0.55), vec3(0.72, 0.86, 1.0), hash(cell + 2.2));
}

// The colours between universes: old light, torn into threads, with darkness lying across it.
vec3 deep(vec3 d) {
    vec3 churn = vec3(cos(turns(2.0)), sin(turns(2.0)), cos(turns(3.0)));
    float fold = haze(d * 1.7 + 0.35 * churn);
    vec3 q = d * 2.3 + 2.6 * fold;
    float veil = smoothstep(0.38, 0.64, haze(d * 2.9 - fold * 1.8 + 50.0));
    float body = clouds(q + 4.0);
    float glow = pow(smoothstep(0.40, 0.80, body), 1.9);
    float thread = pow(1.0 - abs(2.0 * clouds(q * 1.5 - 0.4 * churn + 30.0) - 1.0), 7.0);
    float place = noise(d * 1.15 + 71.0);
    vec3 hue = mix(vec3(0.46, 0.030, 0.035), vec3(0.085, 0.040, 0.25), smoothstep(0.42, 0.6, place));
    hue = mix(hue, vec3(0.014, 0.13, 0.135), smoothstep(0.6, 0.76, place));
    vec3 light = hue * (0.55 * glow + 0.42 * thread * glow + 0.05 * thread);
    light += vec3(1.0, 0.50, 0.30) * 0.35 * pow(glow * thread, 2.0);
    light *= 1.0 - 0.93 * veil;
    return vec3(0.0006, 0.0008, 0.0020) + light + stars(d, 0.016 + 0.07 * glow) * (1.0 - 0.8 * veil);
}

// --- black holes ------------------------------------------------------------

// Follows light past a black hole, bending as it really would. Lengths are in widths of the hole, which is `away` of them
// from here. Turns `d` to the way the light came from, and gives the disc's own light, with what is left of the rest in w.
vec4 hole(inout vec3 d, vec3 at, vec3 axis, float away, float reach) {
    float close = dot(d, at);
    if (close < cos(reach)) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 p = -at * away, v = d, lit = vec3(0.0);
    vec3 side = normalize(cross(axis, vec3(0.31, 0.77, 0.55))), over = cross(axis, side);
    vec3 spin = cross(p, v);
    float bend = -1.5 * dot(spin, spin), left = 1.0;
    p += v * max(0.0, away - 13.0);
    for (int i = 0; i < 60; i++) {
        float r2 = dot(p, p), r = sqrt(r2);
        if (r < 1.02) { left = 0.0; break; }
        if (r > 14.0 && dot(p, v) > 0.0) break;
        float dt = clamp(0.16 * r, 0.07, 1.1);
        v += bend * p / (r2 * r2 * r) * dt;
        vec3 next = p + v * dt;
        float before = dot(p, axis), after = dot(next, axis);
        if (before * after < 0.0) {
            vec3 hit = mix(p, next, before / (before - after));
            float from = length(hit);
            if (from > 2.5 && from < 9.5) {
                float turn = atan(dot(hit, over), dot(hit, side)) + 5.5 / sqrt(from);
                float inner = turn - turns(34.0), outer = turn - turns(17.0);
                float torn = mix(clouds(vec3(2.2 * cos(inner), 2.2 * sin(inner), from * 1.9)),
                                 clouds(vec3(2.2 * cos(outer), 2.2 * sin(outer), from * 1.9 + 40.0)), smoothstep(3.5, 6.5, from));
                float thick = smoothstep(2.5, 3.0, from) * pow(smoothstep(9.5, 3.0, from), 1.4) * smoothstep(0.26, 0.66, torn);
                float toUs = dot(normalize(cross(axis, hit)), -normalize(v));
                float heat = pow(3.0 / from, 1.5);
                vec3 ember = mix(vec3(0.42, 0.028, 0.012), vec3(1.0, 0.36, 0.10), smoothstep(0.2, 0.62, heat));
                ember = mix(ember, vec3(1.0, 0.86, 0.72), smoothstep(0.62, 1.0, heat));
                lit += left * ember * thick * (0.25 + 2.3 * heat) * pow(1.0 + 0.62 * toUs, 3.0);
                left *= 1.0 - 0.85 * thick;
            }
        }
        p = next;
    }
    d = normalize(mix(d, normalize(v), smoothstep(cos(reach), cos(0.6 * reach), close)));
    return vec4(lit, left);
}

// --- other universes ----------------------------------------------------------

const vec4 UNIVERSES[9] = vec4[9]( // where each one is, and its size
    vec4(0.600, -0.777, -0.190, 0.036), vec4(0.661, 0.181, 0.728, 0.054), vec4(-0.056, -0.556, -0.829, 0.036),
    vec4(0.206, -0.787, -0.581, 0.038), vec4(-0.411, -0.547, 0.729, 0.085), vec4(-0.357, -0.918, -0.172, 0.063),
    vec4(-0.944, -0.139, 0.301, 0.097), vec4(-0.523, 0.846, 0.101, 0.046), vec4(-0.698, -0.425, -0.577, 0.046));

// A bubble with a whole sky in it. Some of them go out, and later there is light in them again.
void universe(inout vec3 seen, vec3 d, int number) {
    vec3 at = UNIVERSES[number].xyz;
    float size = UNIVERSES[number].w, which = float(number);
    vec3 off = (d - at) / size;
    float r2 = dot(off, off);
    if (dot(d, at) < 0.0 || r2 > 1.9) return;
    vec3 tint = mix(vec3(0.85, 0.30, 0.22), vec3(0.28, 0.55, 0.85), hash(vec3(which, 7.0, 7.0)));
    float alive = smoothstep(-0.75, -0.1, sin(turns(3.0) + 9.0 * which));
    if (r2 > 1.0) { seen += tint * alive * 0.09 * pow(max(0.0, 1.0 - (r2 - 1.0) / 0.9), 3.0); return; }
    float z = sqrt(1.0 - r2);
    vec3 in_ = about(at, turns(12.0)) * (off - at * z);
    float arms = clouds(in_ * 2.6 + 3.0 * clouds(in_ * 1.6 + which) + which);
    float heart = exp(-7.0 * r2);
    vec3 sky = tint * pow(smoothstep(0.4, 0.8, arms), 1.5) * z * 0.8 + mix(tint, vec3(1.0), 0.6) * heart * 0.55 * arms + stars(in_ * 0.6 + which, 0.2) * z;
    seen = sky * alive + tint * pow(1.0 - z, 4.0) * (0.05 + 0.4 * alive) + seen * 0.25 * pow(1.0 - z, 2.0);
}

// A hole through to somewhere else. The rim holds the whole of the other side, squeezed thin.
void throat(inout vec3 d, inout float through, vec3 at, float size) { // `through` becomes how near the middle it is, from 1 to 0.01
    vec3 off = (d - at) / size;
    float r = length(off);
    if (dot(d, at) < 0.0 || r > 3.0) return;
    if (r > 1.0) { d = normalize(d - off * size * 0.9 * smoothstep(3.0, 1.0, r) / (r * r)); return; }
    through = max(0.01, sqrt(1.0 - r * r));
    float open = 0.9 * r + 1.9 * pow(r, 6.0);
    vec3 there = normalize(vec3(-0.25, 0.12, 1.0)), side = normalize(cross(at, vec3(0.3, 1.0, 0.2))), over = cross(at, side); // a brighter place
    vec3 way = normalize(off + 1e-4), right = normalize(cross(there, vec3(0.3, 1.0, 0.2))), up = cross(there, right);
    d = about(there, turns(5.0)) * normalize(there * cos(open) + (right * dot(way, side) + up * dot(way, over)) * sin(open));
}

// --- the things that live there --------------------------------------------------

// Seen from below or above, for there is neither: a whale longer than a galaxy. Mostly, it is where the stars are missing.
void whale(inout vec3 seen, vec3 d, vec3 u, vec3 v, float laps, float start, float size) {
    float along = turns(laps) + start;
    vec3 at = u * cos(along) + v * sin(along), ahead = v * cos(along) - u * sin(along), side = cross(u, v);
    if (dot(d, at) < 0.2) return;
    float a = dot(d, ahead) / size, b = dot(d, side) / size;
    if (abs(a) > 2.2 || abs(b) > 1.6) return;
    float beat = turns(110.0);
    b += 0.07 * sin(1.7 * a + beat) * smoothstep(0.6, -1.5, a);
    float w = abs(b);
    float body = a > 0.35 ? 0.30 * sqrt(max(0.0, 1.0 - pow((a - 0.35) / 0.75, 2.4))) : 0.30 * pow(max(0.0, 1.0 - pow((0.35 - a) / 1.95, 1.5)), 1.25) + 0.012;
    float edge = a > -1.62 && a < 1.09 ? body - w : -1.0;
    float reachOut = 0.92 + 0.10 * sin(beat);                                  // its fins, swept back and beating
    float sweep = 0.42 - 0.75 * pow(w / reachOut, 1.6);
    edge = max(edge, min(reachOut - w, 0.15 * sqrt(max(0.0, 1.0 - w / reachOut)) + 0.02 - abs(a - sweep)));
    float fluke = -1.60 - 0.42 * pow(w / 0.62, 1.8) + 0.22 * pow(w / 0.62, 1.1);  // and its tail
    edge = max(edge, min(0.62 - w, 0.12 * (1.0 - w / 0.62) + 0.012 - abs(a - fluke)));
    float there = smoothstep(-0.006, 0.012, edge);
    if (there <= 0.0) return;
    float back = clamp(edge / 0.3, 0.0, 1.0);
    vec3 hide = vec3(0.0004, 0.0007, 0.0012) + vec3(0.0035, 0.0065, 0.0085) * smoothstep(0.10, -0.25, b) * (0.35 + 0.65 * noise(vec3(a * 5.0, b * 22.0, 3.0))) * (0.3 + back);
    float row = abs(w - 0.62 * body);                                          // one row of lights down each flank
    float lamp = step(0.45, hash(vec3(floor(a * 30.0), 2.0, 2.0))) * smoothstep(0.012, 0.004, length(vec2((fract(a * 30.0) - 0.5) / 30.0, row)));
    hide += vec3(0.05, 0.30, 0.32) * lamp * (0.04 + pow(0.5 + 0.5 * sin(3.0 * a + turns(75.0)), 8.0));
    seen = mix(seen, hide, there);
}

// Something with too many arms, and no light of its own.
void shadow(inout vec3 seen, vec3 d, vec3 at, vec3 side, float size) {
    if (dot(d, at) < 0.0) return;
    vec3 up = cross(at, side);
    vec2 p = vec2(dot(d, side), dot(d, up)) / size;
    float r = length(p);
    if (r > 2.6) return;
    p += 0.10 * vec2(sin(3.0 * p.y + turns(23.0)), sin(3.4 * p.x - turns(19.0))) * r;
    float angle = atan(p.y, p.x);
    float dark = smoothstep(0.62, 0.40, r + 0.10 * sin(3.0 * angle + turns(7.0)));
    for (float i = 0.0; i < 9.0; i++) {
        float lean = TAU * i / 9.0 + 0.5 * sin(2.4 * i) + (0.55 + 0.25 * sin(i * 5.0)) * sin(1.9 * r + 1.7 * i - turns(20.0 + 3.0 * i)) * r * 0.6;
        float apart = abs(mod(angle - lean + 0.5 * TAU, TAU) - 0.5 * TAU) * r;
        float longest = 1.7 + 0.8 * hash(vec3(i, 4.0, 4.0));
        float thick = 0.17 * pow(max(0.0, 1.0 - r / longest), 0.8);
        dark = max(dark, smoothstep(thick + 0.03, thick - 0.03, apart) * step(r, longest));
    }
    seen *= 1.0 - 0.97 * dark;
}

// Ships of someone else's. They arrive, hang there, and are gone.
vec3 ships(vec3 d) {
    vec3 light = vec3(0.0);
    for (float i = 0.0; i < 4.0; i++) {
        float clock = GameTime * 100.0 + 0.27 * i, when = floor(clock), t = clock - when;
        vec3 at = normalize(vec3(hash(vec3(when, i, 1.0)), hash(vec3(when, i, 2.0)), hash(vec3(when, i, 3.0))) - 0.5);
        if (dot(d, at) < 0.985 || t > 0.62) continue;
        vec3 way = normalize(cross(at, vec3(hash(vec3(when, i, 4.0)), 0.4, 0.3) - 0.2)), side = cross(at, way);
        float jump = exp(-90.0 * t) + exp(-90.0 * max(0.0, 0.62 - t));
        for (float k = 0.0; k < 5.0; k++) {
            vec2 slot = vec2(-0.008 * abs(k - 2.0), 0.0085 * (k - 2.0));
            vec2 p = vec2(dot(d, way), dot(d, side)) - slot;
            light += vec3(0.62, 0.85, 1.0) * smoothstep(0.0036, 0.0008, abs(p.y)) * smoothstep(0.003 + 0.09 * jump, 0.0, abs(p.x)) * (0.30 + 0.9 * jump);
        }
    }
    return light;
}

// --- suns -----------------------------------------------------------------------

// Each is a pixel. They drift between here and the leaves, and light a patch of whichever leaf is behind: that is how big leaves are.
const vec4 SUNS[16] = vec4[16]( // where each one is, and its colour from red to blue
    vec4(-0.416, 0.832, -0.368, 0.96), vec4(-0.314, -0.926, -0.212, 0.45), vec4(0.704, 0.269, 0.657, 0.94),
    vec4(-0.859, 0.441, 0.261, 0.99), vec4(0.201, -0.682, -0.703, 0.96), vec4(-0.847, -0.446, 0.291, 0.36),
    vec4(0.372, 0.475, -0.797, 0.22), vec4(-0.155, 0.919, 0.361, 0.23), vec4(0.823, -0.544, 0.165, 0.20),
    vec4(0.275, -0.961, 0.031, 0.20), vec4(-0.202, 0.438, 0.876, 0.62), vec4(-0.103, -0.206, 0.973, 0.90),
    vec4(0.246, 0.927, -0.284, 0.84), vec4(-0.082, -0.023, -0.996, 0.48), vec4(-0.829, 0.336, -0.447, 0.65),
    vec4(0.979, 0.174, -0.109, 0.80)
);

vec3 suns(vec3 d, vec3 surface) {
    vec3 light = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        if (dot(d, SUNS[i].xyz) < 0.96) continue;
        vec3 off = d - normalize(SUNS[i].xyz);
        float t2 = dot(off, off);
        vec3 tint = mix(vec3(1.0, 0.42, 0.16), vec3(0.72, 0.86, 1.0), SUNS[i].w);
        light += tint * (surface * 0.019 / (t2 + 0.0008) * smoothstep(0.07, 0.0, t2) + 0.000006 / (t2 + 0.000006) * smoothstep(0.004, 0.0, t2) + 2.5 * smoothstep(0.0000032, 0.0000012, t2));
    }
    return light;
}

// --- all of it ----------------------------------------------------------------

vec3 beyond(vec3 look, vec3 d) {
    float through = 0.0;
    throat(d, through, normalize(vec3(-0.80, 0.42, -0.35)), 0.17);
    throat(d, through, normalize(vec3(0.25, -0.85, 0.40)), 0.12);
    vec3 at = d;
    vec4 disc = vec4(0.0, 0.0, 0.0, 1.0);
    if (through == 0.0) {
        disc = hole(d, normalize(vec3(0.72, 0.18, -0.66)), normalize(vec3(0.30, 0.90, 0.42)), 15.0, 0.95);
        if (disc.w == 1.0) disc = hole(d, normalize(vec3(-0.45, -0.62, 0.64)), normalize(vec3(0.85, -0.25, 0.40)), 27.0, 0.50);
    }
    vec3 seen = vec3(0.0);
    if (disc.w > 0.0) {
        seen = deep(d);
        if (through > 0.0) seen = seen.grr * vec3(1.4, 1.5, 2.0) * smoothstep(0.0, 0.7, through);
        else for (int i = 0; i < 9; i++) universe(seen, d, i);
    }
    seen = disc.rgb + seen * disc.w;
    if (through == 0.0) {
        shadow(seen, at, normalize(vec3(0.15, 0.75, 0.70)), normalize(cross(vec3(0.15, 0.75, 0.70), vec3(1.0, 0.3, 0.1))), 0.42);
        whale(seen, look, normalize(vec3(0.6, 0.5, 0.62)), normalize(cross(vec3(0.6, 0.5, 0.62), vec3(0.2, 1.0, -0.3))), 3.0, 0.0, 0.42);
        whale(seen, look, normalize(vec3(-0.7, 0.2, 0.68)), normalize(cross(vec3(-0.7, 0.2, 0.68), vec3(1.0, 0.1, 0.5))), -2.0, 2.0, 0.24);
        seen += ships(at);
    }
    return seen;
}

void main() {
    vec4 leaf = texture(Sampler0, texCoord0);
    vec3 cube = toward / max(abs(toward.x), max(abs(toward.y), abs(toward.z)));
    vec3 cell = (floor(cube * GRAIN) + 0.5) / GRAIN;
    vec3 look = normalize(mix(cell, cube, step(0.9999, abs(cube))));
    vec3 d = about(normalize(vec3(0.35, 0.8, -0.48)), turns(1.0)) * look;
    if (leaf.a > 0.5) {
        vec3 dust = mix(vec3(0.020, 0.0035, 0.004), vec3(0.005, 0.004, 0.016), noise(d * 1.15 + 71.0)); // the void's glow, in between
        vec3 lit = leaf.rgb * leaf.rgb + dust * (1.25 - leaf.a) * pow(haze(d * 2.2 + 4.0), 2.0) + suns(d, leaf.rgb * leaf.rgb * 1.5 + 0.004);
        fragColor = vec4(sqrt(lit / (1.0 + 0.5 * lit)), 1.0);
        return;
    }
    vec3 seen = beyond(look, d) + suns(d, vec3(0.0));
    seen = pow(1.0 - exp(-1.6 * seen), vec3(1.0 / 2.0));
    fragColor = vec4(seen + (hash(cell * 997.0) - 0.5) / 160.0, 1.0);
}
