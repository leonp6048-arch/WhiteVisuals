#version 330

// Belebt eine Aufnahme aus dem Spiel: ruhige Kamerafahrt, wiegende Landschaft, dazu je Szene Blüten, Pollen, Blätter, Schnee oder Nordlicht
uniform sampler2D InSampler;
uniform sampler2D PictureSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float read16(int index) {
    vec3 c = texelFetch(ParamsSampler, ivec2(index, 0), 0).rgb;
    return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0;
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 p) {
    return 0.5 * noise(p) + 0.3 * noise(p * 2.1 + 7.3) + 0.2 * noise(p * 4.3 + 1.7);
}

// Fallendes in Zellen: je Ebene ein Teilchen pro Zelle; liefert Deckkraft und Drehung für die Form
vec2 flake(vec2 p, float scale, vec2 speed, float time, float size, float seed, out float spin, out vec2 local) {
    p = p * scale - speed * time + vec2(sin(time * 0.6 + p.y * 0.5 + seed) * 0.3, 0.0);
    vec2 cell = floor(p);
    float h = hash(cell + seed);
    vec2 at = 0.5 + 0.32 * vec2(sin(time * (0.5 + h) + h * 40.0), cos(time * (0.4 + h * 0.7) + h * 17.0));
    local = (fract(p) - at) / (size * (0.6 + 0.8 * hash(cell + seed + 3.1)));
    spin = h * 6.2831853 + time * (h - 0.5) * 3.0;
    return vec2(step(hash(cell + seed + 9.7), 0.5), h);
}

