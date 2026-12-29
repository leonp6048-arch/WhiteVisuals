// Läuft direkt nach der Ego-Hand: Pixel mit Tiefe < 1 gehören zu Hand oder Gegenstand.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D NearSampler;   // grobe Maske aus hand_mask/hand_spread
uniform sampler2D SoftSampler;   // weichgezeichnete Hand aus hand_soft/soft_blur
#ifdef OVER
uniform sampler2D MainSampler;   // Bild vor dem Hand-Shader; InSampler ist nur in dessen Bereich gefüllt
uniform sampler2D FirstSampler;  // grobe Maske des Hand-Shaders
#endif
#ifdef OPAL
uniform sampler2D OpalSampler;   // Opal-Feuer aus hand_opal (halbe Auflösung)
#endif
uniform sampler2D BehindSampler; // Welt ohne Hand (nur ohne Shaderpack, siehe BehindHand)

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:handarea.glsl>
#moj_import <whitevisuals:reach.glsl>
#moj_import <whitevisuals:aura.glsl>

float limit = 0.99999; // ohne Iris: nur die Hand hat Tiefe; mit Iris liegt sie in einem eigenen, flachen Bereich

float hand(vec2 uv) {
    return texture(InDepthSampler, uv).r < limit ? 1.0 : 0.0;
}

float solid(vec2 uv) {
    return hand(uv);
}

