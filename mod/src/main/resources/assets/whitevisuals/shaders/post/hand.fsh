#version 330

// Läuft direkt nach der Ego-Hand: Pixel mit Tiefe < 1 gehören zu Hand oder Gegenstand.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D NearSampler; // grobe Maske aus hand_mask/hand_spread
uniform sampler2D BehindSampler; // Welt ohne Hand (nur ohne Shaderpack, siehe BehindHand)

in vec2 texCoord;

out vec4 fragColor;

float limit = 0.99999; // ohne Iris: nur die Hand hat Tiefe; mit Iris liegt sie in einem eigenen, flachen Bereich

float hand(vec2 uv) {
    return texture(InDepthSampler, uv).r < limit ? 1.0 : 0.0;
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = fract(sin(dot(i, vec2(127.1, 311.7))) * 43758.5453);
    float b = fract(sin(dot(i + vec2(1.0, 0.0), vec2(127.1, 311.7))) * 43758.5453);
    float c = fract(sin(dot(i + vec2(0.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    float d = fract(sin(dot(i + vec2(1.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    vec4 base = texture(InSampler, texCoord);
    if (texelFetch(ParamsSampler, ivec2(4, 0), 0).r > 0.5) limit = 0.62; // gemessen: Iris-Hand 0,5…0,6, Gelände ab 0,95
    vec3 first = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    vec3 second = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
    vec3 setup = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb;
    vec3 clock = texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb;
    int mode = int(setup.r * 255.0 + 0.5);
    float fill = setup.g;
    float glow = setup.b;
    float time = (clock.r * 255.0 * 256.0 + clock.g * 255.0) / 65535.0 * 60.0;
    float width = clock.b * 10.0;

    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 px = 1.0 / size;
    float radius = width * size.y / 720.0; // gleiche Breite bei jeder Auflösung
    float inside = hand(texCoord);

    // Außerhalb der Hand und außer Reichweite von Rand, Leuchten und Flammen bleibt das Bild, wie es ist
    vec2 near = texture(NearSampler, texCoord).rg;
    if (inside < 0.5 && (mode == 3 || mode == 7 ? near.g : near.r) < 0.5) {
        fragColor = base;
        return;
    }

    // Abstand zum Rand: Ringe mit wachsendem Radius abtasten
    float edge = 0.0, halo = 0.0;
    for (int ring = 1; ring <= 6 && (inside > 0.5 || near.r > 0.5); ring++) {
        float r = radius * (float(ring) <= 2.0 ? float(ring) * 0.5 : float(ring) * 1.6 - 2.2);
        float found = 0.0;
        for (int step = 0; step < 16; step++) {
            float a = 6.2831853 * float(step) / 16.0;
            if (hand(texCoord + vec2(cos(a), sin(a)) * r * px) != inside) found = 1.0;
        }
        if (ring <= 2) edge = max(edge, found);
        halo = max(halo, found * (1.0 - float(ring - 1) / 6.0));
    }

    // Farbverlauf wandert langsam über die Hand
    float wave = 0.5 + 0.5 * sin(texCoord.y * 9.0 + texCoord.x * 5.0 - time * 6.2831853 * 0.25);
    vec3 tint = mix(first, second, wave);
    vec3 color = base.rgb;

    if (inside > 0.5) {
        if (mode == 0) { // Glas: eingefärbt, glänzend, mit Lichtstreifen
            float light = dot(base.rgb, vec3(0.299, 0.587, 0.114));
            vec3 glass = tint * (0.35 + light * 0.95) + vec3(pow(light, 3.0) * 0.35);
            float band = pow(max(0.0, sin((texCoord.x + texCoord.y) * 14.0 - time * 6.2831853 * 0.4)), 18.0);
            if (limit > 0.9) {
                // Durchsichtig: die Welt dahinter, leicht gebrochen an den Kanten der Hand, getönt; die Hand bleibt als Hauch sichtbar
                vec2 bend = vec2(dFdx(light), dFdy(light)) * 18.0 + (vec2(halo) - 0.5) * 0.004;
                vec3 behind = texture(BehindSampler, clamp(texCoord + bend * px * 40.0, vec2(0.0), vec2(1.0))).rgb;
                vec3 see = behind * mix(vec3(1.0), tint, 0.3) * 1.05 + base.rgb * 0.22 + vec3(pow(light, 3.0) * 0.25);
                glass = mix(glass, see, 0.8);
            }
            color = mix(base.rgb, glass + band * 0.35, fill);
            color += tint * halo * glow * 0.55;
        } else if (mode == 1) { // Fluss: bewegte Farbschlieren
            vec2 p = texCoord * vec2(size.x / size.y, 1.0) * 6.0;
            float n = noise(p + vec2(time * 0.9, -time * 0.6));
            n = noise(p * 1.7 + n * 3.0 - vec2(time * 0.4, time * 0.8));
            vec3 flow = mix(first, second, smoothstep(0.25, 0.75, n)) + vec3(pow(n, 6.0) * 0.8);
            color = mix(base.rgb, flow, fill);
            color += tint * halo * glow * 0.4;
        } else if (mode == 4 || mode == 5) { // Weltraum (Sterne auf Schwarzblau) oder Nebel (wabernde Wolken in zwei Farben)
            vec2 p = texCoord * vec2(size.x / size.y, 1.0) * 5.0;
            vec3 look;
            if (mode == 4) {
                vec2 cell = floor(p * 6.0 + vec2(time * 0.3, 0.0));
                float star = step(0.93, fract(sin(dot(cell, vec2(12.9898, 78.233))) * 43758.5453));
                float twinkle = 0.5 + 0.5 * sin(time * 3.0 + cell.x * 7.0);
                look = mix(vec3(0.02, 0.02, 0.06), first * 0.25, 0.5) + vec3(star * twinkle);
            } else {
                float n = noise(p + vec2(time * 0.25, time * 0.1));
                n = 0.6 * n + 0.4 * noise(p * 2.3 - vec2(time * 0.2, 0.0) + n * 2.0);
                look = mix(first, second, smoothstep(0.2, 0.8, n)) * (0.55 + 0.6 * n);
            }
            float light = dot(base.rgb, vec3(0.299, 0.587, 0.114));
            color = mix(base.rgb, look * (0.7 + light * 0.6), fill);
            color += tint * halo * glow * 0.5;
        } else if (mode == 6) { // Verlauf: sanfter Farbverlauf über die Hand
            float light = dot(base.rgb, vec3(0.299, 0.587, 0.114));
            color = mix(base.rgb, mix(first, second, texCoord.y) * (0.5 + light * 0.8), fill);
            color += tint * halo * glow * 0.4;
        } else { // Umriss: Hand bleibt, nur ein Hauch Farbe
            color = mix(base.rgb, tint, fill * 0.25);
        }
        if (mode == 7) color = base.rgb + tint * halo * glow * 0.12; // Rauch: der Gegenstand bleibt, wie er ist
        else color = mix(color, mix(tint, vec3(1.0), 0.55), edge);
    } else if (mode == 3) {
        // Aura / Feuer: Licht steigt von der Hand auf, wellt sich und neigt sich gegen die Bewegung
        vec3 extra = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;
        vec2 lean = (extra.rg - 0.5) * 2.0;
        bool flame = extra.b > 0.5;
        float reach = (flame ? 0.3 : 0.22) * (1.0 - clamp(lean.y, 0.0, 1.0) * 0.35);
        float rising = 0.0;
        if (flame) {
            // Jeder Bildpunkt tastet nach unten zur Hand, mit leichtem Zittern je Pixel (keine Stufen),
            // drei Proben nebeneinander (weicher Rand) und Rauschen, das die Flammen seitlich verbiegt
            float dither = fract(sin(dot(texCoord * vec2(textureSize(InSampler, 0)), vec2(12.9898, 78.233))) * 43758.5453);
            for (int i = 1; i <= 12; i++) {
                float k = (float(i) - dither) / 12.0;
                float bend = (noise(vec2(texCoord.y * 9.0 - time * 3.4, float(i) * 1.7)) - 0.5) * 0.09 * k;
                vec2 at = texCoord - vec2(bend - lean.x * 0.14 * k, k * reach);
                float spread = 0.012 * k + 0.002;
                rising += (hand(at) + hand(at + vec2(spread, 0.0)) + hand(at - vec2(spread, 0.0))) / 3.0 * (1.0 - k);
            }
            rising = smoothstep(0.0, 1.0, rising / 3.4);
        } else {
            for (int i = 1; i <= 16; i++) {
                float k = float(i) / 16.0;
                float sway = sin(texCoord.y * 18.0 - time * 3.0 + float(i) * 0.7) * 0.012 * k;
                rising += hand(texCoord - vec2(sway - lean.x * 0.14 * k, k * reach)) * (1.0 - k);
            }
            rising /= 4.5;
        }
        float smoke = noise(texCoord * vec2(9.0, 4.0) - vec2(0.0, time * 1.4));
        smoke = 0.45 + 0.55 * smoke;
        vec3 light = tint;
        if (flame) {
            // Flammenzungen: zwei Rauschschichten, schnell nach oben; heller Kern nahe der Hand
            float a = noise(texCoord * vec2(10.0, 3.0) + vec2(lean.x * time * 0.3, -time * 3.2));
            float b = noise(texCoord * vec2(24.0, 6.0) + vec2(0.0, -time * 5.5));
            smoke = smoothstep(0.25, 0.85, a * 0.65 + b * 0.55);
            light = mix(first, second, clamp(rising * 1.3 - 0.55, 0.0, 1.0) * 0.8); // Kern in der zweiten Farbe
        }
        vec3 add = light * clamp(rising, 0.0, 1.0) * smoke * glow * (flame ? 1.6 : 1.6) + tint * pow(halo, 1.4) * glow * (flame ? 0.6 : 0.9);
        // Weich zusammenführen statt addieren: helle Stellen laufen in die Flammenfarbe, nie in reines Weiß
        color = flame ? 1.0 - (1.0 - base.rgb) * (1.0 - min(add, vec3(0.85))) : base.rgb + add;
        color = mix(color, mix(tint, vec3(1.0), 0.35), edge * 0.5);
    } else if (mode == 7) {
        // Rauch: heller Lichtsaum direkt am Umriss, darüber ziehen dichte, weiße Schwaden nach oben weg
        vec3 extra = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;
        vec2 lean = (extra.rg - 0.5) * 2.0;
        float aspect = size.x / size.y, rising = 0.0, weight = 0.0;
        float dither = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
        for (int i = 1; i <= 14; i++) {
            float k = (float(i) - dither) / 14.0;
            float bend = (noise(vec2(texCoord.x * 7.0 * aspect + k * 2.0, texCoord.y * 7.0 - time * 1.1)) - 0.5) * 0.11 * k;
            vec2 at = texCoord - vec2(bend - lean.x * 0.12 * k, k * 0.2);
            float spread = (0.004 + 0.022 * k) / aspect;
            rising += (hand(at) + hand(at + vec2(spread, 0.0)) + hand(at - vec2(spread, 0.0))) / 3.0 * (1.0 - 0.7 * k);
            weight += 1.0 - 0.7 * k;
        }
        rising = clamp(rising / weight * 2.4, 0.0, 1.0);
        vec2 p = texCoord * vec2(aspect, 1.0);
        float n = noise(p * 7.0 + vec2(0.0, -time * 0.9));
        n = 0.6 * noise(p * 11.0 + vec2(n * 2.2, -time * 1.5 + n)) + 0.4 * n;
        float smoke = smoothstep(0.3, 1.0, rising * 0.62 + n * 0.95 - 0.28) * smoothstep(0.0, 0.5, rising);
        float rim = pow(halo, 1.25);
        float dens = clamp(1.0 - (1.0 - smoke * 0.85) * (1.0 - rim * 0.9), 0.0, 1.0) * (0.3 + glow * 0.7);
        vec3 light = mix(mix(first, second, n * 0.5), vec3(1.0), smoothstep(0.3, 0.95, dens) * 0.8);
        color = mix(base.rgb, light, dens);
        color += first * rim * glow * 0.25;
    } else {
        // Leuchten außerhalb
        color = base.rgb + tint * pow(halo, 1.6) * glow * 0.85;
        color = mix(color, mix(tint, vec3(1.0), 0.35), edge * (mode == 2 ? 1.0 : 0.8));
    }

    fragColor = vec4(color, base.a);
}
