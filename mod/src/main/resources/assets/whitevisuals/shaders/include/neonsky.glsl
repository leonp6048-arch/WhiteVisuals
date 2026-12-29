// Neon-Himmel, gemeinsamer Teil von neonsky_glow.fsh und neonsky.fsh
uniform sampler2D ParamsSampler;

vec3 raw(int i) { return texelFetch(ParamsSampler, ivec2(i, 0), 0).rgb; }
float axis(int i) { vec3 c = raw(i); return ((c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0 - 0.5) * 8.0; }

float hash(vec2 p) {
    vec3 a = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    a += dot(a, a.yzx + 33.33);
    return fract((a.x + a.y) * a.z);
}

vec3 hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + 1.0), f.x), f.y);
}

float noise3(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float low = mix(mix(hash3(i).x, hash3(i + vec3(1, 0, 0)).x, f.x), mix(hash3(i + vec3(0, 1, 0)).x, hash3(i + vec3(1, 1, 0)).x, f.x), f.y);
    float high = mix(mix(hash3(i + vec3(0, 0, 1)).x, hash3(i + vec3(1, 0, 1)).x, f.x), mix(hash3(i + vec3(0, 1, 1)).x, hash3(i + 1.0).x, f.x), f.y);
    return mix(low, high, f.z);
}

float fbm(vec3 p) {
    float sum = 0.0, weight = 0.5;
    for (int i = 0; i < 5; i++) {
        sum += weight * noise3(p);
        p = p.yzx * 2.03 + vec3(17.1, 5.3, 9.7);
        weight *= 0.5;
    }
    return sum / 0.96875;
}

mat2 turn(float a) { float c = cos(a), s = sin(a); return mat2(c, s, -s, c); }

vec3 toward(float azimuth, float elevation) {
    float a = radians(azimuth), e = radians(elevation);
    return vec3(cos(e) * cos(a), sin(e), cos(e) * sin(a));
}

// Ebene am Himmel um eine Richtung: x nach rechts, y nach oben, z = Abstand nach vorn
vec3 frame(vec3 d, vec3 centre) {
    vec3 r = normalize(cross(centre, vec3(0, 1, 0)));
    return vec3(dot(d, r), dot(d, cross(r, centre)), dot(d, centre));
}

// Sterne in drei Größen; je Zelle höchstens einer
vec3 stars(vec3 d, float amount, float size, float time, float pixel) {
    vec3 sum = vec3(0.0);
    if (amount <= 0.0) return sum;
    for (int layer = 0; layer < 3; layer++) {
        float grid = 26.0 + float(layer) * 22.0;
        vec3 p = d * grid, id = floor(p), h = hash3(id + float(layer) * 71.0);
        if (h.x > 0.022 * amount) continue;
        vec3 at = normalize(id + 0.25 + 0.5 * hash3(id + 13.7));
        float dist = length(d - at), r = max(pixel * 0.75, (0.0011 - 0.00025 * float(layer)) * size);
        float light = (0.35 + 0.65 * h.y) * (0.72 + 0.28 * sin(time * (1.0 + 2.0 * h.z) + h.y * 40.0));
        sum += mix(vec3(1.0, 0.88, 0.78), vec3(0.78, 0.87, 1.0), h.z) * light * (exp(-dist * dist / (r * r)) * 1.6 + 0.05 * exp(-dist / (r * 3.5)));
    }
    return sum;
}

