#version 330

// Modulmenü: die Welt ist nur hinter den Karten unscharf, außen liegt ein weicher Schatten. Karten stehen nebeneinander im festen Schritt.
uniform sampler2D InSampler;
uniform sampler2D BlurSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float read16(int index) {
    vec3 c = texelFetch(ParamsSampler, ivec2(index, 0), 0).rgb;
    return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0;
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

// Abstand zu einem Rechteck mit runden Ecken, innen negativ
float card(vec2 p, vec2 corner, vec2 size, float radius) {
    vec2 d = abs(p - corner - size * 0.5) - size * 0.5 + radius;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
}

// Fließende Seide: mehrfach verbogene Wellen, nur die Kämme der Falten sind hell. phase läuft in zehn Minuten einmal 0 … 2π, die Tempi sind ganzzahlig: kein Sprung. Dieselbe Formel zeichnet die Kacheln in MenuScreen.swatch
float silk(vec2 p, float phase) {
    vec2 q = mat2(0.82, 0.57, -0.57, 0.82) * p * 2.0;
    for (int i = 1; i < 5; i++) {
        float f = float(i);
        q.x += 0.7 / f * sin(f * 1.35 * q.y + phase * (7.0 + 3.0 * f) + f * 1.7);
        q.y += 0.5 / f * cos(f * 1.15 * q.x - phase * (5.0 + 4.0 * f) + f * 2.3);
    }
    float wave = 0.5 + 0.5 * sin(q.x * 1.6 + q.y * 4.2), fold = smoothstep(0.25, 1.0, wave);
    return fold * fold * (0.62 + 0.38 * sin(q.x * 1.7 - q.y * 1.3)) + 0.06 * smoothstep(0.93, 1.0, wave);
}

void main() {
    vec2 res = vec2(textureSize(InSampler, 0)), p = vec2(texCoord.x, 1.0 - texCoord.y) * res;
    vec3 last = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb * 255.0;
    vec2 corner = vec2(read16(0) * 3.0 - 1.0, read16(1)) * res, size = vec2(read16(2), read16(3)) * res;
    float pitch = read16(4) * res.x, barWidth = read16(5) * res.x, count = round(last.r), radius = last.g;
    float index = pitch > 0.0 ? clamp(floor((p.x - corner.x + (pitch - size.x) * 0.5) / pitch), 0.0, count - 1.0) : 0.0;
    float d = card(p, corner + vec2(index * pitch, 0.0), size, radius);
    if (barWidth > 0.0) {
        float middle = corner.x + ((count - 1.0) * pitch + size.x) * 0.5;
        // unten drei Pillen: Symbole (58 von 248), Suche (118) und Symbole (58), dazwischen 7 frei
        float top = read16(6) * res.y, high = texelFetch(ParamsSampler, ivec2(5, 0), 0).b * 255.0, unit = barWidth / 248.0, left = middle - barWidth * 0.5;
        d = min(d, card(p, vec2(left, top), vec2(58.0 * unit, high), radius));
        d = min(d, card(p, vec2(left + 65.0 * unit, top), vec2(118.0 * unit, high), radius));
        d = min(d, card(p, vec2(left + 190.0 * unit, top), vec2(58.0 * unit, high), radius));
    }
    float appear = last.b / 255.0;
    vec3 base = texture(InSampler, texCoord).rgb;
    bool bright = texelFetch(ParamsSampler, ivec2(1, 0), 0).b > 0.5;
    float shadow = appear * exp(-max(d, 0.0) / (radius * 0.7));
    // Heller Modus: rosa Schein statt dunklem Schatten
    base = bright ? mix(base, vec3(0.97, 0.80, 0.87), 0.45 * shadow) : base * (1.0 - 0.38 * shadow);
    // Mattes Glas: entsättigt, kaum milchig, feines Korn
    vec3 glass = texture(BlurSampler, texCoord).rgb;
    glass = mix(vec3(dot(glass, vec3(0.299, 0.587, 0.114))), glass, 0.82);
    glass = mix(glass, vec3(0.42, 0.42, 0.47), 0.07);
    if (texelFetch(ParamsSampler, ivec2(0, 0), 0).b > 0.5) { // Aufbau „Flüssig“: Seide in der gewählten Farbe statt der Welt
        vec3 tone = texelFetch(ParamsSampler, ivec2(9, 0), 0).rgb;
        float light = silk((p - corner - size * 0.5) / size.y, read16(8) * 6.2831853);
        glass = mix(bright ? glass * 0.06 + vec3(0.93, 0.86, 0.89) : glass * 0.10 + vec3(0.012, 0.013, 0.017), tone, clamp(light, 0.0, 1.0) * 0.86);
    }
    float grain = hash(floor(p)) * 0.6 + hash(floor(p / 2.0) + 71.0) * 0.4 - 0.5;
    glass += grain * 0.05;
    fragColor = vec4(mix(base, glass, clamp(0.5 - d, 0.0, 1.0) * appear), 1.0);
}
