#version 330

// Bildlook über der Welt: nur Farbe, Licht und Kantenglättung, keine zusätzliche Sicht.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

// Kantenglättung (FXAA, vereinfachte PC-Fassung): glättet Treppen an Kontrastkanten entlang der Kante
vec3 fxaa(vec2 uv, vec2 px) {
    vec3 nw = texture(InSampler, uv + vec2(-1.0, -1.0) * px).rgb;
    vec3 ne = texture(InSampler, uv + vec2(1.0, -1.0) * px).rgb;
    vec3 sw = texture(InSampler, uv + vec2(-1.0, 1.0) * px).rgb;
    vec3 se = texture(InSampler, uv + vec2(1.0, 1.0) * px).rgb;
    vec3 m = texture(InSampler, uv).rgb;
    float lnw = luma(nw), lne = luma(ne), lsw = luma(sw), lse = luma(se), lm = luma(m);
    float lmin = min(lm, min(min(lnw, lne), min(lsw, lse)));
    float lmax = max(lm, max(max(lnw, lne), max(lsw, lse)));
    if (lmax - lmin < max(0.0312, lmax * 0.125)) return m; // keine Kante
    vec2 dir = vec2(-((lnw + lne) - (lsw + lse)), (lnw + lsw) - (lne + lse));
    float reduce = max((lnw + lne + lsw + lse) * 0.03125, 1.0 / 128.0);
    dir = clamp(dir / (min(abs(dir.x), abs(dir.y)) + reduce), vec2(-8.0), vec2(8.0)) * px;
    vec3 a = 0.5 * (texture(InSampler, uv + dir * (1.0 / 3.0 - 0.5)).rgb + texture(InSampler, uv + dir * (2.0 / 3.0 - 0.5)).rgb);
    vec3 b = a * 0.5 + 0.25 * (texture(InSampler, uv - dir * 0.5).rgb + texture(InSampler, uv + dir * 0.5).rgb);
    float lb = luma(b);
    return (lb < lmin || lb > lmax) ? a : b;
}

// Weiches Leuchten in zwei Größen: nah und kräftig, weit und zart
vec3 bloom(vec2 size, float threshold) {
    vec3 glow = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 64; i++) {
        float t = (float(i) + 0.5) / 64.0;
        float wide = i % 2 == 0 ? 0.03 : 0.085;
        float radius = sqrt(t) * size.y * wide;
        float angle = float(i) * 2.39996;
        vec3 s = texture(InSampler, texCoord + vec2(cos(angle), sin(angle)) * radius / size).rgb;
        float weight = (1.0 - t * 0.75) * (i % 2 == 0 ? 1.0 : 0.6);
        glow += s * smoothstep(threshold, 1.0, luma(s)) * weight;
        total += weight;
    }
    return glow / total;
}

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 setup = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    vec3 clock = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
    int mode = int(setup.r * 255.0 + 0.5);
    float strength = setup.g;
    bool antialias = setup.b > 0.5;
    float time = (clock.r * 255.0 * 256.0 + clock.g * 255.0) / 65535.0 * 60.0;

    vec2 size = vec2(textureSize(InSampler, 0));
    vec3 start = antialias ? fxaa(texCoord, 1.0 / size) : base.rgb;
    vec3 color = start;
    vec2 centred = texCoord - 0.5;

    if (mode == 0) { // Leuchten
        color = start + bloom(size, 0.55) * strength * 1.8;
    } else if (mode == 4) { // Glas: weiches Leuchten, feine Lichtbrechung an hellen Kanten, kühler Glanz
        vec2 px = 1.0 / size;
        float gx = luma(texture(InSampler, texCoord + vec2(px.x, 0.0)).rgb) - luma(texture(InSampler, texCoord - vec2(px.x, 0.0)).rgb);
        float gy = luma(texture(InSampler, texCoord + vec2(0.0, px.y)).rgb) - luma(texture(InSampler, texCoord - vec2(0.0, px.y)).rgb);
        vec2 bend = vec2(gx, gy) * 6.0 * px * strength;
        // Farbsäume wie bei Glas: Rot und Blau leicht gegeneinander verschoben
        vec3 refracted = vec3(texture(InSampler, texCoord + bend * 1.6).r, start.g, texture(InSampler, texCoord - bend * 1.6).b);
        vec3 glow = bloom(size, 0.7);
        vec3 look = refracted + glow * 0.55 + vec3(0.015, 0.02, 0.035) * (1.0 - dot(centred, centred) * 2.0);
        look = look / (1.0 + max(vec3(0.0), look - 0.85) * 1.5); // helle Stellen weich abfangen statt überstrahlen
        look = mix(vec3(luma(look)), look, 1.08);
        color = mix(start, look, strength);
    } else if (mode == 1) { // Kino: Kontrast, gedämpfte Farben, dunkle Ecken, feines Korn
        vec3 curve = color * color * (3.0 - 2.0 * color);
        vec3 look = mix(vec3(luma(curve)), curve, 0.78);
        look *= 1.0 - dot(centred, centred) * 0.9;
        look += (fract(sin(dot(texCoord * size + time * 61.0, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.045;
        color = mix(start, look, strength);
    } else if (mode == 2) { // Schwarz-Weiß
        float grey = luma(color);
        grey = grey * grey * (3.0 - 2.0 * grey) * 0.55 + grey * 0.45;
        color = mix(start, vec3(grey) * (1.0 - dot(centred, centred) * 0.45), strength);
    } else { // Kräftig
        vec3 look = mix(vec3(luma(color)), color, 1.45);
        look = (look - 0.5) * 1.08 + 0.5;
        color = mix(start, look, strength);
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), base.a);
}
