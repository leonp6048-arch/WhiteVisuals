#version 330

// Lava-Flimmern rund um das Ziel: die Luft wellt sich wie über Lava, nach oben stärker (Hitze steigt), Rand weich.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float decode(vec3 v) {
    return (v.r * 255.0 * 256.0 + v.g * 255.0) / 65535.0;
}

void main() {
    vec2 centre = vec2(decode(texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb), decode(texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb));
    vec3 setup = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb; // Stärke, Radius (Anteil der Bildhöhe), Seitenverhältnis/4
    float time = decode(texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb) * 60.0;
    float strength = setup.r, radius = max(setup.g, 0.001);
    vec2 d = (texCoord - centre) * vec2(setup.b * 4.0, 1.0);
    float r = length(d);
    float mask = 1.0 - smoothstep(radius * 0.35, radius, r);
    mask *= 0.55 + 0.45 * smoothstep(-radius, radius * 0.6, d.y); // oberhalb der Mitte stärker
    if (mask <= 0.001) {
        fragColor = texture(InSampler, texCoord);
        return;
    }
    // aufsteigende Wellen wie über Lava: zwei Frequenzen, leicht verwirbelt
    vec2 p = d / radius;
    vec2 wobble = vec2(
        sin(p.y * 14.0 - time * 7.0 + sin(p.x * 9.0 + time * 2.3) * 1.4) + 0.45 * sin(p.y * 31.0 - time * 11.0),
        cos(p.x * 12.0 + time * 5.0) * 0.6 + 0.4 * sin(p.y * 22.0 - time * 9.0));
    vec2 uv = texCoord + wobble * 0.006 * strength * mask;
    vec3 color = texture(InSampler, uv).rgb;
    fragColor = vec4(color, 1.0);
}
