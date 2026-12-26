#version 330

#moj_import <whitevisuals:exact.glsl>

// Bühne der Vorschau: Ringplanet, Skyline und Magiekreis unter den Füßen statt der Welt
uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

const vec3 CYAN = vec3(0.36, 0.93, 1.0);

float tri(vec2 p, float r) { // Umriss eines gleichseitigen Dreiecks
    float d = max(-p.y, max(p.x * 0.8660254 + p.y * 0.5, -p.x * 0.8660254 + p.y * 0.5));
    return abs(d - r * 0.5);
}

float line(float d, float w, float px) { return 1.0 - smoothstep(w, w + px * 1.5, d); }

// Magiekreis: Ringe, Sechsstern, Schriftzeichen; p in Blöcken, Radius 1
float sigil(vec2 p, float px, float t) {
    float r = length(p), sum = 0.0;
    if (r > 1.3) return 0.0;
    for (int i = 0; i < 6; i++) {
        float at = i == 0 ? 1.0 : i == 1 ? 0.95 : i == 2 ? 0.77 : i == 3 ? 0.73 : i == 4 ? 0.38 : 0.16;
        sum = max(sum, line(abs(r - at), i % 2 == 0 ? 0.006 : 0.0025, px));
    }
    float c = cos(t * 0.14), s = sin(t * 0.14);
    vec2 a = mat2(c, s, -s, c) * p, b = mat2(c, -s, s, c) * p;
    float inside = 1.0 - smoothstep(0.73, 0.735, r);
    sum = max(sum, line(min(tri(a, 0.73), tri(-a, 0.73)), 0.004, px) * inside);
    sum = max(sum, line(min(abs(a.x), min(abs(a.x * 0.5 + a.y * 0.8660254), abs(a.x * 0.5 - a.y * 0.8660254))), 0.003, px) * step(0.16, r) * (1.0 - step(0.38, r)));
    // 28 Zeichen im äußeren Band, je 3 x 5 Punkte
    float turn = (atan(b.y, b.x) / 6.2831853 + 0.5) * 28.0;
    vec2 glyph = vec2(fract(turn) * 5.0 - 1.0, (r - 0.80) / 0.12 * 5.0);
    if (glyph.x > 0.0 && glyph.x < 3.0 && glyph.y > 0.0 && glyph.y < 5.0)
        sum = max(sum, step(0.46, hash(floor(glyph) + floor(turn) * 17.0)) * (1.0 - smoothstep(0.012, 0.05, px)) * 0.85);
    return max(sum, exp(-abs(r - 0.97) * 16.0) * 0.32 + exp(-r * r * 3.0) * 0.12);
}

float skyline(float x, float seed) { return floor((noise(vec2(x * 1.7, seed)) * 0.7 + noise(vec2(x * 5.0, seed + 4.0)) * 0.3) * 9.0) / 9.0; }