// Schwarzes Loch: der Lichtstrahl wird Schritt für Schritt vom Loch gebogen und sammelt die Glut der dünnen Scheibe ein
vec3 blackHole(vec3 d, float size, float time, out float hidden) {
    hidden = 0.0;
    vec3 q = frame(d, toward(120.0, 34.0));
    float distance = 25.0 / size;
    if (q.z < 0.2 || length(q.xy) * distance > 17.0) return vec3(0.0);
    q.xy = turn(-0.2) * q.xy;
    q.yz = turn(0.13) * q.yz; // Blick leicht von oben auf die Scheibe
    vec3 pos = vec3(0.0, 0.0, -distance);
    pos.yz = turn(0.13) * pos.yz;
    float along = -dot(pos, q), miss = dot(pos, pos) - along * along;
    const float NEAR = 15.0;
    if (miss > NEAR * NEAR) return vec3(0.0);
    pos += q * (along - sqrt(NEAR * NEAR - miss));
    vec3 vel = q, spin = cross(pos, vel);
    float bend = dot(spin, spin) * 1.5;
    vec3 light = vec3(0.0);
    float through = 1.0;
    for (int i = 0; i < 110; i++) {
        float r = length(pos);
        if (r < 1.0) { through = 0.0; hidden = 1.0; break; }
        if (r > NEAR + 0.5) break;
        float dt = clamp((r - 0.8) * 0.16, 0.035, 0.7);
        vel -= bend * pos / (r * r * r * r * r) * dt;
        vec3 next = pos + vel * dt;
        // Schein um die Scheibe
        float ring = length(pos.xz);
        light += through * dt * vec3(1.0, 0.84, 0.74) * 0.2 * exp(-abs(pos.y) * 2.2) * smoothstep(1.8, 3.2, ring) * exp(-max(ring - 3.4, 0.0) * 0.62);
        if (pos.y * next.y < 0.0) {
            vec3 hit = mix(pos, next, pos.y / (pos.y - next.y));
            float rr = length(hit.xz), a = atan(hit.z, hit.x);
            float body = smoothstep(2.35, 2.75, rr) * (1.0 - smoothstep(4.4, 6.6, rr));
            if (body > 0.0) {
                float swirl = a + time * 2.4 / pow(rr, 1.5) * 2.0;
                float grain = 0.72 + 0.28 * noise(vec2(rr * 9.0, 4.0 + 3.0 * sin(swirl))) + 0.12 * sin(rr * 26.0);
                vec3 heat = mix(vec3(0.72, 0.86, 1.25), vec3(1.3, 0.62, 0.3), smoothstep(3.8, 6.4, rr));
                if (pos.y < 0.0) heat = vec3(0.34, 0.5, 1.0) * 0.55; // von unten gesehen: schwächer und blau
                float doppler = 1.0 + 0.45 * hit.x / rr;
                light += through * heat * body * grain * doppler * (85.0 / (rr * rr));
                through *= 1.0 - 0.82 * body;
            }
        }
        pos = next;
    }
    hidden = max(hidden, 1.0 - through);
    return light;
}

// Polarlicht: 18 Schichten übereinander; unten grün, darüber türkis, wo sich viele überlagern brennt es weiß aus
vec3 aurora(vec3 d, float size, float time) {
    float up = d.y;
    if (up < -0.12) return vec3(0.0);
    vec3 sum = vec3(0.0);
    float jitter = hash(gl_FragCoord.xy) * 0.6;
    for (int i = 0; i < 18; i++) {
        float k = (float(i) + jitter) / 18.0;
        vec2 p = d.xz * (0.95 + k * 0.85) / (max(up, -0.04) * 1.5 + 0.34) * 0.62 / size;
        vec2 warp = vec2(noise(p * 0.9 + time * 0.03), noise(p * 0.9 + vec2(7.3, 2.1) - time * 0.024));
        p += (warp - 0.5) * 2.3;
        float n = noise(p * 0.95 + vec2(time * 0.035, 3.0));
        float band = smoothstep(0.66, 1.0, 1.0 - abs(n * 2.0 - 1.0));
        band *= 0.12 + 1.05 * smoothstep(0.25, 0.85, noise(p * 0.55 + 11.0));
        vec3 tone = mix(vec3(0.02, 1.0, 0.42), vec3(0.16, 0.74, 1.0), smoothstep(0.08, 0.34, k));
        band *= 1.0 + 0.5 * (noise(p * 9.0 + 31.0) - 0.5) * smoothstep(0.1, 0.4, up); // feine Strahlen; am Horizont lägen sie zu dicht
        tone = mix(tone, vec3(0.16, 0.42, 1.0), smoothstep(0.6, 1.0, k));
        sum += tone * band * (k < 0.3 ? 1.0 : exp(-(k - 0.3) * 2.0));
    }
    sum *= 0.7;
    float blaze = max(sum.g, sum.b);
    sum += vec3(1.0, 0.9, 0.95) * smoothstep(2.2, 6.0, blaze) * blaze * 0.6;
    // Saum über dem Horizont: ringsum grün, dann dunkel
    float hem = smoothstep(-0.03, 0.12, up) * (1.0 - smoothstep(0.1, 0.34, up));
    sum += vec3(0.02, 0.62, 0.3) * hem * (0.35 + 0.8 * noise(d.xz * 2.4 + time * 0.03));
    return sum * smoothstep(-0.06, 0.14, up) + vec3(0.045, 0.02, 0.0) * exp(-abs(up) * 18.0);
}

