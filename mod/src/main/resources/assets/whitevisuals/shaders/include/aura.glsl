// Gemeinsame Aura-Stile für Hand (hand.fsh) und Gestalten (entity_fx.fsh). Alles aus der weichgezeichneten Maske SoftSampler:
// am Umriss 0,5, außen weich gegen 0. Kein Zufall je Bildpunkt, darum keine Körnung und keine Stufen am Rand.
// Vorgaben, die hand.fsh und entity_fx.fsh setzen. Hand: Anker 0, Maßstab 1. Gestalt: ihre Mitte im Bild und ihre Größe,
// dadurch sieht das Feuer an ihr aus wie an der Hand, nur kleiner, und bleibt beim Umsehen an ihr hängen.
vec2 auraAnchor = vec2(0.0);
float auraScale = 1.0;
vec3 auraTune = vec3(0.5, 0.4, 0.0); // Höhe, Tempo
vec2 auraLean = vec2(0.0), auraTip = vec2(0.0); // Luftzug an der Wurzel und an der Spitze
float auraPace = 0.0;

vec2 auraSpace(vec2 uv, float aspect) {
    return (uv - auraAnchor) * vec2(aspect, 1.0) / auraScale;
}

float auraNoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec4 h = fract(sin(vec4(dot(i, vec2(127.1, 311.7)), dot(i + vec2(1.0, 0.0), vec2(127.1, 311.7)),
        dot(i + vec2(0.0, 1.0), vec2(127.1, 311.7)), dot(i + vec2(1.0, 1.0), vec2(127.1, 311.7)))) * 43758.5453);
    return mix(mix(h.x, h.y, f.x), mix(h.z, h.w, f.x), f.y);
}

float auraFbm(vec2 p) {
    return auraNoise(p) * 0.54 + auraNoise(p * 2.03 + 17.3) * 0.29 + auraNoise(p * 4.11 + 5.9) * 0.17;
}

/** Höhenfeld nach oben: 1 an der Gestalt, 0 an der Spitze; der Weg biegt sich mit Luftzug und Bewegung */
float auraRise(vec2 uv, float aspect, float reach, float bendAmount, vec2 lean, vec2 drift) {
    float height = 0.0;
    float sway = auraNoise(auraSpace(uv, aspect) * vec2(3.0, 3.5) - drift) - 0.5;
    for (int i = 0; i < 24; i++) {
        float k = (float(i) + 0.5) / 24.0;
        vec2 at = uv - vec2((sway * bendAmount * k - lean.x * 0.22 * k * k) * auraScale / aspect, k * reach * (1.0 - 0.25 * max(lean.y, 0.0)));
        height = max(height, smoothstep(0.12, 0.62, texture(SoftSampler, at).a) * (1.0 - k));
    }
    return height;
}