void main() {
    float t = num(19), fade = num(20), middle = num(21);
    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 s = vec2((texCoord.x * 2.0 - 1.0 - middle) * size.x / size.y, texCoord.y * 2.0 - 1.0);

    // Himmel: oben tiefes Blau, um den Planeten helles Türkis
    vec3 color = mix(vec3(0.42, 0.95, 1.0), vec3(0.05, 0.42, 0.86), smoothstep(-0.55, 0.35, s.y));
    color = mix(color, vec3(0.01, 0.11, 0.36), smoothstep(0.1, 1.3, s.y + 0.25 * abs(s.x)));
    vec2 cell = s * 17.0, id = floor(cell);
    float h = hash(id);
    float star = step(0.9, h) * exp(-pow(length(fract(cell) - 0.3 - 0.4 * vec2(hash(id + 3.0), hash(id + 9.0))) * 15.0, 2.0)) * (0.55 + 0.45 * sin(t * (1.0 + h * 2.0) + h * 90.0));

    // Planet: oben im Licht, unten im Schatten
    vec2 c = vec2(0.12, 0.42);
    const float R = 0.98;
    vec2 q = (s - c) / R;
    float r = length(q), soft = 2.0 / size.y / R;
    vec2 k = vec2(cos(0.13), sin(0.13));
    vec2 tilt = vec2(dot(q, k), dot(q, vec2(-k.y, k.x)));
    float swirl = noise(vec2(tilt.x * 0.9 + t * 0.01, tilt.y * 5.0)) * 0.6 + noise(vec2(tilt.x * 2.0 - t * 0.014, tilt.y * 13.0 + 6.0)) * 0.4;
    float v = tilt.y + (swirl - 0.5) * 0.18;
    vec3 ball = mix(vec3(0.05, 0.1, 0.17), vec3(0.24, 0.33, 0.42), smoothstep(-0.95, -0.4, v));
    ball = mix(ball, vec3(0.1, 0.42, 0.74), smoothstep(-0.36, 0.12, v));
    ball = mix(ball, vec3(0.72, 0.92, 1.0), smoothstep(0.1, 0.62, v + (swirl - 0.5) * 0.5) * (0.5 + 0.6 * swirl));
    ball *= 0.55 + 0.5 * sqrt(max(0.0, 1.0 - min(r, 1.0) * min(r, 1.0))) + 0.15;
    ball += CYAN * pow(clamp(r, 0.0, 1.0), 14.0) * 0.35;
    float body = 1.0 - smoothstep(1.0 - soft, 1.0 + soft, r);
    color += CYAN * 0.5 * exp(-max(r - 1.0, 0.0) * 5.5) * (1.0 - body);
    color = mix(color + star * (1.0 - body), ball, body);

    // Ringe: vorn über dem Planeten, hinten von ihm verdeckt
    float ring = length(vec2(tilt.x, (tilt.y + 0.1) / 0.15)), wide = 1.0 / 0.15 * soft;
    float band = smoothstep(1.18, 1.18 + wide, ring) * (1.0 - smoothstep(2.05, 2.05 + wide, ring));
    float grain = 0.35 + 0.65 * smoothstep(0.25, 0.7, noise(vec2(ring * 21.0, 2.0)) * 0.65 + noise(vec2(ring * 57.0, 8.0)) * 0.35);
    grain *= 1.0 - 0.85 * smoothstep(0.025, 0.0, abs(ring - 1.63) - 0.02);
    float shown = band * grain * (tilt.y + 0.1 > 0.0 ? 1.0 - body : 1.0);
    color = mix(color, mix(vec3(0.62, 0.72, 0.8), vec3(1.0), grain) * (0.85 + 0.25 * sin(tilt.x * 2.2 + 0.6)), shown * 0.9);

    // Skyline und Boden im Dunst
    float back = -0.60 + 0.26 * skyline(s.x + 3.0, 2.0), front = -0.72 + 0.24 * skyline(s.x * 0.8 + 9.0, 7.0), px = 2.0 / size.y;
    color = mix(color, mix(vec3(0.2, 0.76, 0.9), vec3(0.12, 0.52, 0.76), smoothstep(-0.7, -0.35, s.y)), 1.0 - smoothstep(back, back + px, s.y));
    color = mix(color, mix(vec3(0.1, 0.5, 0.72), vec3(0.05, 0.32, 0.55), smoothstep(-0.8, -0.5, s.y)), 1.0 - smoothstep(front, front + px, s.y));
    color = mix(color, vec3(0.03, 0.26, 0.5), smoothstep(-0.62, -1.05, s.y) * 0.85);

    // Magiekreis liegt wirklich unter den Füßen: Blickstrahl trifft die Bodenebene
    mat4 back4 = unview();
    vec4 a4 = back4 * vec4(texCoord * 2.0 - 1.0, -1.0, 1.0), b4 = back4 * vec4(texCoord * 2.0 - 1.0, 1.0, 1.0);
    vec3 from = a4.xyz / a4.w, to = b4.xyz / b4.w, feet = three(16);
    vec3 way = to - from;
    vec3 hit = from + way * ((feet.y - from.y) / min(way.y, -1e-4)) - feet;
    vec2 flat2 = hit.xz / 1.35;
    float grid = length(fwidth(flat2)) * 0.7;
    if (way.y < 0.0) {
        float glow = sigil(flat2, grid, t) * (0.88 + 0.12 * sin(t * 1.7));
        color += CYAN * glow * 0.95 + vec3(0.6) * glow * glow * 0.35;
    }

    // Lichtpunkte steigen vor der Bühne auf
    for (int i = 0; i < 2; i++) {
        vec2 m = s * (6.0 + float(i) * 4.0) + vec2(sin(t * 0.3 + float(i)) * 0.4, -t * (0.22 + 0.1 * float(i))), mi = floor(m);
        float mh = hash(mi + float(i) * 40.0);
        color += vec3(0.8, 0.97, 1.0) * step(0.82, mh) * exp(-pow(length(fract(m) - 0.3 - 0.4 * vec2(mh, hash(mi + 5.0))) * 17.0, 2.0)) * (0.5 + 0.5 * sin(t * 2.0 + mh * 50.0)) * smoothstep(0.7, -0.4, s.y);
    }
    color += (hash(gl_FragCoord.xy + fract(t) * 61.0) - 0.5) / 255.0;
    fragColor = vec4(mix(texture(InSampler, texCoord).rgb, color, fade), 1.0);
}
