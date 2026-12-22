#version 330

// Läuft direkt nach der Ego-Hand: Pixel mit Tiefe < 1 gehören zu Hand oder Gegenstand.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D NearSampler;   // grobe Maske aus hand_mask/hand_spread
uniform sampler2D SoftSampler;   // weichgezeichnete Hand aus hand_soft/soft_blur
uniform sampler2D BehindSampler; // Welt ohne Hand (nur ohne Shaderpack, siehe BehindHand)

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:reach.glsl>
#moj_import <whitevisuals:aura.glsl>

float limit = 0.99999; // ohne Iris: nur die Hand hat Tiefe; mit Iris liegt sie in einem eigenen, flachen Bereich

float hand(vec2 uv) {
    return texture(InDepthSampler, uv).r < limit ? 1.0 : 0.0;
}

#moj_import <whitevisuals:classic.glsl>

vec3 rainbow(float x) {
    return 0.5 + 0.5 * cos(6.2831853 * (x + vec3(0.0, 0.33, 0.67)));
}

/** Zellen mit Abstand zum nächsten Rand (x) und Zufallswert der Zelle (y) */
vec2 cells(vec2 p) {
    vec2 id = floor(p), f = fract(p);
    float first = 9.0, second = 9.0, tone = 0.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 o = vec2(float(x), float(y)), c = id + o;
        vec2 r = fract(sin(vec2(dot(c, vec2(127.1, 311.7)), dot(c, vec2(269.5, 183.3)))) * 43758.5453);
        float d = length(o + r - f);
        if (d < first) {
            second = first;
            first = d;
            tone = r.x;
        } else second = min(second, d);
    }
    return vec2(second - first, tone);
}