/** Farbe und Deckkraft; style: 0 Lichter, 1 Flammen, 2 Klar, 3 Opal, 4 Schleier, 5 Rauch, 6 Seidenfäden */
vec4 aura(int style, vec2 uv, float aspect, float t, float reach, vec2 lean, vec3 outer, vec3 inner) {
    vec2 q = auraSpace(uv, aspect);
    float s = texture(SoftSampler, uv).a;
    float near = clamp(s * 2.0, 0.0, 1.0);
    if (style == 1) { // Flammen: spitze Zungen aus gestrecktem Rauschen, Kern hell
        float d = auraRise(uv, aspect, reach, 0.10, lean, vec2(0.0, t * 1.3));
        float n = auraFbm(vec2(q.x * 13.0 + lean.x * q.y * 3.0, q.y * 5.5 - t * 2.4));
        float fine = auraFbm(vec2(q.x * 27.0, q.y * 10.0 - t * 4.0) + n * 2.0);
        float body = d * 1.3 - (n * 0.95 + fine * 0.3) * (1.35 - d * 0.75) + 0.12 * d;
        float flame = smoothstep(0.0, 0.4, body) * smoothstep(0.0, 0.12, d);
        float heat = clamp(body * 1.25, 0.0, 1.0);
        vec3 color = mix(outer, inner, smoothstep(0.25, 0.8, heat));
        color = mix(color, vec3(1.0), smoothstep(0.8, 1.0, heat) * 0.35);
        return vec4(color, max(flame * (0.55 + 0.4 * heat), near * near * 0.34));
    }
    if (style == 2) { // Klar: ruhiger, gleichmäßiger Saum ohne Bewegung
        float band = smoothstep(0.03, 0.5, s);
        return vec4(mix(outer, inner, smoothstep(0.55, 1.0, band)), band * band * 0.9);
    }
    if (style == 3) { // Opal: schimmernde Bänder laufen um die Gestalt
        vec2 flow = vec2(auraNoise(q * 4.0 + vec2(t * 0.35, 0.0)), auraNoise(q * 4.0 + vec2(9.0, -t * 0.4))) - 0.5;
        float a = texture(SoftSampler, uv + (flow * vec2(0.045 / aspect, 0.045) - vec2(lean.x * 0.02, 0.012)) * auraScale).a;
        float b = texture(SoftSampler, uv - (flow * vec2(0.03 / aspect, 0.06) + vec2(lean.x * 0.04, 0.03)) * auraScale).a;
        float field = max(a, b * 0.85);
        float ribbon = 0.5 + 0.5 * sin(field * 17.0 + auraFbm(q * 5.0 - vec2(0.0, t * 0.5)) * 6.0 - t * 1.3);
        vec3 pearl = 0.5 + 0.5 * cos(6.2831853 * (field * 1.2 + q.y * 0.8 - t * 0.06 + vec3(0.0, 0.33, 0.67)));
        vec3 color = mix(mix(outer, inner, ribbon), pearl, 0.28);
        float alpha = smoothstep(0.03, 0.5, field);
        return vec4(color + 0.12, alpha * (0.42 + 0.5 * ribbon * ribbon));
    }
    if (style == 4) { // Schleier: dünne Stoffbahnen mit weichen Falten steigen auf und werden durchsichtig
        float d = auraRise(uv, aspect, reach * 1.35, 0.17, lean, vec2(t * 0.15, t * 0.55));
        float warp = auraFbm(vec2(q.x * 5.0, q.y * 2.6 - t * 0.55));
        float x = q.x * 34.0 + warp * 9.0 + lean.x * q.y * 4.0;
        float folds = pow(0.5 + 0.5 * sin(x), 2.5) * 0.62 + pow(0.5 + 0.5 * sin(x * 0.53 + 2.0 + t * 0.35), 3.0) * 0.5;
        float veil = smoothstep(0.0, 0.85, d) * (0.16 + folds * 0.72) * (1.0 - 0.35 * warp);
        float hem = near * near * 0.5;
        return vec4(mix(outer, inner, clamp(folds * 0.55 + d * 0.45, 0.0, 1.0)), clamp(veil + hem * (1.0 - veil), 0.0, 0.92));
    }
    if (style == 5) { // Rauch: weiche Schwaden
        float d = auraRise(uv, aspect, reach, 0.16, lean, vec2(0.0, t * 0.7));
        float n = auraFbm(q * vec2(9.0, 7.0) + vec2(auraNoise(q * 6.0 - t * 0.4) * 2.0, -t * 1.1));
        float smoke = smoothstep(0.12, 0.85, d * 1.25 - n * 0.55 * (1.2 - d));
        return vec4(mix(outer, inner, n), max(smoke * 0.8, near * near * 0.4));
    }
    if (style == 6) { // Seidenfäden: durchsichtige Bahnen aus Licht, nur ihre Kanten leuchten; sie steigen auf, wickeln sich umeinander und reißen oben ab
        float d = auraRise(uv, aspect, reach * 1.35, 0.2, lean, vec2(t * 0.12, t * 0.4));
        // der Weg schlängelt sich mit der Höhe; quer dicht, längs gestreckt: lange Strähnen statt Kringel
        float bend = auraFbm(vec2(q.x * 2.2, q.y * 2.6 - t * 0.38)) - 0.5, curl = auraNoise(vec2(q.x * 5.0 + 4.0, q.y * 5.5 - t * 0.7)) - 0.5;
        float x = q.x * 9.0 + bend * 5.5 + curl * 1.1 + lean.x * q.y * 2.5;
        float a = 1.0 - abs(auraNoise(vec2(x, q.y * 0.9 - t * 0.3)) * 2.0 - 1.0), b = 1.0 - abs(auraNoise(vec2(x * 1.7 + 21.0, q.y * 1.2 - t * 0.42)) * 2.0 - 1.0);
        float thread = 0.75 * pow(a, 6.0) + 0.45 * pow(b, 5.0), sheet = 0.5 * a * a * b + 0.12;
        float haze = 0.55 + 0.45 * auraFbm(vec2(q.x * 6.0, q.y * 4.0 - t * 0.6));
        float lift = smoothstep(0.0, 0.7, d);
        float glow = lift * (thread * 0.6 + sheet * 0.45) * haze + pow(near, 3.0) * 0.28;
        return vec4(mix(outer, mix(inner, vec3(1.0), 0.4), clamp(thread * 0.8 + near * 0.2, 0.0, 1.0)), clamp(glow, 0.0, 0.9));
    }
    // Lichter: heller Kern am Umriss, weiter ruhiger Schein, atmet langsam
    float wide = pow(near, 1.35), core = pow(near, 4.5);
    float breath = 0.92 + 0.08 * sin(t * 1.7);
    return vec4(mix(outer, inner, core), clamp(wide * 0.62 + core * 0.38, 0.0, 1.0) * breath);
}
