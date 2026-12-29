// Feuer-Aura von Hand und Gestalten: Lichter (0), Klar (2) und Opal (3); Flammen, Schleier und Rauch stehen in aura.glsl.
// Braucht aura.glsl (samt Vorgaben), hand() = gehört der Bildpunkt dazu, solid() = dasselbe auf den Bildpunkt genau,
// und veil() = weiche Maske für Opal.
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = fract(sin(dot(i, vec2(127.1, 311.7))) * 43758.5453);
    float b = fract(sin(dot(i + vec2(1.0, 0.0), vec2(127.1, 311.7))) * 43758.5453);
    float c = fract(sin(dot(i + vec2(0.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    float d = fract(sin(dot(i + vec2(1.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

/** Opal: rgb = Licht, schon mit der Deckkraft verrechnet, a = Deckkraft; überall weich, darum auch in halber Auflösung gleich */
vec4 opalAura(float time, float width, float glow, vec2 size, vec3 first, vec3 second) {
    // Opal: integrate curved trails from the item silhouette, with a tighter luminous collar.
    vec3 flow = auraTune;
    vec2 root = auraLean, tip = auraTip;
    vec2 shape = vec2(size.y / size.x, 1.0);
    vec2 q = auraSpace(texCoord, size.x / size.y);
    // Advect the soft silhouette along a curved wake. The root is attached to
    // the item; the tip retains the player's previous camera and walking velocity.
    float t = time * 6.2831853 / 60.0 * floor(11.0 + 26.0*flow.g);
    float motion = clamp(length(tip)*1.45 + auraPace*0.85,0.0,1.0);
    float scale = (0.105 + 0.26*flow.r)*(0.78+0.54*motion);
    float spread = clamp(width/3.5,0.5,2.0);
    // Hand: weg von der Bildmitte; Gestalt: von ihrer Mitte nach beiden Seiten, ohne Naht
    float side = auraScale < 1.0 ? clamp(q.x*6.0,-1.0,1.0) : sign(q.x - 0.5/shape.x);
    vec2 field = q * vec2(9.0,6.0);
    float n = noise(field + vec2(cos(t),sin(t))*0.85);
    float curl = sin(19.0*q.y + 3.8*n - t + 0.8*sin(13.0*q.x+t));
    float ripple = sin(28.0*q.x + 2.8*curl + t*2.0);
    float body = 0.0;
    for (int i=0;i<24;i++) {
        float u = (float(i)+0.5)/24.0;
        vec2 drag = mix(root,tip,smoothstep(0.0,0.8,u));
        float a = u*5.2-t+4.0*n;
        vec2 velocity = vec2(0.31*drag.x-side*(0.024+auraPace*0.11),
                             scale*(0.64-0.95*auraPace)+drag.y*0.20);
        vec2 swirl = vec2(curl + 0.52*sin(a),0.58*ripple + 0.44*cos(a));
        vec2 path = u*velocity + swirl*(0.033+0.014*motion)*sin(u*2.65);
        vec2 across = vec2(cos(2.399963*float(i)),sin(2.399963*float(i)));
        vec2 sampleUV = texCoord - auraScale*shape*(path + across*spread*(0.005+0.034*u));
        body += veil(clamp(sampleUV,vec2(0.001),vec2(0.999)))*(1.0-u*u);
    }
    float wake = 1.0-exp(-body*(0.23+0.13*n));
    float rootLight = veil(texCoord);
    float edgeLight = smoothstep(0.22,0.66,rootLight)*0.43;
    float opacity = clamp((wake*(0.97+0.13*curl)+edgeLight*(1.0-wake))*glow*1.22,0.0,1.0);
    vec3 milk = mix(mix(first,vec3(1.0),0.56),second,smoothstep(0.06,0.82,wake));
    return vec4(milk * (1.22 * opacity + 0.11 * glow * edgeLight), opacity);
}

vec3 classicAura(int style, vec3 base, float inside, float time, float width, float glow, vec2 size, vec3 first, vec3 second) {
    vec3 color = base;
    if (style == 2) {
        // Clean: ruhiger, weicher Lichtschein rund um Hand und Gegenstand, ohne Flammenzungen; Größe über Höhe und Größe
        float aspect = size.x / size.y;
        float jit = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
        float reach = (0.07 + 0.12 * auraTune.r) * clamp(width / 3.5, 0.5, 2.0) * auraScale;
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
        color = mix(base, light, dens * 0.8) + light * dens * 0.35;
        color = color / (1.0 + max(color - 1.0, 0.0));
    } else if (style == 3) {
        vec4 opal = opalAura(time, width, glow, size, first, second);
        color = base * (1.0 - opal.a) + opal.rgb;
    } else {
        // Feuer: aus dem Gegenstand schlagen Flammenzungen nach oben, innen fast weiß, außen in den Farben, oben spitz.
        vec3 tune = auraTune;
        vec2 lean = auraLean;
        float aspect = size.x / size.y, speed = 0.4 + tune.g * 2.0;
        // eng am Umriss wie echtes Feuer um einen Gegenstand; hohe Säulen über breiten Teilen sahen wie eine Wand aus
        float reach = (0.05 + 0.24 * tune.r) * (1.0 - clamp(lean.y, 0.0, 1.0) * 0.25) * auraScale;
        float t = time * speed;
        vec2 q = auraSpace(texCoord, aspect);
        float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));

        // Saum: Anteil der Hand in einer Scheibe um den Bildpunkt
        float rim = 0.0, total = 0.0, disc = 0.014 + 0.04 * clamp(width, 0.0, 1.0);
        disc *= auraScale;
        bool close = texture(SoftSampler, texCoord).a > 0.001; // weiter weg ist der Saum immer null
        for (int i = 0; i < 48 && close; i++) {
            float r = sqrt((float(i) + 0.5) / 48.0), a = float(i) * 2.3999632, w = exp(-r * r * 3.5);
            rim += hand(texCoord + vec2(cos(a) / aspect, sin(a)) * r * disc) * w;
            total += w;
        }
        rim = clamp(rim / max(total, 0.001) * 2.0, 0.0, 1.0);

        // Abstand zur Hand darunter (0 = direkt am Gegenstand, 1 = so weit, wie Flammen reichen); der Weg biegt sich im
        // langsamen Wirbel und mit der Neigung (oben stärker), so wehen die Spitzen zur Seite
        float swirl = noise(q * vec2(2.4, 1.6) + vec2(0.0, -t * 0.45)) - 0.5;
        float near = 1.0, cover = 0.0;
        for (int i = 0; i < 40; i++) {
            float k = (float(i) + jitter) / 40.0;
            float bend = swirl * 0.14 * k * k - lean.x * 0.22 * k * k;
            bend *= auraScale;
            vec2 at = texCoord - vec2(bend / aspect, k * reach);
            if (hand(at) > 0.5) {
                near = k;
                // wie viel Gegenstand liegt seitlich darunter: am Rand laufen die Flammen weich aus statt senkrecht abzubrechen
                for (int j = -3; j <= 3; j++) cover += hand(at + vec2(float(j) * (0.006 + 0.02 * k) * auraScale / aspect, 0.0));
                cover /= 7.0;
                break;
            }
        }
        if (near >= 1.0 && !close) return base;
        float v = 1.0 - near; // 1 am Gegenstand, 0 an der Grenze der Reichweite

        // Flammen aus dünnen, durchscheinenden Schlieren statt weicher Blasen: verwirbeltes Rauschen (domain warp),
        // daraus scharfe Grate (1 - |2n - 1|), die nach oben laufen, ausfransen und flackern. Leuchtet additiv.
        float warp = noise(q * vec2(3.2, 1.4) + vec2(0.0, -t * 1.1)) * 0.6 + noise(q * vec2(6.5, 2.8) + vec2(3.7, -t * 1.9)) * 0.4;
        vec2 f = vec2(q.x * 7.5 + (warp - 0.5) * 3.2 + lean.x * q.y * 2.5, q.y * 3.0 - t * 2.3);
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
        color = base + light * dens * 0.95; // additiv wie Licht
        color = color / (1.0 + max(color - 1.0, 0.0)); // weiche Obergrenze statt hartem Abschneiden
    }
    return color;
}

/** Fertige Aura über base; halo: Rand der weichen Maske, fill: Hauch Farbe auf der Gestalt selbst (nur Lichter, Klar, Opal) */
vec3 fireAura(int style, vec3 base, float inside, float halo, float time, float width, float glow, float fill, vec2 size, float rise, vec3 first, vec3 second) {
    if (classicStyle(style) && inside > 0.5) {
        // die Gestalt bleibt klar: ein Hauch Farbe und eine feine helle Kante
        vec2 q = auraSpace(texCoord, 1.0);
        vec3 tint = mix(first, second, 0.5 + 0.5 * sin(q.y * 9.0 + q.x * 5.0 - time * 6.2831853 * 0.25));
        float line = 0.0, radius = max(auraScale < 1.0 ? 1.0 : 0.0, width * size.y / 720.0 * auraScale);
        for (int i = 0; i < 32; i++) {
            float a = 6.2831853 * float(i) / 16.0;
            if (solid(texCoord + vec2(cos(a), sin(a)) * radius * (i < 16 ? 0.5 : 1.0) / size) < 0.5) line = 1.0;
        }
        return mix(mix(base, tint, fill * 0.25), mix(tint, vec3(1.0), 0.55), line);
    }
    if (classicStyle(style)) return classicAura(style, base, inside, time, width, glow, size, first, second);
    vec4 look = aura(style, texCoord, size.x / size.y, time * (0.35 + 1.6 * auraTune.g), rise, auraLean, first, second);
    float alpha = look.a * (0.3 + 0.7 * glow);
    if (inside > 0.5) alpha *= 0.08 + 0.55 * halo; // die Gestalt selbst bleibt zu sehen
    vec3 color = mix(base, look.rgb, alpha * 0.8) + look.rgb * alpha * 0.28;
    return color / (1.0 + max(color - 1.0, 0.0)); // weiche Obergrenze
}
