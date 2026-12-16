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

void main() {
    vec2 res = vec2(textureSize(InSampler, 0)), p = vec2(texCoord.x, 1.0 - texCoord.y) * res;
    vec3 last = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb * 255.0;
    vec2 corner = vec2(read16(0) * 3.0 - 1.0, read16(1)) * res, size = vec2(read16(2), read16(3)) * res;
    float pitch = read16(4) * res.x, barWidth = read16(5) * res.x, count = round(last.r), radius = last.g;
    float index = pitch > 0.0 ? clamp(floor((p.x - corner.x + (pitch - size.x) * 0.5) / pitch), 0.0, count - 1.0) : 0.0;
    float d = card(p, corner + vec2(index * pitch, 0.0), size, radius);
    if (barWidth > 0.0) {
        float middle = corner.x + ((count - 1.0) * pitch + size.x) * 0.5;
        // unten drei Pillen: Suche in der Mitte (74 von 312), links und rechts je eine (112 von 312), dazwischen 7 frei
        float top = read16(6) * res.y, high = texelFetch(ParamsSampler, ivec2(5, 0), 0).b * 255.0, off = abs(p.x - middle);
        d = min(d, card(vec2(off, p.y), vec2(-barWidth * 37.0 / 312.0, top), vec2(barWidth * 74.0 / 312.0, high), radius));
        d = min(d, card(vec2(off, p.y), vec2(barWidth * 44.0 / 312.0, top), vec2(barWidth * 112.0 / 312.0, high), radius));
    }
    float appear = last.b / 255.0;
    vec3 base = texture(InSampler, texCoord).rgb;
    base *= 1.0 - 0.38 * appear * exp(-max(d, 0.0) / (radius * 0.7));
    // Mattes Glas: entsättigt, kaum milchig, feines Korn
    vec3 glass = texture(BlurSampler, texCoord).rgb;
    glass = mix(vec3(dot(glass, vec3(0.299, 0.587, 0.114))), glass, 0.82);
    glass = mix(glass, vec3(0.42, 0.42, 0.47), 0.07);
    float grain = hash(floor(p)) * 0.6 + hash(floor(p / 2.0) + 71.0) * 0.4 - 0.5;
    glass += grain * 0.05;
    fragColor = vec4(mix(base, glass, clamp(0.5 - d, 0.0, 1.0) * appear), 1.0);
}
