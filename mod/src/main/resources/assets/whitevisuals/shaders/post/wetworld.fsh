#version 330

// Nasse Welt: nach oben zeigende Flächen werden dunkler und spiegeln die Umgebung (Bildschirm-Spiegelung),
// bei Regen kräuseln Tropfen die Spiegelung.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float far, near = 0.05, tanY, aspect;
bool pack; // Shaderpack: die Hand steckt schon in Bild und Tiefe (0,5…0,6)

float linearAt(vec2 uv) {
    float d = texture(InDepthSampler, uv).r;
    if (d >= 1.0 || (pack && d < 0.62)) return far; // Hand und Gegenstand sind weder Boden noch Spiegelbild
    float z = d * 2.0 - 1.0;
    return (2.0 * near * far) / (far + near - z * (far - near));
}

vec3 viewPos(vec2 uv, float l) {
    vec2 ndc = uv * 2.0 - 1.0;
    return vec3(ndc.x * tanY * aspect * l, ndc.y * tanY * l, -l);
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 s1 = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb; // Spiegelung, Nässe (Abdunkeln), Weichheit
    vec3 s2 = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb; // Wasser-Aktivität, Regen (0/1), Verzerrung
    vec3 up = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb * 2.0 - 1.0; // Welt-oben im Blickraum
    vec3 proj = texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb; // Far (×4096), tan halbes Sichtfeld (×2), Seitenverhältnis (×4)
    vec3 clock = texelFetch(ParamsSampler, ivec2(4, 0), 0).rgb;
    float time = (clock.r * 255.0 * 256.0 + clock.g * 255.0) / 65535.0 * 60.0;
    far = max(16.0, proj.r * 4096.0);
    tanY = proj.g * 2.0;
    aspect = proj.b * 4.0;

    pack = texelFetch(ParamsSampler, ivec2(5, 0), 0).g > 0.5;
    float l = linearAt(texCoord);
    if (l >= far * 0.98 || l > 96.0) {
        fragColor = base;
        return;
    }
    vec3 p = viewPos(texCoord, l);
    // Normale aus dem Nachbarn mit dem kleineren Tiefensprung je Richtung: an Kanten (Regentropfen, Blockränder) kein Rauschen
    vec2 texel = 1.0 / vec2(textureSize(InDepthSampler, 0));
    vec3 pr = viewPos(texCoord + vec2(texel.x, 0.0), linearAt(texCoord + vec2(texel.x, 0.0)));
    vec3 pl = viewPos(texCoord - vec2(texel.x, 0.0), linearAt(texCoord - vec2(texel.x, 0.0)));
    vec3 pu = viewPos(texCoord + vec2(0.0, texel.y), linearAt(texCoord + vec2(0.0, texel.y)));
    vec3 pd = viewPos(texCoord - vec2(0.0, texel.y), linearAt(texCoord - vec2(0.0, texel.y)));
    vec3 dx = abs(pr.z - p.z) < abs(p.z - pl.z) ? pr - p : p - pl;
    vec3 dy = abs(pu.z - p.z) < abs(p.z - pd.z) ? pu - p : p - pd;
    vec3 n = normalize(cross(dx, dy));
    if (dot(n, -p) < 0.0) n = -n;
    float facing = dot(n, normalize(up));
    // dünnes Ding vor dem Boden (Regentropfen): Effekt wie beim Boden daneben, sonst bleibt es als dunkler Punkt stehen
    vec2 wide = vec2(texel.x * 3.0, 0.0);
    vec3 fr = viewPos(texCoord + wide, linearAt(texCoord + wide)), fl = viewPos(texCoord - wide, linearAt(texCoord - wide));
    if (facing < 0.9 && -fr.z - l > 1.0 && -fl.z - l > 1.0) {
        p = -fr.z > -fl.z ? fl : fr;
        l = -p.z;
        facing = 1.0;
    }
    if (facing < 0.9) {
        fragColor = base;
        return;
    }
    n = normalize(up);
    // Tropfen-Kräuseln: kleine Ringe, die über die Fläche wandern (nur bei Regen kräftig)
    float ripple = s2.r * (0.25 + s2.g * 0.75);
    if (ripple > 0.01) {
        vec2 cell = floor(p.xz * 3.0), f = fract(p.xz * 3.0) - 0.5;
        float t = fract(time * 0.9 + hash(cell));
        float ring = sin((length(f) - t * 0.6) * 40.0) * (1.0 - t) * smoothstep(0.5, 0.0, length(f));
        n = normalize(n + vec3(f.x, 0.0, f.y) * ring * 0.08 * ripple * s2.b * 4.0);
    }
    vec3 dir = reflect(normalize(p), n);
    vec3 hit = vec3(0.0);
    float found = 0.0;
    vec3 march = p;
    float stepLen = 0.25 + l * 0.02;
    int steps = int(texelFetch(ParamsSampler, ivec2(5, 0), 0).r * 255.0 + 0.5); // Qualität: Schritte der Spiegelung
    for (int i = 0; i < 48; i++) {
        if (i >= steps) break;
        march += dir * stepLen;
        stepLen *= 1.0 + 5.0 / float(max(steps, 8));
        if (march.z >= -near) break;
        vec2 uv = vec2(march.x / (-march.z * tanY * aspect), march.y / (-march.z * tanY)) * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) { // aus dem Bild: oben ist meist Himmel
            vec2 edgeUv = clamp(uv, vec2(0.002), vec2(0.998));
            if (!(pack && texture(InDepthSampler, edgeUv).r < 0.62) && dir.y > 0.0 && linearAt(edgeUv) >= far * 0.98) {
                hit = texture(InSampler, edgeUv).rgb;
                found = 0.6;
            }
            break;
        }
        if (pack && texture(InDepthSampler, uv).r < 0.62) break; // hinter der Hand ist nichts bekannt: lieber keine Spiegelung
        float scene = linearAt(uv);
        if (scene >= far * 0.98 && i > 2) { // Strahl trifft den Himmel: der spiegelt sich
            hit = texture(InSampler, uv).rgb;
            found = 0.85 * smoothstep(0.0, 0.12, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)));
            break;
        }
        if (-march.z > scene && -march.z - scene < stepLen * 2.0 + 0.5) {
            // dünne Treffer (Regentropfen, mit Shaderpack im Tiefenpuffer) überspringen: daneben liegt etwas viel Ferneres
            float px = 3.0 / float(textureSize(InDepthSampler, 0).x);
            if (min(linearAt(uv + vec2(px, 0.0)), linearAt(uv - vec2(px, 0.0))) - scene > 1.5) continue;
            float edge = smoothstep(0.0, 0.12, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)));
            hit = texture(InSampler, uv + (hash(uv * 900.0) - 0.5) * s1.b * 0.006).rgb;
            found = edge;
            break;
        }
    }
    float fresnel = 0.25 + 0.75 * pow(1.0 - max(0.0, dot(normalize(-p), n)), 3.0);
    vec3 dark = base.rgb * (1.0 - s1.g * 0.45);
    vec3 color = mix(dark, hit, found * fresnel * s1.r);
    fragColor = vec4(color, base.a);
}