void main() {
    vec2 size = vec2(textureSize(InSampler, 0));
    float time = read16(0) * 600.0, aspect = size.x / size.y, fresh = read16(4);
    vec2 pointer = vec2(read16(1), read16(2)) - 0.5;
    int scene = int(texelFetch(ParamsSampler, ivec2(3, 0), 0).r * 255.0 + 0.5); // 1 Frühling, 2 Sommer, 3 Herbst, 4 Winter, 5 Nordlicht, 6 Weltall, 7 Abendrot
    vec2 uv = vec2(texCoord.x, 1.0 - texCoord.y); // y nach unten

    // Bild füllt den Schirm, beschnitten statt verzerrt
    vec2 fit = aspect > 16.0 / 9.0 ? vec2(1.0, (16.0 / 9.0) / aspect) : vec2(aspect / (16.0 / 9.0), 1.0);
    // Kamera: langsames Vor und Zurück, Schwenk und Maus; Nahes (unten) bewegt sich stärker als der Himmel
    float breath = sin(time * 0.075), near = smoothstep(0.25, 1.0, uv.y);
    float zoom = 0.925 - 0.022 * breath;
    vec2 pan = vec2(sin(time * 0.05) * 0.012, sin(time * 0.037) * 0.006) + pointer * vec2(0.016, 0.01) * (0.35 + near);
    // Wind: Landschaft wiegt sich kaum merklich, Wolken ziehen als sanfte Verwerfung
    float gust = noise(vec2(uv.x * 3.0 - time * 0.25, uv.y * 2.0)) - 0.5;
    vec2 sway = vec2(sin(uv.y * 38.0 + uv.x * 21.0 + time * 1.5) * 0.0005 * near, 0.0) * (1.0 + 2.0 * gust);
    sway += (vec2(noise(uv * vec2(4.0, 7.0) + vec2(time * 0.06, 0.0)), noise(uv * vec2(5.0, 6.0) + vec2(3.0 - time * 0.05, 9.0))) - 0.5) * 0.004 * (1.0 - near);
    if (scene == 6) sway = vec2(0.0); // im All weht nichts
    vec2 at = (uv - 0.5) * fit * zoom + 0.5 + pan + sway;
    vec3 color = texture(PictureSampler, at).rgb;
    float light = dot(color, vec3(0.299, 0.587, 0.114));
    vec2 p = vec2(uv.x * aspect, uv.y) + pointer * 0.03;

    if (scene == 5) { // Nordlicht: Vorhänge aus gestreckten Strahlen, nur vor dunklem Himmel
        float sky = (1.0 - smoothstep(0.35, 0.72, uv.y)) * (1.0 - smoothstep(0.25, 0.6, light));
        for (int i = 0; i < 3; i++) {
            float fi = float(i), drift = time * (0.02 + 0.008 * fi);
            float path = 0.2 + 0.1 * fi + 0.13 * (fbm(vec2(p.x * 0.9 + drift + fi * 5.0, fi)) - 0.5) * 2.0;
            float rays = fbm(vec2(p.x * (9.0 + fi * 4.0) + drift * 12.0, fi * 3.0 + time * 0.05));
            float above = path + 0.1 - uv.y; // Strahlen ragen vom Saum nach oben
            float curtain = smoothstep(-0.035, 0.01, above) * exp(-max(above, 0.0) * (4.5 + 4.0 * rays));
            vec3 tone = mix(vec3(0.16, 0.95, 0.62), fi < 1.5 ? vec3(0.22, 0.62, 1.0) : vec3(0.62, 0.32, 1.0), clamp(above * 3.6 + fi * 0.12, 0.0, 1.0));
            color += tone * curtain * (0.25 + rays) * 0.42 * sky * (0.75 + 0.25 * sin(time * 0.35 + fi * 2.0));
        }
    }
    if (scene != 6) { // Dunst zieht in zwei Bahnen durch die Landschaft und nimmt ihre Farbe an
        float drift = fbm(vec2(p.x * 1.6 - time * 0.018, uv.y * 5.0 + time * 0.006)) * 0.6 + fbm(vec2(p.x * 3.4 + time * 0.03, uv.y * 9.0)) * 0.4;
        float band = smoothstep(0.36, 0.6, uv.y) * (1.0 - smoothstep(0.66, 0.95, uv.y));
        vec3 air = vec3(0.06);
        for (int i = 0; i < 6; i++) air += texture(PictureSampler, vec2(at.x + (float(i) - 2.5) * 0.09, 0.3)).rgb * 0.11; // breit gemittelt, sonst stehen Bäume als Streifen im Dunst
        color = mix(color, max(color, air), band * smoothstep(0.38, 0.72, drift) * 0.42);
    }
    if (scene == 1 || scene == 2 || scene == 7) { // Sonnenstrahlen schräg von oben, atmen
        float beam = p.x * 0.75 + p.y * 0.55;
        float shafts = smoothstep(0.45, 0.95, fbm(vec2(beam * 5.0 + time * 0.03, time * 0.04)));
        color += vec3(1.0, 0.9, 0.7) * shafts * (1.0 - uv.y) * (scene == 2 ? 0.15 : 0.09);
    }

    if (scene == 6) { // funkelnde Sterne in zwei Tiefen, die Sonne atmet, ab und zu eine Sternschnuppe; Maße wie in tools/space.py
        vec2 px = at * vec2(1920.0, 1080.0);
        color = 1.0 - pow(1.0 - clamp(color, 0.0, 1.0), vec3(1.4)); // heller, ohne dass Blau abreißt: die Menüfläche darüber dunkelt ab
        float open = smoothstep(4.0, 60.0, distance(px, vec2(1340.0, 1790.0)) - 1180.0); // hinter dem Planeten keine Sterne
        for (int i = 0; i < 2; i++) {
            float fi = float(i), cell = 74.0 - 30.0 * fi;
            vec2 q = px + pointer * (26.0 - 14.0 * fi) + vec2(time * (0.9 - 0.4 * fi), 0.0), id = floor(q / cell);
            float h = hash(id + fi * 31.0);
            if (h > 0.4) continue;
            float d = distance(q, (id + 0.2 + 0.6 * vec2(hash(id + 1.7), hash(id + 4.3))) * cell);
            float twinkle = pow(0.5 + 0.5 * sin(time * (0.7 + h * 4.0) + h * 90.0), 2.0);
            vec3 tone = mix(vec3(0.72, 0.85, 1.0), vec3(1.0, 0.88, 0.74), hash(id + 7.9));
            color += tone * open * (0.25 + 0.75 * twinkle) * (exp(-d * d * 0.9) + (h < 0.06 ? 0.35 * exp(-d * 0.32) : 0.0)) * (0.9 - 0.35 * fi);
        }
        float far = distance(px, vec2(1656.7, 650.0));
        color += vec3(0.55, 0.68, 1.0) * (0.5 + 0.5 * sin(time * 0.4)) * 0.16 / (1.0 + pow(far / 130.0, 2.0)) + vec3(1.0, 0.95, 0.88) * (0.6 * exp(-far / 16.0) + 0.3 * exp(-far / 50.0));
        float turn = floor(time / 9.0), age = fract(time / 9.0) * 9.0;
        vec2 way = normalize(vec2(-1.0, 0.34 + 0.2 * hash(vec2(turn, 2.0)))), rel = px - vec2(900.0 + 900.0 * hash(vec2(turn, 5.0)), 60.0 + 220.0 * hash(vec2(turn, 8.0))) - way * age * 900.0;
        float behind = -dot(rel, way), side = abs(dot(rel, vec2(-way.y, way.x)));
        color += vec3(0.8, 0.9, 1.0) * open * step(0.0, behind) * exp(-behind / 70.0) * exp(-side * side * 0.8) * smoothstep(0.0, 0.12, age) * smoothstep(0.9, 0.4, age);
    }

    for (int i = 0; i < 6 && scene != 6; i++) {
        float fi = float(i), depth = fi / 5.0, spin;
        vec2 local;
        if (scene == 1 || scene == 3) { // Blüten und Blätter: kleine Ellipsen, die sich drehen und taumeln
            vec2 hit = flake(p, 3.0 + fi * 2.3, vec2(0.34, 0.3) * (1.4 - depth * 0.8), time, 0.085, fi * 13.0, spin, local);
            float c = cos(spin), s = sin(spin), flip = 0.35 + 0.65 * abs(sin(time * 1.4 + hit.y * 30.0));
            vec2 q = vec2(c * local.x + s * local.y, (-s * local.x + c * local.y) / (flip * 0.62));
            float soft = mix(0.55, 0.12, depth);
            float shape = hit.x * (1.0 - smoothstep(1.0 - soft, 1.0 + soft * 0.4, length(q)));
            vec3 tone = scene == 1 ? mix(vec3(1.0, 0.72, 0.84), vec3(1.0, 0.92, 0.96), hit.y) : mix(vec3(0.86, 0.3, 0.1), vec3(0.98, 0.72, 0.22), hit.y);
            color = mix(color, tone * (0.55 + 0.55 * light + 0.25 * flip), shape * mix(0.85, 0.5, depth));
        } else if (scene == 2 || scene == 7) { // Pollen im Gegenlicht
            vec2 hit = flake(p, 4.0 + fi * 2.6, vec2(0.05, -0.06), time, 0.05, fi * 17.0, spin, local);
            float shine = hit.x * exp(-dot(local, local) * 1.6) * (0.35 + 0.65 * pow(0.5 + 0.5 * sin(time * 1.3 + hit.y * 50.0), 2.0));
            color += vec3(1.0, 0.86, 0.6) * shine * (scene == 7 ? 0.22 : 0.4);
        } else { // Schnee in sechs Tiefen, vorn groß und unscharf
            vec2 hit = flake(p, 3.5 + fi * 4.2, vec2(0.1, 0.42) * (1.3 - depth * 0.6), time, 0.05, fi * 23.0, spin, local);
            float snow = hit.x * exp(-dot(local, local) * mix(1.3, 2.2, depth)) * step(0.35, hit.y);
            color += vec3(0.92, 0.96, 1.0) * snow * mix(0.5, 0.75, depth) * (scene == 5 ? 0.5 : 0.85);
        }
    }

    // Ruhe für die Schrift: links hinter den Knöpfen dunkler, zum Rand hin wie im Kino
    vec2 v = uv - 0.5;
    color *= 1.0 - 0.45 * smoothstep(0.55, 0.0, uv.x);
    color *= 1.0 - 0.95 * smoothstep(0.08, 0.5, dot(v, v));
    color += (hash(gl_FragCoord.xy + fract(time)) - 0.5) / 255.0;
    fragColor = vec4(color * smoothstep(0.0, 1.0, fresh), 1.0);
}