vec3 nebula(vec3 d, float time) {
    vec3 p = d * 2.1;
    p.xz = turn(0.6) * p.xz;
    float warp = fbm(p + time * 0.006), cloud = fbm(p * vec3(1.0, 2.4, 1.0) + warp * 2.2);
    float lane = exp(-pow(dot(d, normalize(vec3(0.62, -0.52, 0.42))) * 3.2, 2.0));
    float wisps = pow(fbm(p * vec3(2.2, 5.0, 2.2) + warp * 3.0), 3.0);
    return vec3(0.96, 0.97, 1.0) * (0.055 + 0.5 * pow(cloud, 3.0) + lane * (0.12 + 3.4 * wisps * cloud)) * smoothstep(-0.02, 0.4, d.y + 0.05);
}

vec3 galaxy(vec3 d, float size, float time) {
    vec3 q = frame(d, toward(70.0, 58.0));
    vec2 p = q.xy / max(q.z + 0.55, 0.12) * 1.7 / size;
    float r = length(p) + 1e-4, a = atan(p.y, p.x) + log(r) * 1.9 - time * 0.02;
    vec2 arm = vec2(cos(a), sin(a));
    float strands = fbm(vec3(arm * (2.2 + r * 1.6), r * 2.2));
    float fine = fbm(vec3(arm * (4.5 + r * 2.5), r * 5.0 + 9.0));
    float two = 0.5 + 0.5 * cos(a * 2.0);
    float arms = smoothstep(0.42, 0.95, strands * 0.95 + two * 0.32) * exp(-r * 0.5);
    vec3 col = vec3(0.24, 0.42, 1.25) * arms * (0.1 + 4.2 * fine * fine * fine * 2.0) * smoothstep(0.02, 0.4, r);
    col += vec3(0.8, 0.34, 0.12) * smoothstep(0.45, 0.8, fine) * (1.0 - two) * exp(-r * 1.1) * 0.42;
    col += vec3(1.0, 0.86, 0.6) * (0.5 * exp(-r * 3.4) + 1.6 * exp(-r * 14.0) + 0.5 * two * exp(-r * 5.0));
    return col * smoothstep(-0.15, 0.25, d.y);
}

vec3 sunset(vec3 d, float size) {
    float up = d.y;
    vec3 col = mix(vec3(0.52, 0.16, 0.36), vec3(0.24, 0.1, 0.34), smoothstep(0.05, 0.38, up));
    col = mix(col, vec3(0.015, 0.045, 0.2), smoothstep(0.25, 0.8, up));
    col *= smoothstep(-0.12, 0.12, up);
    float sun = acos(clamp(dot(d, toward(200.0, 7.0)), -1.0, 1.0)) / size;
    col += vec3(1.0, 0.46, 0.4) * (0.85 * exp(-sun * 7.0)) + vec3(1.7, 1.05, 0.85) * (1.0 - smoothstep(0.02, 0.15, sun));
    return col * 1.35;
}

vec3 lava(vec3 d, float size, float time) {
    vec3 p = d * vec3(1.7, 2.3, 1.7) / size;
    float w1 = fbm(p + time * 0.02), w2 = fbm(p * 1.3 - time * 0.015 + 5.2);
    float heat = fbm(p * 1.2 + vec3(w1, w2, w1) * 2.6);
    float glow = smoothstep(0.42, 0.76, heat);
    vec3 col = vec3(3.0, 0.42, 0.02) * glow + vec3(2.6, 2.3, 0.1) * pow(glow, 3.2) + vec3(0.12, 0.012, 0.0) * smoothstep(0.3, 0.5, heat);
    return col * smoothstep(-0.12, 0.2, d.y);
}

// Leuchtende Wolke an einer Stelle des Himmels
float puff(vec3 d, vec3 at, float width, float seed, float time) {
    float near = distance(d, at) / width;
    if (near > 1.6) return 0.0;
    float n = fbm(d * 5.5 / width * 0.5 + seed + time * 0.01), m = fbm(d * 9.0 / width * 0.5 - seed + n * 2.0);
    return smoothstep(0.42, 0.85, m * 0.62 + n * 0.5 + 0.35 - near * 0.62);
}

