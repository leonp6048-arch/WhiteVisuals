#version 330

#moj_import <whitevisuals:exact.glsl>

// Seidenwasser: malt ruhende Wasserflächen neu. Erkannt werden sie an ihrer Höhe (8/9 Block) und daran, dass sie waagrecht liegen.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;

in vec2 texCoord;

out vec4 fragColor;

mat4 back;

vec3 at(vec2 uv) {
    vec4 p = back * vec4(vec3(uv, texture(InDepthSampler, uv).r) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// Weg zum Nachbarn auf derselben Fläche: von beiden Seiten der nähere
vec3 along(vec3 p, vec2 by) {
    vec3 a = at(texCoord + by) - p, b = p - at(texCoord - by);
    return dot(a, a) < dot(b, b) ? a : b;
}

float ridge(vec2 p) { return 1.0 - abs(2.0 * noise(p) - 1.0); }

// x = Höhe der Welle, y = helle Fäden, z = große Farbflecken
vec3 silk(vec2 q, float t, float blur) {
    vec2 a = q + 1.5 * vec2(noise(q * 0.7 + t * 0.06 + 3.0), noise(q * 0.7 + vec2(9.0, 4.0) - t * 0.05));
    a += 0.55 * vec2(noise(a * 1.9 - t * 0.09), noise(a * 1.9 + 5.0 + t * 0.08));
    float fine = 1.0 - smoothstep(0.06, 0.3, blur), finest = 1.0 - smoothstep(0.03, 0.14, blur);
    float r1 = ridge(a * vec2(1.0, 1.5) + t * 0.05), r2 = ridge(a * vec2(2.3, 3.1) - t * 0.07 + 11.0), r3 = ridge(a * vec2(5.2, 6.4) + t * 0.11 + 23.0);
    return vec3(r1 * 0.6 + r2 * 0.3 * fine + r3 * 0.1 * finest,
        pow(r1, 9.0) * 0.8 + pow(r2, 7.0) * 0.5 * mix(0.35, 1.0, fine) + pow(r3, 6.0) * 0.28 * finest,
        noise(a * 0.55 + 31.0));
}

void main() {
    vec4 base = texture(InSampler, texCoord);
    fragColor = base;
    float depth = texture(InDepthSampler, texCoord).r;
    if (depth >= 1.0) return;
    back = unview();
    vec3 p = at(texCoord), eye = three(16);
    if (p.y > -0.02 || abs(fract(p.y + eye.y - 0.8884 + 0.5) - 0.5) > 0.008) return;
    vec2 pixel = 1.0 / vec2(textureSize(InDepthSampler, 0));
    vec3 n = normalize(cross(along(p, vec2(pixel.x, 0.0)), along(p, vec2(0.0, pixel.y))));
    if (!(abs(n.y) > 0.85) || base.r > 0.3 && base.r > base.b * 1.25) return; // schräg oder Lava

    float t = num(19), size = num(20), strength = num(21), shine = num(22), glitter = num(23), far = num(24), dist = length(p);
    vec3 light = three(25), deep = three(28), dir = p / dist;
    vec2 w = p.xz + eye.xz, q = w * 0.11 / size;
    float blur = dist * pixel.y * 1.4 * 0.11 / size / max(-dir.y, 0.03);
    vec3 s = silk(q, t, blur);
    float e = 0.05 + blur;
    vec2 slope = (vec2(silk(q + vec2(e, 0.0), t, blur).x, silk(q + vec2(0.0, e), t, blur).x) - s.x) / e;
    vec3 up = normalize(vec3(-slope.x, 1.0 / (0.16 * strength + 1e-3) * (1.0 + blur * 6.0), -slope.y));

    vec3 color = mix(deep * 0.75, mix(deep, light, 0.6), smoothstep(0.25, 0.8, s.z));
    color *= 0.5 + 0.65 * smoothstep(0.15, 0.95, s.x);
    color += mix(light, vec3(1.0), 0.45) * s.y * 0.6 * strength;

    // Spiegelung: der Himmel an der gespiegelten Stelle im Bild, sonst heller Horizont
    vec3 r = reflect(dir, up);
    r.y = abs(r.y);
    vec4 clip = inverse(back) * vec4(r, 0.0);
    vec2 to = clip.xy / clip.w * 0.5 + 0.5;
    vec3 sky = mix(light, vec3(1.0), 0.55);
    if (clip.w > 0.0) {
        vec2 edge = smoothstep(vec2(0.0), vec2(0.12), to) * smoothstep(vec2(0.0), vec2(0.12), 1.0 - to);
        if (texture(InDepthSampler, clamp(to, 0.0, 1.0)).r >= 1.0) sky = mix(sky, texture(InSampler, clamp(to, 0.0, 1.0)).rgb, edge.x * edge.y);
    }
    float mirror = 0.04 + 0.8 * pow(1.0 - clamp(dot(-dir, up), 0.0, 1.0), 5.0);
    color = mix(color, sky, clamp(mirror * shine, 0.0, 0.85));

    // Glitzern: einzelne Lichtpunkte, die kurz aufblitzen
    vec2 cell = w * 2.2, id = floor(cell);
    float h = hash(id), spark = smoothstep(0.13, 0.0, length(fract(cell) - 0.25 - 0.5 * vec2(hash(id + 7.0), hash(id + 19.0))));
    color += vec3(spark * pow(max(0.0, sin(t * (1.0 + h) + h * 60.0)), 14.0) * step(0.86, h) * glitter * smoothstep(26.0, 6.0, dist));
    fragColor = vec4(mix(base.rgb, color, 0.95 * (1.0 - smoothstep(far * 0.7, far, dist))), base.a);
}
