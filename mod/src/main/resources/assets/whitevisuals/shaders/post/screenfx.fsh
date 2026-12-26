#version 330

#moj_import <whitevisuals:exact.glsl>

// Bild-Effekte über dem ganzen Bild: nasse Scheibe, Röhrenfernseher, leuchtende Kanten, Tempolinien, Herzschlag, Vignette, Kinobalken
uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

int flags;
bool has(int bit) { return (flags & bit) != 0; }

// Tropfen auf der Scheibe: Versatz des Bildes dahinter (xy) und Deckung (z)
vec3 drops(vec2 p, float t, float amount) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 2; i++) { // ruhende Tropfen, vergehen und kommen wieder
        float grid = 9.0 + 8.0 * float(i);
        vec2 g = p * grid + 31.0 * float(i), id = floor(g);
        float h = hash(id), life = fract(t * (0.05 + 0.05 * h) + h * 9.0);
        vec2 d = fract(g) - 0.3 - 0.4 * vec2(hash(id + 5.0), hash(id + 17.0));
        float radius = (0.07 + 0.13 * hash(id + 3.0)) * smoothstep(0.0, 0.08, life) * (1.0 - smoothstep(0.7, 1.0, life)), l = length(d);
        if (h < 0.55 * amount && l < radius) sum += vec3(-d / radius * pow(l / radius, 2.0) * 0.045, smoothstep(radius, radius * 0.75, l));
    }
    vec2 g = vec2(p.x * 11.0, p.y * 1.6), id; // laufende Tropfen mit Spur
    float column = floor(g.x), h = hash(vec2(column, 4.0));
    g.y += t * (0.12 + 0.25 * h) + h * 10.0;
    id = vec2(column, floor(g.y));
    float at = 0.3 + 0.4 * hash(id + 2.0) + 0.06 * sin(p.y * 26.0 + h * 20.0), head = 0.22;
    vec2 d = vec2(fract(g.x) - at, (fract(g.y) - head) * 11.0 / 1.6);
    if (hash(id) < 0.4 * amount) {
        float l = length(d), trail = smoothstep(0.07, 0.03, abs(d.x)) * step(0.0, d.y) * (1.0 - smoothstep(0.0, 4.6, d.y));
        if (l < 0.17) sum += vec3(-d / 0.17 * pow(l / 0.17, 2.0) * 0.05, smoothstep(0.17, 0.12, l));
        else sum += vec3(-d.x * 0.12 * trail, 0.0, trail * 0.4);
    }
    return sum;
}

float bright(vec2 uv) { return dot(texture(InSampler, uv).rgb, vec3(0.299, 0.587, 0.114)); }

void main() {
    flags = int(num(0) + 0.5);
    float t = num(1), strength = num(2), rush = num(3), beat = num(4);
    vec3 tint = three(5);
    vec2 size = vec2(textureSize(InSampler, 0)), uv = texCoord, mid = uv - 0.5;
    float aspect = size.x / size.y;

    if (has(16)) uv = 0.5 + mid * (1.0 - 0.022 * beat * strength); // Herzschlag zieht das Bild leicht heran
    bool outside = false;
    if (has(32)) { // gewölbte Röhre
        vec2 c = (uv - 0.5) * 2.0;
        uv = 0.5 + 0.5 * c * (1.0 + 0.055 * strength * dot(c.yx, c.yx) * 0.5);
        outside = any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)));
    }
    vec3 wet = vec3(0.0);
    if (has(64)) {
        wet = drops(vec2(uv.x * aspect, uv.y), t, strength);
        uv = clamp(uv + wet.xy, 0.0, 1.0);
    }
    vec3 color = texture(InSampler, uv).rgb;
    if (has(32)) {
        vec2 split = vec2(1.6 * strength / size.x, 0.0);
        color.r = texture(InSampler, uv + split).r;
        color.b = texture(InSampler, uv - split).b;
    }
    if (has(64)) color += wet.z * 0.07 + smoothstep(0.0, 0.05, wet.y) * wet.z * 0.25;
    if (has(4)) { // leuchtende Kanten
        vec2 e = 1.4 / size;
        float gx = bright(uv + vec2(e.x, 0.0)) - bright(uv - vec2(e.x, 0.0)), gy = bright(uv + vec2(0.0, e.y)) - bright(uv - vec2(0.0, e.y));
        color = color * (1.0 - 0.25 * strength) + tint * smoothstep(0.05, 0.35, length(vec2(gx, gy))) * 1.1 * strength;
    }
    float r = length(mid * vec2(aspect, 1.0)) / length(vec2(aspect, 1.0) * 0.5);
    if (has(8) && rush > 0.01) { // Linien vom Rand zur Mitte, je schneller desto mehr
        float a = atan(mid.y, mid.x * aspect) * 38.0, id = floor(a), h = hash(vec2(id, floor(t * 14.0)));
        float ray = step(1.0 - 0.34 * rush, h) * (1.0 - abs(fract(a) * 2.0 - 1.0)) * smoothstep(0.62 - 0.12 * rush + 0.2 * hash(vec2(id, 8.0)), 1.05, r);
        color = mix(color, vec3(1.0), clamp(ray * 0.75 * strength, 0.0, 1.0));
    }
    if (has(32)) { // Zeilen, Rauschen, Flimmern
        color *= 1.0 - 0.22 * strength * (0.5 + 0.5 * sin(uv.y * size.y * 2.1));
        color += (hash(floor(gl_FragCoord.xy * 0.5) + fract(t) * 311.0) - 0.5) * 0.09 * strength;
        color *= 1.0 - 0.05 * strength * smoothstep(0.08, 0.0, abs(fract(uv.y + t * 0.13) - 0.5));
        if (outside) color = vec3(0.0);
    }
    if (has(16)) color = mix(color, vec3(0.75, 0.02, 0.08), smoothstep(0.45, 1.1, r) * (0.15 + 0.6 * beat) * strength);
    if (has(1)) color *= 1.0 - smoothstep(0.42, 1.12, r) * 0.85 * strength;
    if (has(2)) color *= smoothstep(0.0, 1.5 / size.y, 0.5 - abs(mid.y) - 0.11 * strength); // Kinobalken
    fragColor = vec4(color, 1.0);
}