vec3 cosmos(vec3 d, float size, float time) {
    vec3 normal = normalize(vec3(0.55, 0.52, 0.65));
    float off = dot(d, normal);
    vec3 heart = normalize(cross(normal, vec3(0.2, 0.1, -1.0)));
    float side = dot(d, heart), dust = fbm(d * vec3(5.0, 8.0, 5.0)), grain = fbm(d * 13.0 + dust * 2.0);
    float band = exp(-off * off * 14.0), core = exp(-off * off * 40.0);
    float lanes = smoothstep(0.40, 0.60, grain * 0.6 + dust * 0.4 + abs(off) * 0.6);
    vec3 tone = mix(vec3(0.2, 0.16, 0.36), vec3(1.25, 0.78, 0.36), smoothstep(-0.1, 0.95, side));
    vec3 col = tone * band * (0.22 + 0.75 * lanes) * (0.5 + 0.8 * max(side, 0.0));
    col += vec3(1.3, 1.2, 1.25) * core * lanes * pow(max(side, 0.0), 5.0) * 1.6;
    float pink = puff(d, toward(95.0, 22.0), 0.5 * size, 3.1, time), green = puff(d, toward(285.0, 48.0), 0.26 * size, 8.4, time), violet = puff(d, toward(40.0, 32.0), 0.17 * size, 15.0, time);
    col += vec3(2.1, 0.3, 0.8) * pow(pink, 1.7) * 1.7 + vec3(0.12, 1.7, 0.95) * green * (0.35 + 1.4 * green) + vec3(1.35, 0.4, 2.1) * violet * (0.35 + 1.8 * violet);
    // kleines Ringloch mit Strahl
    vec3 q = frame(d, toward(52.0, 27.0));
    if (q.z > 0.0) {
        q.xy = turn(-0.35) * q.xy / size;
        float r = length(q.xy);
        float inside = 1.0 - smoothstep(0.018, 0.022, r);
        col = mix(col, vec3(0.0), inside);
        col += vec3(1.5, 1.4, 1.25) * 2.4 * exp(-pow((r - 0.03) / 0.0065, 2.0)) + vec3(1.0, 0.7, 0.45) * 0.3 * exp(-abs(r - 0.03) * 60.0);
        col += vec3(1.5, 0.85, 0.5) * exp(-pow(q.y / 0.0016, 2.0)) * exp(-abs(q.x) * 14.0) * step(0.03, r) * 1.5;
    }
    return col * smoothstep(-0.12, 0.1, d.y);
}

vec3 halloween(vec3 d, float size, float time) {
    float up = d.y;
    float smoke = fbm(d * vec3(2.2, 7.0, 2.2) + vec3(time * 0.012, 0.0, 0.0));
    vec3 col = mix(vec3(0.95, 0.24, 0.035), vec3(0.17, 0.05, 0.26), smoothstep(0.1, 0.42, up + (smoke - 0.5) * 0.26));
    col = mix(col, vec3(0.012, 0.008, 0.035), smoothstep(0.35, 0.95, up));
    col *= smoothstep(-0.08, 0.17, up) * (0.62 + 0.62 * smoke);
    vec3 q = frame(d, toward(210.0, 20.0));
    float r = length(q.xy) / (0.13 * size);
    if (q.z > 0.0) {
        float craters = fbm(vec3(q.xy / size * 26.0, 4.0));
        vec3 moon = vec3(2.1, 1.15, 0.5) * (0.42 + 0.95 * smoothstep(0.3, 0.72, craters)) * (1.0 - 0.3 * r * r);
        col = mix(col, moon, 1.0 - smoothstep(0.96, 1.02, r));
        col += vec3(1.0, 0.3, 0.12) * 0.75 * exp(-max(r - 1.0, 0.0) * 1.5) * step(1.0, r);
    }
    return col * 1.25;
}


