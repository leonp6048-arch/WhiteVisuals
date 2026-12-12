#version 330

// Treffer als Bildschirm-Effekt an der Stelle des Ziels: zersplittertes Glas, flüssiges Glas oder Linse mit Druckwelle.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float decode(vec3 v) {
    return (v.r * 255.0 * 256.0 + v.g * 255.0) / 65535.0;
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    vec2 centre = vec2(decode(texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb), decode(texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb));
    vec3 setup = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb; // Fortschritt, Radius, Wellenstärke
    vec3 tint = texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb;
    vec3 setup2 = texelFetch(ParamsSampler, ivec2(4, 0), 0).rgb; // Stil (0 Glas, 1 flüssig, 2 Linse), Leuchten, Seitenverhältnis/4
    float k = setup.r, radius = setup.g * 0.5, strength = setup.b;
    int style = int(setup2.r * 255.0 + 0.5);
    vec2 aspect = vec2(setup2.b * 4.0, 1.0);
    vec2 d = (texCoord - centre) * aspect;
    float r = length(d), fade = 1.0 - k;
    vec2 uv = texCoord;
    float light = 0.0, rim = 0.0;
    vec2 chroma = vec2(0.0);
    float rimStrength = texelFetch(ParamsSampler, ivec2(5, 0), 0).r; // Stärke des farbigen Rands
    if (style == 0) { // zersplittertes Glas: Scherben mit leichtem Versatz und hellen Bruchkanten
        float inside = 1.0 - smoothstep(radius * 0.8, radius, r);
        float angle = atan(d.y, d.x);
        float shard = floor(angle * 3.0 + hash(vec2(floor(r * 18.0), 1.0)) * 2.0);
        vec2 shift = vec2(hash(vec2(shard, 2.0)) - 0.5, hash(vec2(shard, 3.0)) - 0.5) * 0.02 * strength * inside * fade;
        uv += shift;
        float crack = 1.0 - smoothstep(0.0, 0.02, abs(fract(angle * 3.0 / 6.2831853 * 6.2831853 + 0.5) - 0.5));
        light = (crack * 0.6 + smoothstep(0.02, 0.0, abs(r - radius * (0.3 + 0.7 * k)))) * inside * fade;
    } else if (style == 1) { // flüssig: Wellenpaket wie ein Tropfen im Wasser, bricht das Licht, farbiger Rand an der Front
        float front = k * radius * 1.35, x = r - front;
        float env = smoothstep(radius * 1.4, radius * 0.15, r) * fade;
        float wave = sin(x * 90.0) * exp(-abs(x) * 28.0) * env;
        vec2 off = normalize(d + 1e-5) / aspect * wave * 0.012 * strength;
        uv += off;
        chroma = off * 0.6; // Rot und Blau etwas auseinander: wirkt wie echte Brechung
        light = max(0.0, wave) * 0.25;
        rim = (exp(-x * x * 1100.0) + 0.3 * exp(-x * x * 140.0)) * fade * smoothstep(0.0, 0.08, front);
    } else { // Linse: Vergrößerung in der Mitte, Druckwellen-Ring
        float lens = smoothstep(radius, 0.0, r) * fade;
        uv = centre + (texCoord - centre) * (1.0 - lens * 0.25 * strength);
        float ring = smoothstep(0.03, 0.0, abs(r - k * radius * 1.3)) * fade;
        uv += normalize(d + 1e-5) / aspect * ring * 0.01 * strength;
        light = ring * 0.8;
    }
    vec3 color = vec3(texture(InSampler, uv + chroma).r, texture(InSampler, uv).g, texture(InSampler, uv - chroma).b);
    color += tint * light * setup2.g * 1.5 + tint * rim * rimStrength * 1.3;
    fragColor = vec4(color, 1.0);
}