/** Runde, funkelnde Sterne */
float stars(vec2 p, float time) {
    vec2 id = floor(p), f = fract(p) - 0.5;
    vec2 r = fract(sin(vec2(dot(id, vec2(12.9898, 78.233)), dot(id, vec2(39.346, 11.135)))) * 43758.5453);
    float d = length(f - (r - 0.5) * 0.7);
    return step(0.62, r.y) * smoothstep(0.16, 0.0, d) * (0.55 + 0.45 * sin(time * (1.5 + r.x * 2.5) + r.y * 40.0));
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
    vec3 light3 = vec3(0.299, 0.587, 0.114);

    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 px = 1.0 / size;
    float radius = width * size.y / 720.0; // gleiche Breite bei jeder Auflösung
    float inside = hand(texCoord);

    vec2 near = texture(NearSampler, texCoord).rg;
    if (inside < 0.5 && (mode == 3 || mode == 7 ? near.g : near.r) < 0.01) {
        fragColor = base;
        return;
    }

    float soft = texture(SoftSampler, texCoord).a;
    float halo = inside > 0.5 ? 1.0 - smoothstep(0.5, 0.95, soft) : smoothstep(0.0, 0.5, soft);
    // Rand: Anteil der Hand in einer Scheibe. Zu beiden Seiten weich, dadurch verschwinden die Treppen der Kante
    float edge = 0.0;
    if (mode != 3 && mode != 7 && halo > 0.0) {
        float cover = 0.0;
        for (int i = 0; i < 32; i++) {
            float r = sqrt((float(i) + 0.5) / 32.0) * max(1.0, radius * 0.75), a = float(i) * 2.3999632;
            cover += hand(texCoord + vec2(cos(a), sin(a)) * r * px) / 32.0;
        }
        edge = inside > 0.5 ? 1.0 - smoothstep(0.55, 0.92, cover) : smoothstep(0.03, 0.34, cover);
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
            float n = auraNoise(p + vec2(time * 0.9, -time * 0.6));
            n = auraNoise(p * 1.7 + n * 3.0 - vec2(time * 0.4, time * 0.8));
            vec3 flow = mix(first, second, smoothstep(0.25, 0.75, n)) + vec3(pow(n, 6.0) * 0.8);
            color = mix(base.rgb, flow, fill);
            color += tint * halo * glow * 0.4;
        } else if (mode == 4 || mode == 5) { // Weltraum (Sterne auf Schwarzblau) oder Nebel (wabernde Wolken in zwei Farben)
            vec2 p = texCoord * vec2(size.x / size.y, 1.0) * 5.0;
            vec3 look;
            if (mode == 4) {
                float cloud = auraFbm(p * 0.9 + vec2(time * 0.05, 0.0));
                look = mix(vec3(0.015, 0.015, 0.05), mix(first, second, cloud) * 0.45, smoothstep(0.35, 0.8, cloud));
                look += vec3(stars(p * 5.0 + vec2(time * 0.12, 0.0), time) + stars(p * 9.0 + 3.7 + vec2(time * 0.2, 0.0), time) * 0.6);
            } else {
                float n = auraFbm(p * 0.8 + vec2(time * 0.22, time * 0.1));
                n = auraFbm(p * 1.3 - vec2(time * 0.12, 0.0) + n * 2.2);
                look = mix(first, second, smoothstep(0.3, 0.7, n)) * (0.4 + 0.9 * n);
            }
            float light = dot(base.rgb, light3);
            color = mix(base.rgb, look * (0.7 + light * 0.6), fill);
            color += tint * halo * glow * 0.5;
        } else if (mode == 6) { // Verlauf: sanfter Farbverlauf über die Hand
            float light = dot(base.rgb, light3);
            color = mix(base.rgb, mix(first, second, texCoord.y) * (0.5 + light * 0.8), fill);
            color += tint * halo * glow * 0.4;
        } else if (mode >= 8) {
            vec2 p = texCoord * vec2(size.x / size.y, 1.0);
            float light = dot(base.rgb, light3);
            vec3 look;
            if (mode == 8) { // Hologramm: feine Zeilen, wandernder Abtaststrahl, Rand leuchtet
                float lines = 0.72 + 0.28 * sin(texCoord.y * size.y * 1.05);
                float sweep = pow(max(0.0, 1.0 - abs(fract(texCoord.y * 1.4 - time * 0.22) - 0.5) * 9.0), 2.0);
                look = mix(first, second, light) * (0.35 + light * 0.9) * lines + second * sweep * 0.7;
            } else if (mode == 9) { // Nordlicht: senkrechte, weiche Vorhänge
                float curtain = auraFbm(vec2(p.x * 7.0 + auraNoise(vec2(p.y * 3.0, time * 0.2)) * 2.0, p.y * 1.2 - time * 0.18));
                float ray = pow(0.5 + 0.5 * sin(p.x * 46.0 + curtain * 9.0 + time * 0.5), 2.0);
                look = mix(first, second, smoothstep(0.25, 0.75, curtain)) * (0.3 + curtain * 0.8 + ray * 0.3) + base.rgb * 0.15;
            } else if (mode == 10) { // Kristall: geschliffene Flächen mit hellen Kanten
                vec2 c = cells(p * 15.0);
                float spark = pow(0.5 + 0.5 * sin(c.y * 40.0 + time * 1.6), 6.0);
                look = mix(first, second, c.y) * (0.3 + light * 0.6 + c.y * 0.35 + spark * 0.5) + (1.0 - smoothstep(0.0, 0.06, c.x)) * 0.55;
            } else if (mode == 11) { // Flüssiges Metall: Spiegelstreifen folgen Licht und Form
                float form = light * 2.4 + auraFbm(p * 4.0 + vec2(0.0, time * 0.15)) * 1.6 + (1.0 - soft) * 1.5;
                float band = 0.5 + 0.5 * sin(form * 5.5 + time * 0.7);
                look = mix(first * 0.12, mix(second, vec3(1.0), 0.45), smoothstep(0.2, 0.9, band)) + pow(band, 12.0) * 0.5;
            } else if (mode == 12) { // Glut: dunkle Kruste, glühende Risse
                vec2 c = cells(p * 11.0 + auraNoise(p * 9.0) * 0.6);
                float crack = 1.0 - smoothstep(0.0, 0.16, c.x), pulse = 0.65 + 0.35 * sin(time * 1.4 + c.y * 6.0 + p.x * 5.0);
                look = base.rgb * 0.22 + mix(first, second, crack * crack) * crack * pulse * 1.5 + first * 0.10 * pulse;
            } else { // Prisma: Spektrum wandert über die Kanten
                float x = p.x * 1.3 + p.y * 0.7 - time * 0.09 + light * 0.35;
                look = mix(rainbow(x), mix(first, second, 0.5 + 0.5 * sin(x * 9.0)), 0.3) * (0.4 + light * 0.9) + pow(light, 4.0) * 0.4;
            }
            color = mix(base.rgb, look, fill);
            color += (mode == 13 ? rainbow(texCoord.y * 2.0 + time * 0.12) : tint) * halo * glow * 0.5;
        } else if (mode != 3 && mode != 7) { // Umriss: Hand bleibt, nur ein Hauch Farbe
            color = mix(base.rgb, tint, fill * 0.25);
        }
        color = mix(color, mix(tint, vec3(1.0), 0.55), edge * 0.9);
    }
    int auraStyle = mode == 7 ? 5 : int(texelFetch(ParamsSampler, ivec2(6, 0), 0).b * 255.0 + 0.5);
    if (mode == 3 && classicStyle(auraStyle) && inside > 0.5) {
        // der Gegenstand bleibt klar: ein Hauch Farbe und eine feine helle Kante
        float line = 0.0;
        for (int i = 0; i < 32; i++) {
            float a = 6.2831853 * float(i) / 16.0;
            if (hand(texCoord + vec2(cos(a), sin(a)) * radius * (i < 16 ? 0.5 : 1.0) * px) < 0.5) line = 1.0;
        }
        color = mix(mix(base.rgb, tint, fill * 0.25), mix(tint, vec3(1.0), 0.55), line);
    } else if (mode == 3 && classicStyle(auraStyle)) {
        color = classicAura(auraStyle, base.rgb, inside, time, width, glow, size, first, second);
    } else if (mode == 3 || mode == 7) {
        // Aura: Stil in Pixel 6 (Blau); Höhe und Tempo dort, Luftzug in Pixel 5 und 7
        vec3 tune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
        vec2 lean = texelFetch(ParamsSampler, ivec2(5, 0), 0).rg * 2.0 - 1.0;
        vec4 look = aura(auraStyle, texCoord, size.x / size.y, time * (0.35 + 1.6 * tune.g), handRise(), lean, first, second);
        float alpha = look.a * (0.3 + 0.7 * glow);
        if (inside > 0.5) alpha *= 0.08 + 0.55 * halo; // der Gegenstand selbst bleibt zu sehen
        color = mix(base.rgb, look.rgb, alpha * 0.8) + look.rgb * alpha * 0.28;
        color = color / (1.0 + max(color - 1.0, 0.0)); // weiche Obergrenze
    } else if (inside < 0.5) {
        // Leuchten außerhalb
        color = base.rgb + tint * pow(halo, 1.8) * glow * 0.8;
        color = mix(color, mix(tint, vec3(1.0), 0.35), edge * (mode == 2 ? 1.0 : 0.8));
    }

    fragColor = vec4(color, base.a);
}