// Heller Tag mit Nordlicht: weißer Horizont, Türkis, tiefes Blau; weiche helle Bänder. raw(10) = Licht, raw(11) = Tiefe
vec3 auroraDay(vec3 d, float size, float time) {
    float up = max(d.y, 0.0);
    vec3 light = raw(10), deep = raw(11), white = mix(light, vec3(1.0), 0.86);
    vec3 col = mix(white, light, smoothstep(0.02, 0.2, up));
    col = mix(col, mix(light, deep, 0.7), smoothstep(0.12, 0.42, up));
    col = mix(col, deep, smoothstep(0.38, 0.95, up));
    vec2 p = d.xz / (up + 0.3) * 0.62 / size;
    vec2 warp = vec2(noise(p * 0.8 + time * 0.022), noise(p * 0.8 + vec2(7.3, 2.1) - time * 0.018));
    p += (warp - 0.5) * 2.4;
    float n = noise(p * 0.75 + vec2(time * 0.02, 3.0)), m = noise(p * 1.5 + vec2(9.0, time * 0.026));
    float wide = smoothstep(0.35, 1.0, 1.0 - abs(n * 2.0 - 1.0)) * smoothstep(0.2, 0.75, noise(p * 0.5 + 11.0));
    float thin = pow(1.0 - abs(m * 2.0 - 1.0), 5.0) * (0.35 + 0.65 * wide);
    col = mix(col, mix(light, vec3(1.0), 0.25), clamp(wide * 0.62, 0.0, 1.0));
    col = mix(col, white, clamp(wide * wide * 0.55 + thin * 0.4, 0.0, 1.0));
    return -log(1.0 - min(col, vec3(0.985))) / 1.35; // develop macht daraus wieder genau diese Farbe
}

float smoke(vec2 p) {
    float sum = 0.0, part = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += part * noise(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 7.1;
        part *= 0.5;
    }
    return sum / 0.9375;
}

// Blitz: alle paar Sekunden einer an zufälliger Stelle, mit Nachzucken. x = Stärke, y = Himmelsrichtung, z = Zufallszahl des Einschlags
vec3 strike(float time) {
    float cell = floor(time / 4.2), t = time - cell * 4.2 - 2.6 * hash(vec2(cell, 3.7));
    float power = t < 0.0 ? 0.0 : exp(-t * 6.0) + (t > 0.17 ? 0.8 * exp(-(t - 0.17) * 9.0) : 0.0);
    return vec3((int(raw(8).b * 255.0 + 0.5) & 4) != 0 ? power : 0.0, 360.0 * hash(vec2(cell, 9.1)), hash(vec2(cell, 27.3)) * 50.0);
}

// Ziehender Himmel: verwehter Rauch auf einer Ebene über dem Kopf, zum Horizont in Streifen gezogen. kind: 0 Gewitter, 1 Blut, 2 Sakura, 3 Jade
vec3 flow(vec3 d, float size, float time, int kind) {
    vec3 dark = vec3(0.036, 0.047, 0.074), middle = vec3(0.165, 0.207, 0.295), light = vec3(0.370, 0.430, 0.550), edge = vec3(0.071, 0.094, 0.137), flash = vec3(0.42, 0.46, 0.95);
    if (kind == 1) { dark = vec3(0.040, 0.008, 0.014); middle = vec3(0.235, 0.040, 0.050); light = vec3(0.560, 0.150, 0.110); edge = vec3(0.122, 0.039, 0.051); flash = vec3(0.95, 0.35, 0.25); }
    if (kind == 2) { dark = vec3(0.150, 0.070, 0.150); middle = vec3(0.520, 0.260, 0.400); light = vec3(0.960, 0.680, 0.780); edge = vec3(0.290, 0.165, 0.239); flash = vec3(0.95, 0.65, 0.85); }
    if (kind == 3) { dark = vec3(0.010, 0.040, 0.045); middle = vec3(0.030, 0.200, 0.170); light = vec3(0.260, 0.560, 0.430); edge = vec3(0.039, 0.122, 0.110); flash = vec3(0.35, 0.95, 0.75); }
    float t = time * 0.055;
    vec2 p = d.xz / (max(d.y, 0.0) + 0.15) * 0.92 / size + vec2(t, 0.35 * t);
    vec2 bend = vec2(smoke(p * 1.1 + vec2(0.6 * t, 0.0)), smoke(p * 1.25 + vec2(5.2, 1.3) - 0.5 * t)) - 0.5;
    vec2 q = p + bend * 2.3;
    float body = smoothstep(0.30, 0.68, smoke(q * 1.3 + 0.4 * t)), wisp = smoothstep(0.46, 0.76, smoke(q * vec2(3.4, 2.4) + vec2(3.1, 7.7) - 0.6 * t));
    vec3 col = mix(mix(dark, middle, body), light, wisp * (0.25 + 0.6 * body));
    col *= mix(0.42, 1.0, smoothstep(0.28, 0.56, smoke(p * 0.55 - 0.3 * t + 11.0)));
    vec3 bolt = strike(time);
    col += flash * bolt.x * exp(-3.2 * (1.0 - dot(d, toward(bolt.y, 16.0)))) * (0.12 + 0.65 * body + 0.35 * wisp);
    col = mix(edge, col, smoothstep(-0.01, 0.17, d.y));
    return -log(1.0 - min(col, vec3(0.985))) / 1.35; // develop macht daraus wieder genau diese Farbe
}

