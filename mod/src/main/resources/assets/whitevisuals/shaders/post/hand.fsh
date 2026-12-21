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
    } else if (mode == 3 && texelFetch(ParamsSampler, ivec2(6, 0), 0).b > 0.5) {
        // Clean: ruhiger, weicher Lichtschein rund um Hand und Gegenstand, ohne Flammenzungen; Größe über Höhe und Größe
        vec3 tune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
        float aspect = size.x / size.y;
        float jit = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
        float reach = (0.07 + 0.12 * tune.r) * clamp(width / 3.5, 0.5, 2.0);
        float soft = 0.0, sum = 0.0;
        for (int i = 0; i < 56; i++) {
            float r = sqrt((float(i) + jit) / 56.0), a = float(i) * 2.3999632 + jit * 6.2831853, w = exp(-r * r * 1.2);
            soft += hand(texCoord + vec2(cos(a) / aspect, sin(a)) * r * reach) * w;
            sum += w;
        }
        float shine = pow(clamp(soft / sum * 3.4, 0.0, 1.0), 0.7) * (0.92 + 0.08 * sin(time * 1.8));
        vec3 light = mix(first, second, smoothstep(0.2, 0.9, shine)); // außen die erste Farbe, innen die zweite
        float dens = shine * (0.4 + 0.6 * glow);
        if (inside > 0.5) dens *= 0.25; // der Gegenstand selbst bleibt zu sehen
        color = mix(base.rgb, light, dens * 0.8) + light * dens * 0.35;
        color = color / (1.0 + max(color - 1.0, 0.0));
    } else if (mode == 3 && texelFetch(ParamsSampler, ivec2(6, 0), 0).b > 0.2) {
        // Opal: integrate curved trails from the item silhouette, with a tighter luminous collar.
        vec3 flow = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
        if (flow.b < 0.3) {
            vec2 root = texelFetch(ParamsSampler, ivec2(5, 0), 0).rg * 2.0 - 1.0;
            vec3 history = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb;
            vec2 tip = history.rg * 2.0 - 1.0;
            vec2 shape = vec2(size.y / size.x, 1.0);
            vec2 q = texCoord / shape;
            // Advect the soft silhouette along a curved wake. The root is attached to
            // the item; the tip retains the player's previous camera and walking velocity.
            float t = time * 6.2831853 / 60.0 * floor(11.0 + 26.0*flow.g);
            float motion = clamp(length(tip)*1.45 + history.b*0.85,0.0,1.0);
            float scale = (0.105 + 0.26*flow.r)*(0.78+0.54*motion);
            float spread = clamp(width/3.5,0.5,2.0);
            float side = sign(q.x - 0.5/shape.x);
            vec2 field = q * vec2(9.0,6.0);
            float n = noise(field + vec2(cos(t),sin(t))*0.85);
            float curl = sin(19.0*q.y + 3.8*n - t + 0.8*sin(13.0*q.x+t));
            float ripple = sin(28.0*q.x + 2.8*curl + t*2.0);
            float body = 0.0;
            for (int i=0;i<24;i++) {
                float u = (float(i)+0.5)/24.0;
                vec2 drag = mix(root,tip,smoothstep(0.0,0.8,u));
                float a = u*5.2-t+4.0*n;
                vec2 velocity = vec2(0.31*drag.x-side*(0.024+history.b*0.11),
                                     scale*(0.64-0.95*history.b)+drag.y*0.20);
                vec2 swirl = vec2(curl + 0.52*sin(a),0.58*ripple + 0.44*cos(a));
                vec2 path = u*velocity + swirl*(0.033+0.014*motion)*sin(u*2.65);
                vec2 across = vec2(cos(2.399963*float(i)),sin(2.399963*float(i)));
                vec2 sampleUV = texCoord - shape*(path + across*spread*(0.005+0.034*u));
                body += texture(NearSampler,clamp(sampleUV,vec2(0.001),vec2(0.999))).b*(1.0-u*u);
            }
            float wake = 1.0-exp(-body*(0.23+0.13*n));
            float rootLight = texture(NearSampler,texCoord).b;
            float edgeLight = smoothstep(0.22,0.66,rootLight)*0.43;
            float opacity = clamp((wake*(0.97+0.13*curl)+edgeLight*(1.0-wake))*glow*1.22,0.0,1.0);
            vec3 milk = mix(mix(first,vec3(1.0),0.56),second,smoothstep(0.06,0.82,wake));
            color = mix(base.rgb,milk,opacity)+milk*(0.22*opacity+0.11*glow*edgeLight);
        } else {
            // Rauchschleier: dünne, verdrehte Rauchfäden steigen vom Gegenstand auf, durchscheinend; am Rand nur ein feiner Lichtsaum
            vec2 rootWind = texelFetch(ParamsSampler, ivec2(5, 0), 0).rg * 2.0 - 1.0;
            vec3 wake = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb;
            vec2 tipWind = wake.rg * 2.0 - 1.0;
            vec3 tune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
            float aspect = size.x / size.y;
            float t = time * (0.35 + 1.4 * tune.g);
            vec2 shape = vec2(1.0 / aspect, 1.0);
            float height = (0.12 + 0.32 * tune.r) * (1.0 + 0.2 * wake.b);
            // wie weit oberhalb liegt der Gegenstand (Wind und langsames Schwanken biegen die Säule)
            float cover = 0.0;
            for (int step = 0; step < 24; step++) {
                float k = (float(step) + 0.5) / 24.0;
                vec2 wind = mix(rootWind, tipWind, k);
                float sway = (noise(vec2(k * 3.0 - t * 0.6, texCoord.x * aspect * 3.0)) - 0.5) * 0.07 * k;
                vec2 offset = vec2(wind.x * 0.18 * k + sway, k * height + wind.y * 0.05 * k * k);
                cover = max(cover, hand(texCoord - offset * shape) * pow(1.0 - k, 1.4));
            }
            // Fäden: Grate im Rauschen, nach oben getragen und verdreht
            vec2 q = vec2(texCoord.x * aspect, texCoord.y);
            float warp = noise(q * vec2(6.0, 3.0) - vec2(0.0, t * 0.8));
            vec2 f = vec2(q.x * 26.0 + (warp - 0.5) * 7.0, q.y * 9.0 - t * 1.6);
            float r1 = 1.0 - abs(noise(f) * 2.0 - 1.0), r2 = 1.0 - abs(noise(f * 1.9 + 3.1) * 2.0 - 1.0);
            float wisps = pow(r1, 4.0) * 0.8 + pow(r2, 6.0) * 0.5 + 0.12;
            float smoke = cover * wisps * (1.0 - inside);
            float rim = 0.0;
            for (int d = 0; d < 8; d++) {
                float a = 6.2831853 * float(d) / 8.0;
                rim = max(rim, hand(texCoord + vec2(cos(a), sin(a)) * shape * 0.0022));
            }
            rim *= 1.0 - inside;
            vec3 tint = mix(first, second, clamp(smoke * 1.4, 0.0, 1.0));
            float alpha = clamp(smoke * (0.55 + 0.6 * glow), 0.0, 0.75);
            color = mix(base.rgb, tint, alpha) + tint * smoke * 0.25;
            color = mix(color, mix(second, vec3(1.0), 0.5), rim * 0.35 * (0.4 + 0.6 * glow));
            color = color / (1.0 + max(color - 1.0, 0.0));
        }
    } else if (mode == 3) {
        // Feuer: aus dem Gegenstand schlagen Flammenzungen nach oben, innen fast weiß, außen in den Farben, oben spitz.
        // Pixel 5: Neigung (Bewegung und Kameradrehung), Pixel 6: Höhe, Tempo, Mitschwingen (HandShader)
        vec3 extra = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;
        vec3 tune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
        vec2 lean = (extra.rg - 0.5) * 2.0;
        bool flame = extra.b > 0.5;
        float aspect = size.x / size.y, speed = 0.4 + tune.g * 2.0;
        // eng am Umriss wie echtes Feuer um einen Gegenstand; hohe Säulen über breiten Teilen sahen wie eine Wand aus
        float reach = (0.05 + 0.24 * tune.r) * (flame ? 1.0 : 0.7) * (1.0 - clamp(lean.y, 0.0, 1.0) * 0.25);
        float t = time * speed;
        vec2 q = texCoord * vec2(aspect, 1.0);
        float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));

        // Saum: Anteil der Hand in einer Scheibe um den Bildpunkt
        float rim = 0.0, total = 0.0, disc = 0.014 + 0.04 * clamp(width, 0.0, 1.0);
        for (int i = 0; i < 48; i++) {
            float r = sqrt((float(i) + 0.5) / 48.0), a = float(i) * 2.3999632, w = exp(-r * r * 3.5);
            rim += hand(texCoord + vec2(cos(a) / aspect, sin(a)) * r * disc) * w;
            total += w;
        }
        rim = clamp(rim / total * 2.0, 0.0, 1.0);

        // Abstand zur Hand darunter (0 = direkt am Gegenstand, 1 = so weit, wie Flammen reichen); der Weg biegt sich im
        // langsamen Wirbel und mit der Neigung (oben stärker), so wehen die Spitzen zur Seite
        float swirl = noise(q * vec2(2.4, 1.6) + vec2(0.0, -t * 0.45)) - 0.5;
        float near = 1.0, cover = 0.0;
        for (int i = 0; i < 40; i++) {
            float k = (float(i) + jitter) / 40.0;
            float bend = swirl * 0.14 * k * k - lean.x * 0.22 * k * k;
            vec2 at = texCoord - vec2(bend / aspect, k * reach);
            float spread = (0.002 + 0.012 * k) / aspect;
            if (hand(at) + hand(at + vec2(spread, 0.0)) * 0.5 + hand(at - vec2(spread, 0.0)) * 0.5 > 0.9) {
                near = k;
                // wie viel Gegenstand liegt seitlich darunter: am Rand laufen die Flammen weich aus statt senkrecht abzubrechen
                for (int j = -3; j <= 3; j++) cover += hand(at + vec2(float(j) * (0.006 + 0.02 * k) / aspect, 0.0));
                cover /= 7.0;
                break;
            }
        }
        float v = 1.0 - near; // 1 am Gegenstand, 0 an der Grenze der Reichweite

        // Flammen aus dünnen, durchscheinenden Schlieren statt weicher Blasen: verwirbeltes Rauschen (domain warp),
        // daraus scharfe Grate (1 - |2n - 1|), die nach oben laufen, ausfransen und flackern. Leuchtet additiv.
        float warp = noise(q * vec2(3.2, 1.4) + vec2(0.0, -t * 1.1)) * 0.6 + noise(q * vec2(6.5, 2.8) + vec2(3.7, -t * 1.9)) * 0.4;
        vec2 f = vec2(q.x * 7.5 + (warp - 0.5) * 3.2 + lean.x * texCoord.y * 2.5, q.y * 3.0 - t * 2.3);
        float r1 = 1.0 - abs(noise(f) * 2.0 - 1.0);
        float r2 = 1.0 - abs(noise(f * 2.3 + vec2(5.1, -t * 0.7)) * 2.0 - 1.0);
        float wisps = pow(r1, 4.0) * 0.7 + pow(r2, 6.0) * 0.45; // dünne helle Fäden
        float body = noise(f * 0.6 + 11.0); // wie weit eine Zunge reicht
        float flicker = 0.85 + 0.15 * noise(vec2(t * 3.7, 0.5));
        // jede Zunge hat ihre eigene Länge (0,3 … 1 der Reichweite); darüber ist nichts, sonst entstünde eine helle Säule
        float len = 0.3 + 0.7 * body;
        float lift = smoothstep(0.0, 0.3, v - (1.0 - len)) * pow(v, 0.9) * smoothstep(0.2, 0.8, cover); // oben dünn, seitlich weich
        float tongue = clamp(wisps * lift * 1.6 + smoothstep(0.78, 1.0, v) * 0.35 * body, 0.0, 1.0) * flicker;
        float heat = clamp(v * 0.75 + wisps * 0.35, 0.0, 1.0);

        // Farbe: Spitzen in der ersten Farbe, innen die zweite, direkt am Gegenstand ein Hauch Weiß
        vec3 light = mix(first, second, smoothstep(0.35, 0.85, heat));
        light = mix(light, vec3(1.0), smoothstep(0.85, 1.0, heat) * 0.45);
        float halo = pow(rim, 1.3) * 0.38;
        float dens = clamp(tongue * (0.55 + 0.35 * heat) + halo, 0.0, 0.9) * (0.3 + 0.7 * glow);
        if (inside > 0.5) dens = halo * 0.25 * (0.3 + 0.7 * glow); // der Gegenstand selbst bleibt zu sehen
        color = base.rgb + light * dens * 0.95; // additiv wie Licht
        color = color / (1.0 + max(color - 1.0, 0.0)); // weiche Obergrenze statt hartem Abschneiden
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
