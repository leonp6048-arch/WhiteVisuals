#version 330

// Auswahlrad: Ring aus Feldern mit runden Ecken. Dahinter ist die Welt unscharf und dunkel (heller Modus: rosa Milchglas), außen und innen liegt ein weicher Schatten.
uniform sampler2D InSampler;
uniform sampler2D BlurSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

vec3 raw(int i) { return texelFetch(ParamsSampler, ivec2(i, 0), 0).rgb; }
float read16(int i) { vec3 c = raw(i); return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0; }

void main() {
    vec2 res = vec2(textureSize(InSampler, 0)), p = vec2(texCoord.x, 1.0 - texCoord.y) * res - vec2(read16(0), read16(1)) * res;
    vec3 base = texture(InSampler, texCoord).rgb;
    float outer = read16(2) * res.y, inner = read16(3) * res.y, count = max(1.0, round(raw(1).b * 255.0)), appear = raw(2).b;
    bool bright = raw(0).b > 0.5;
    float part = 6.2831853 / count, angle = mod(atan(p.x, -p.y) + 6.2831853, 6.2831853), index = min(floor(angle / part), count - 1.0);
    float glow = raw(4 + int(min(index, 31.0))).r, turned = angle - (index + 0.5) * part;
    // Feld in seiner eigenen Lage (Mitte oben), das gewählte rückt nach außen
    vec2 q = length(p) * vec2(sin(turned), cos(turned)) - vec2(0.0, 0.05 * outer * glow);
    float r = length(q), gap = 0.022 * outer, side = r * sin(abs(atan(q.x, q.y)) - 0.5 * part) + gap;
    float radius = min(0.1 * outer, 0.45 * (inner * sin(min(0.5 * part, 1.5707963)) - gap));
    vec2 corner = vec2(abs(r - 0.5 * (inner + outer)) - 0.5 * (outer - inner), side) + radius;
    float d = length(max(corner, 0.0)) + min(max(corner.x, corner.y), 0.0) - radius;
    float shadow = appear * exp(-max(d, 0.0) / (0.075 * outer));
    base = bright ? mix(base, vec3(0.97, 0.80, 0.87), 0.40 * shadow) : base * (1.0 - 0.36 * shadow);
    vec3 glass = texture(BlurSampler, texCoord).rgb;
    glass = bright ? mix(glass, mix(vec3(0.99, 0.945, 0.965), vec3(0.965, 0.745, 0.820), glow), 0.84)
        : glass * mix(0.20, 0.24, glow) + mix(vec3(0.052, 0.053, 0.057), vec3(0.108, 0.112, 0.120), glow);
    fragColor = vec4(mix(base, glass, clamp(0.5 - d, 0.0, 1.0) * appear), 1.0);
}