float zigzag(float y, float seed) {
    float at = floor(y);
    return mix(hash(vec2(at, seed)), hash(vec2(at + 1.0, seed)), y - at) - 0.5;
}

float boltPath(float y, float seed) {
    return zigzag(y * 8.0, seed) * 0.17 + zigzag(y * 27.0, seed + 1.0) * 0.045 + zigzag(y * 80.0, seed + 2.0) * 0.014;
}

// Der Blitz selbst: gezackter Hauptast mit zwei Seitenästen; pixel = Breite eines Bildpunkts
float bolt(vec3 d, float time, float pixel) {
    vec3 s = strike(time);
    if (s.x < 0.01) return 0.0;
    vec3 q = frame(d, toward(s.y, 0.0));
    float top = 0.40 + 0.2 * fract(s.z);
    if (q.z <= 0.0 || q.y > top || q.y < -0.05) return 0.0;
    float wide = max(0.0016, 0.8 * pixel), off = abs(q.x - boltPath(q.y, s.z));
    float sum = exp(-off * off / (wide * wide)) * 1.6 + 0.30 * exp(-off * 55.0);
    for (int i = 0; i < 2; i++) {
        float from = top * (0.45 + 0.3 * float(i)), down = from - q.y, length = 0.13 + 0.05 * float(i);
        if (down < 0.0 || down > length) continue;
        off = abs(q.x - boltPath(from, s.z) - down * (i == 0 ? 0.85 : -0.7) - boltPath(q.y + 3.0, s.z + 5.0) * 0.35 * min(1.0, down * 20.0));
        sum += (1.0 - down / length) * (exp(-off * off / (wide * wide)) * 0.9 + 0.12 * exp(-off * 70.0));
    }
    return sum * min(1.0, s.x) * smoothstep(top, top - 0.08, q.y);
}

vec3 skyRay(vec2 uv) {
    vec2 ndc = uv * 2.0 - 1.0;
    return normalize(vec3(axis(0), axis(1), axis(2)) + ndc.x * vec3(axis(3), axis(4), axis(5)) + ndc.y * vec3(axis(6), axis(7), axis(8)));
}

int skyMode() { return int(raw(0).b * 255.0 + 0.5); }
float skyShare(int i) { return raw(i).b * 255.0 / 100.0; }

float skyTime() {
    vec3 t = raw(9) * 255.0;
    return (t.r * 65536.0 + t.g * 256.0 + t.b) / 16777215.0 * 10800.0;
}

// Licht über 1 wird zu Farbe: Wahlfarben, Helligkeit, weiche Sättigung, Kontrast
vec3 develop(vec3 sky) {
    if ((int(raw(8).b * 255.0 + 0.5) & 1) != 0) { // eigene Farben: dunkle Stellen zweite, helle erste Farbe; ganz Helles bleibt weiß
        float l = max(sky.r, max(sky.g, sky.b));
        sky = l * mix(mix(raw(11), raw(10), smoothstep(0.1, 0.7, l)), vec3(1.0), smoothstep(1.2, 3.0, l));
    }
    float contrast = 0.5 + skyShare(2);
    sky = 1.0 - exp(-max(vec3(0.0), sky) * skyShare(1) * 1.35);
    return abs(contrast - 1.0) > 0.005 ? pow(sky, vec3(contrast)) : sky;
}