/** weiche Maske für Opal */
float veil(vec2 uv) {
    return texture(NearSampler, uv).b;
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

/** Netz aus hellen Linien wie Licht unter Wasser */
float caustic(vec2 p, float time) {
    float sum = 0.0;
    vec2 q = p;
    for (int i = 1; i <= 4; i++) {
        float n = float(i);
        q = p + vec2(cos(time * 0.7 - q.x * 1.1 + n) + sin(time * 0.5 + q.y), sin(time * 0.6 - q.y * 1.1 + n) + cos(time * 0.4 + q.x));
        sum += 1.0 / (0.6 + 9.0 * abs(sin(q.x + n) * cos(q.y * 0.9)));
    }
    return sum * 0.25;
}

/** Licht auf dem Gegenstand (Modus 14 bis 19): seine Textur bleibt sichtbar. rgb = Licht, a = Abdunkeln darunter */
vec4 sheen(int mode, vec2 p, float time, vec3 first, vec3 second) {
    if (mode == 14) { // Plasma: wabernde Wolken in zwei Farben mit warmen, hellen Stellen
        vec2 warp = vec2(auraFbm(p * 2.6 + vec2(time * 0.16, 0.0)), auraFbm(p * 2.6 + vec2(4.7, -time * 0.13)));
        float a = auraFbm(p * 2.2 + warp * 2.6), b = auraFbm(p * 3.0 - warp * 2.0 + vec2(time * 0.1, 8.0));
        vec3 light = mix(first, second, smoothstep(0.35, 0.65, a)) * (0.22 + 0.75 * smoothstep(0.35, 0.75, b));
        return vec4(light + mix(second, vec3(1.0, 0.72, 0.5), 0.6) * pow(smoothstep(0.52, 0.8, a * 0.5 + b * 0.55), 2.0) * 0.8, 0.25);
    }
    if (mode == 15) { // Sternenstaub: Farbfelder ziehen darüber, feiner Staub und wenige große weiche Sterne
        float a = auraFbm(p * 1.7 + vec2(time * 0.09, -time * 0.06)), b = auraFbm(p * 1.9 + vec2(-time * 0.07, 6.3));
        vec3 light = (first * smoothstep(0.42, 0.68, a) + second * smoothstep(0.42, 0.68, b)) * 0.75;
        vec2 go = vec2(time * 0.012, time * 0.02);
        float dust = stars((p + go) * 62.0, time * 1.4) + stars((p - go * 0.7) * 38.0 + 5.1, time);
        float big = stars((p + go * 1.6) * 9.0 + 2.3, time * 0.6);
        return vec4(light + vec3(dust * 0.75) + mix(vec3(1.0), first, 0.3) * big * big * 0.85, 0.3);
    }
    if (mode == 16) { // Marmor: verwirbelte Adern wie Tinte in Wasser
        vec2 warp = vec2(auraNoise(p * 3.2 + vec2(time * 0.1, 0.0)), auraNoise(p * 3.2 + vec2(7.3, time * 0.08)));
        float form = auraNoise(p * 2.4 + warp * 2.2 - vec2(0.0, time * 0.05)) + warp.x * 0.35;
        float band = abs(fract(form * 9.0) - 0.5) * 2.0, wide = max(fwidth(form) * 18.0, 0.12);
        float vein = 1.0 - smoothstep(0.0, wide + 0.16, band), glow = smoothstep(0.45, 0.8, auraNoise(p * 1.8 - vec2(time * 0.14, 0.0)));
        return vec4(mix(first, second, warp.y) * (0.22 + 0.75 * glow) + second * (1.0 - smoothstep(0.0, wide + 0.2, 1.0 - band)) * 0.3, 0.12 + 0.6 * vein);
    }
    if (mode == 17) { // Seide: breite, weiche Glanzbänder gleiten darüber
        float form = p.x * 0.8 + p.y * 1.1 + auraNoise(p * 1.6 + vec2(0.0, time * 0.1)) * 0.55;
        float band = pow(0.5 + 0.5 * sin(form * 8.0 - time * 0.9), 2.0), thin = pow(0.5 + 0.5 * sin(form * 19.0 - time * 1.3), 8.0);
        return vec4(mix(first, second, band) * (0.06 + 0.62 * band) + vec3(thin * 0.16), 0.3 * (1.0 - band));
    }
    if (mode == 18) { // Wasserlicht: wanderndes Netz aus Licht
        float web = caustic(p * 13.0, time), deep = auraNoise(p * 2.0 + vec2(time * 0.08, 0.0));
        return vec4(mix(first, second, deep) * (0.12 + 0.55 * web) + vec3(smoothstep(0.6, 1.1, web) * 0.5), 0.28);
    }
    // Energieadern: glühende Risse, durch die Licht pulst
    vec2 warp = vec2(auraNoise(p * 5.0 + time * 0.12), auraNoise(p * 5.0 + 9.1 - time * 0.1));
    float ridge = abs(auraNoise(p * 5.5 + warp * 1.6) - 0.5), small = abs(auraNoise(p * 12.0 + warp * 2.0) - 0.5);
    float pulse = 0.45 + 0.55 * pow(0.5 + 0.5 * sin(p.x * 7.0 + p.y * 5.0 - time * 2.2), 3.0);
    float core = 1.0 - smoothstep(0.0, 0.025, ridge), glow = exp(-ridge * 22.0) + exp(-small * 40.0) * 0.35;
    return vec4(mix(second, first, clamp(glow, 0.0, 1.0)) * glow * (0.35 + 0.75 * pulse) + vec3(core * pulse * 0.8), 0.3);
}

void main() {
#ifdef OVER
    vec4 base = handArea(FirstSampler, texCoord) ? texture(InSampler, texCoord) : texture(MainSampler, texCoord);
#else
    vec4 base = texture(InSampler, texCoord);
#endif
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

    // Außerhalb des Bereichs nichts schreiben: hand_copy lässt diese Bildpunkte ebenfalls aus
#ifdef OVER
    if (!handArea(NearSampler, texCoord) && !handArea(FirstSampler, texCoord)) discard;
#else
    if (!handArea(NearSampler, texCoord)) discard;
#endif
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
            float r = sqrt((float(i) + 0.5) / 32.0) * max(1.0, radius * (mode >= 14 ? 0.5 : 0.75)), a = float(i) * 2.3999632;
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
        } else if (mode >= 14) {
            vec4 s = sheen(mode, texCoord * vec2(size.x / size.y, 1.0), time, first, second);
            float part = min(1.0, fill * 1.8), light = dot(base.rgb, light3);
            vec3 shine = clamp(s.rgb * (0.7 + 0.6 * glow) * (0.55 + 0.75 * light), 0.0, 1.0);
            vec3 under = base.rgb * (1.0 - s.a);
            color = mix(base.rgb, 1.0 - (1.0 - under) * (1.0 - shine), part);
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
        color = mix(color, mix(tint, vec3(1.0), mode >= 14 ? 0.92 : 0.55), edge * 0.9); // Lichter auf dem Gegenstand: feine weiße Kontur
    }
    int auraStyle = mode == 7 ? 5 : int(texelFetch(ParamsSampler, ivec2(6, 0), 0).b * 255.0 + 0.5);
    if (mode == 3 || mode == 7) {
        // Aura: Höhe und Tempo in Pixel 6, Luftzug in Pixel 5 und 7
        auraTune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
        auraLean = texelFetch(ParamsSampler, ivec2(5, 0), 0).rg * 2.0 - 1.0;
        vec3 history = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb;
        auraTip = history.rg * 2.0 - 1.0;
        auraPace = history.b;
#ifdef OPAL
        if (auraStyle == 3 && inside < 0.5) {
            vec4 opal = texture(OpalSampler, texCoord);
            color = base.rgb * (1.0 - opal.a) + opal.rgb;
        } else
#endif
        color = fireAura(auraStyle, base.rgb, inside, halo, time, width, glow, fill, size, handRise(), first, second);
    } else if (inside < 0.5) {
        // Leuchten außerhalb
        color = base.rgb + tint * pow(halo, 1.8) * glow * (mode >= 14 ? 0.25 : 0.8);
        color = mix(color, mix(tint, vec3(1.0), mode >= 14 ? 0.92 : 0.35), edge * (mode == 2 ? 1.0 : 0.8));
    }

    fragColor = vec4(color, base.a);
}
