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
    for (int ring = 1; ring <= 6 && (inside > 0.5 || (near.r > 0.5 && mode != 3)); ring++) {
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
        // Aura / Feuer: weicher Lichtsaum um die Hand, daraus steigen seidige Schwaden auf und laufen nach oben ins Nichts aus
        vec3 extra = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;
        vec2 lean = (extra.rg - 0.5) * 2.0;
        bool flame = extra.b > 0.5;
        float aspect = size.x / size.y, reach = (flame ? 0.3 : 0.22) * (1.0 - clamp(lean.y, 0.0, 1.0) * 0.3);
        vec2 q = texCoord * vec2(aspect, 1.0);
        float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))); // gleichmäßiges Muster, kein Rieseln

        // Saum: Anteil der Hand in einer Scheibe um den Bildpunkt, innen stärker gewichtet
        float rim = 0.0, total = 0.0, disc = 0.018 + 0.05 * clamp(width, 0.0, 1.0);
        for (int i = 0; i < 64; i++) {
            float r = sqrt((float(i) + 0.5) / 64.0), a = float(i) * 2.3999632, w = exp(-r * r * 3.5);
            rim += hand(texCoord + vec2(cos(a) / aspect, sin(a)) * r * disc) * w;
            total += w;
        }
        rim = clamp(rim / total * 2.0, 0.0, 1.0);

        // Schwaden: nach unten zur Hand tasten; langsame, große Wirbel verbiegen den Weg, oben stärker als unten
        float slow = noise(q * vec2(3.2, 2.2) + vec2(0.0, -time * 0.55)) - 0.5;
        float quick = noise(q * vec2(8.0, 4.5) + vec2(4.0, -time * 1.15) + slow * 2.0) - 0.5;
        float rising = 0.0, weight = 0.0;
        for (int i = 0; i < 28; i++) {
            float k = (float(i) + jitter) / 28.0, w = pow(1.0 - k, 1.5);
            float bend = (slow * 0.2 + quick * 0.07) * k * k + slow * 0.03 * k;
            vec2 at = texCoord - vec2(bend / aspect - lean.x * 0.12 * k, k * reach);
            float spread = (0.003 + 0.02 * k) / aspect;
            rising += (hand(at) * 2.0 + hand(at + vec2(spread, 0.0)) + hand(at - vec2(spread, 0.0))) * 0.25 * w;
            weight += w;
        }
        rising = clamp(rising / weight * 1.9, 0.0, 1.0);
        // Seidige Strähnen: Grate eines in die Höhe gezogenen Rauschens
        float strand = noise(vec2(q.x * 13.0 + (slow * 3.2 + quick * 1.4), q.y * 2.6 - time * 0.95));
        strand = pow(1.0 - abs(strand * 2.0 - 1.0), 2.2);
        float body = noise(vec2(q.x * 5.0 + slow * 2.0, q.y * 3.0 - time * 0.8));
        // oben lösen sich die Schwaden in Spitzen auf: je weiter weg, desto mehr Strähne gehört zum Durchkommen
        float veil = smoothstep(0.55 * (1.0 - strand * 0.75 - body * 0.35), 1.15, rising) * (0.22 + 0.3 * body + 0.65 * strand);

        // Farbe: am Gegenstand fast weiß, dann die zweite Farbe, oben die erste
        vec3 light = mix(first, second, smoothstep(0.5, 1.1, rising) * 0.8);
        light = mix(light, vec3(1.0), 0.6 * smoothstep(0.55, 1.0, rim));
        float dens = 1.0 - (1.0 - clamp(veil * (flame ? 1.1 : 0.8), 0.0, 1.0)) * (1.0 - pow(rim, 2.6) * 0.95);
        dens *= 0.25 + 0.75 * glow;
        color = 1.0 - (1.0 - clamp(base.rgb, 0.0, 1.0) * (1.0 - 0.3 * dens)) * (1.0 - light * dens * 0.85); // Licht legt sich darüber, der Hintergrund bleibt sichtbar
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
