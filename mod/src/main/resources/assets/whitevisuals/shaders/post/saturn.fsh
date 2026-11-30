#version 330
// Erzeugt aus mod/tools/saturn.glsl
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
in vec2 texCoord;
out vec4 fragColor;

vec2 uRes;
float uTime;
vec3 uPlanet;
vec2 uPointer;

// Planet aus Lichtlinien mit Ringen und Sternenhimmel, nach dem Saturn der Website (js/saturn.js).
// Der Rahmen stellt uRes, uTime, uPlanet (Mitte x, Mitte y, Radius in Pixeln, y nach unten) und uPointer bereit.

const float TAU = 6.2831853;
const float ROLL = -0.3;  // Neigung im Bild
const float FLAT = 0.3;   // Höhe/Breite der Ring-Ellipse

float hash(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
float hash2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

// Lichtstreifen auf einem Bogen: weicher Anfang, auslaufendes Ende
float streak(float angle, float from, float len) {
    float u = mod(angle - from, TAU) / len;
    return u > 1.0 ? 0.0 : smoothstep(0.0, 0.2, u) * (1.0 - u * u * u);
}

// Deckung einer Linie der Breite width im Abstand dist (beides in Pixeln)
float stroke(float dist, float width) {
    return clamp(width * 0.5 + 0.5 - abs(dist), 0.0, min(width, 1.0));
}

float stars(vec2 frag, float cell, float depth) {
    vec2 p = frag + vec2(uTime * depth * 3.0, 0.0) + uPointer * depth * 22.0;
    vec2 id = floor(p / cell);
    float h = hash2(id + depth * 31.0);
    if (h > 0.5) return 0.0;
    vec2 pos = (id + 0.15 + 0.7 * vec2(hash2(id + 1.7), hash2(id + 4.3))) * cell;
    float big = step(h, 0.025);
    float size = (0.5 + hash2(id + 9.1) * 0.7 + big * 1.4) * uRes.y / 720.0;
    float d = length(p - pos);
    float twinkle = 0.6 + 0.4 * sin(uTime * (0.6 + h * 3.0) + h * 90.0);
    // Der Schein läuft vor dem Zellenrand aus, sonst entstehen Kästchen
    float light = clamp(size + 0.5 - d, 0.0, 1.0) + big * 0.3 * exp(-d / (size * 2.6)) * clamp(1.0 - d / (cell * 0.15), 0.0, 1.0);
    return light * twinkle * (0.35 + depth * 0.65);
}

vec3 saturn(vec2 frag) {
    float R = uPlanet.z;
    float unit = R / 150.0;
    vec2 centre = uPlanet.xy + uPointer * vec2(0.11, 0.07) * R + vec2(0.0, sin(uTime * 0.45) * R * 0.035);
    float roll = ROLL + sin(uTime * 0.17) * 0.025;
    vec2 rel = frag - centre;
    // Ins Koordinatensystem des gekippten Planeten drehen
    vec2 q = vec2(rel.x * cos(roll) + rel.y * sin(roll), -rel.x * sin(roll) + rel.y * cos(roll));
    float dist = length(q);

    // Himmel
    vec3 color = vec3(0.045, 0.045, 0.055) * exp(-length(rel) / (uRes.y * 0.45));
    color += vec3(stars(frag, uRes.y / 11.0, 1.0) + stars(frag, uRes.y / 19.0, 0.55) * 0.8 + stars(frag, uRes.y / 33.0, 0.25) * 0.6);

    // Ringe
    float rings = 0.0, glow = 0.0;
    float e = length(vec2(q.x, q.y / FLAT));
    if (e > R * 1.25 && e < R * 2.5) {
        float grad = length(vec2(q.x, q.y / (FLAT * FLAT))) / e;
        float angle = atan(q.y / FLAT, q.x);
        for (int i = 0; i < 42; i++) {
            float n = float(i);
            float r = 1.46 + n * 0.018 + hash(n) * 0.007;
            if ((r > 1.8 && r < 1.86) || (r > 2.07 && r < 2.1)) continue; // Teilungen
            float d = (e - r * R) / grad;
            float wide = hash(n + 11.0);
            float width = (0.5 + wide * wide * 2.6) * unit;
            if (abs(d) > R * 0.12) continue;
            float speed = 0.48 / pow(r, 1.5) * (0.85 + hash(n + 23.0) * 0.3); // innen schneller
            float light = 0.1 + hash(n + 37.0) * 0.35;
            light += (0.45 + hash(n + 41.0) * 0.55) * streak(angle, hash(n + 53.0) * TAU + uTime * speed, 0.7 + hash(n + 61.0) * 2.4);
            light += (0.4 + hash(n + 71.0) * 0.5) * streak(angle, hash(n + 83.0) * TAU + uTime * speed, 0.5 + hash(n + 97.0) * 1.8);
            rings += (1.0 - rings) * stroke(d, width) * clamp(light, 0.0, 1.0);
            glow += light * exp(-abs(d) / (R * 0.022)) * 0.011;
        }
    }

    float inside = clamp(R + 0.5 - dist, 0.0, 1.0);
    bool front = q.y > 0.0;
    if (!front) color = mix(color, vec3(1.0), rings * 0.62) + glow * 0.6;

    // Planet: schwarze Kugel mit Lichtbändern entlang der Breitengrade
    if (inside > 0.0) {
        float bands = 0.0;
        for (int i = 0; i < 46; i++) {
            float n = float(i);
            float lat = -0.06 + n / 46.0 * 0.62 + (hash(n + 101.0) - 0.5) * 0.02;
            float rx = R * cos(lat) * 1.003;
            vec2 p = vec2(q.x, (q.y + R * sin(lat) * 0.96) / FLAT);
            if (p.y < 0.0) continue; // nur die vordere Hälfte
            float len = length(p);
            float d = (len - rx) / (length(vec2(p.x, p.y / FLAT)) / max(len, 0.001));
            float width = (0.5 + hash(n + 113.0) * 2.2) * unit;
            if (abs(d) > width + 1.0) continue;
            float a = 0.18 + hash(n + 127.0) * 0.7;
            float speed = 0.15 + hash(n + 131.0) * 0.42;
            float light = a * 0.28 + a * streak(atan(p.y, p.x), hash(n + 139.0) * TAU + uTime * speed, 1.4 + hash(n + 149.0) * 3.4);
            bands += (1.0 - bands) * stroke(d, width) * clamp(light, 0.0, 1.0);
        }
        // Heller Rand oben
        float top = smoothstep(0.0, 0.55, -q.y / R - 0.05);
        bands += (1.0 - bands) * stroke(dist - (R - 1.2 * unit), 1.6 * unit) * top * 0.75;
        bands += exp(-(R - dist) / (R * 0.07)) * top * 0.12;
        color = mix(color, vec3(bands), inside);
    }

    if (front) color = mix(color, vec3(1.0), rings) + glow;

    color += (hash2(frag) - 0.5) / 255.0; // gegen Farbstufen im dunklen Verlauf
    return clamp(color, 0.0, 1.0);
}

float read16(int index) {
    vec3 c = texelFetch(ParamsSampler, ivec2(index, 0), 0).rgb;
    return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0;
}

void main() {
    uRes = vec2(textureSize(InSampler, 0));
    uTime = read16(0) * 600.0;
    uPlanet = vec3(read16(1) * uRes.x, read16(2) * uRes.y, read16(3) * uRes.y);
    uPointer = vec2(read16(4) - 0.5, read16(5) - 0.5);
    fragColor = vec4(saturn(vec2(texCoord.x, 1.0 - texCoord.y) * uRes), 1.0);
}
