#version 330

// Sprungwelle: eine Druckfront läuft als Kugel vom Sprungpunkt durch die Welt, bricht das Licht in Farbsäume und lässt alles dahinter kurz aufleuchten.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float read16(int index) {
    vec3 c = texelFetch(ParamsSampler, ivec2(index, 0), 0).rgb;
    return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0;
}

void main() {
    vec3 centre = vec3(read16(0), read16(1), read16(2)) * 64.0 - 32.0; // im Blickraum
    float phase = read16(3);
    vec3 proj = texelFetch(ParamsSampler, ivec2(4, 0), 0).rgb; // Far (×4096), tan halbes Sichtfeld (×2), Seitenverhältnis (×4)
    vec3 setup = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb; // Reichweite (×64), Shaderpack
    vec3 tint = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
    float far = max(16.0, proj.r * 4096.0), near = 0.05;
    float depth = texture(InDepthSampler, texCoord).r;
    vec4 base = texture(InSampler, texCoord);
    if (depth >= 1.0 || (setup.g > 0.5 && depth < 0.62)) { // Himmel; mit Shaderpack auch die Hand
        fragColor = base;
        return;
    }
    float l = (2.0 * near * far) / (far + near - (depth * 2.0 - 1.0) * (far - near));
    vec2 ndc = texCoord * 2.0 - 1.0;
    vec3 away = vec3(ndc.x * proj.g * 2.0 * proj.b * 4.0 * l, ndc.y * proj.g * 2.0 * l, -l) - centre;
    float reach = setup.r * 64.0, front = (1.0 - pow(1.0 - phase, 2.0)) * reach, x = length(away) - front;
    float fade = pow(1.0 - phase, 1.4);
    float crest = exp(-x * x * 2.2) * fade;                            // die Front selbst
    float wake = x < 0.0 ? exp(x * 0.3) * fade : exp(-x * 5.0) * fade; // Nachleuchten dahinter
    if (crest + wake < 0.004) {
        fragColor = base;
        return;
    }
    vec2 push = normalize(away.xy + 1e-5) * (crest * 0.03 + wake * 0.006) * (1.0 + 0.35 * sin(x * 7.0));
    vec2 split = push * 0.55;
    vec3 color = vec3(texture(InSampler, texCoord - push - split).r, texture(InSampler, texCoord - push).g, texture(InSampler, texCoord - push + split).b);
    color = mix(color, 1.0 - (1.0 - color) * (1.0 - color), wake * 0.6);  // aufhellen, ohne auszubrennen
    color += mix(tint, vec3(1.0), 0.35) * (crest * 0.5 + wake * 0.15);
    fragColor = vec4(color, 1.0);
}
