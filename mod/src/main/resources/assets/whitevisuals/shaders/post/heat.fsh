#version 330

// Hitzeflimmern nahe Lava: das Bild wellt sich wie über heißer Luft und wird weich, die Mitte bleibt ruhiger.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 setup = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    vec3 clock = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
    float amount = setup.r;
    float time = (clock.r * 255.0 * 256.0 + clock.g * 255.0) / 65535.0 * 60.0 * (setup.g > 0.0 ? setup.g * 2.0 : 1.0); // Wirbel-Tempo

    vec2 centred = texCoord - 0.5;
    float edge = 0.45 + 0.55 * smoothstep(0.05, 0.5, length(centred)); // Ränder stärker
    // Höhe: bis wohin im Bild das Flimmern reicht (1 = ganzes Bild, kleiner = nur unten über dem Boden)
    float reach = setup.b > 0.0 ? setup.b : 1.0;
    edge *= 1.0 - smoothstep(reach * 0.9, reach * 0.9 + 0.15, texCoord.y);
    vec2 wobble = vec2(
        sin(texCoord.y * 38.0 + time * 4.1) + 0.5 * sin(texCoord.y * 71.0 - time * 6.3),
        cos(texCoord.x * 29.0 + time * 3.3) + 0.5 * sin(texCoord.x * 53.0 + time * 5.2));
    vec2 uv = texCoord + wobble * 0.0055 * amount * edge;

    // Weichzeichnen: 8 Proben im Kreis
    vec2 size = vec2(textureSize(InSampler, 0));
    float radius = amount * edge * size.y * 0.009;
    vec3 sum = texture(InSampler, uv).rgb;
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 0.7853982 + time;
        sum += texture(InSampler, uv + vec2(cos(a), sin(a)) * radius / size).rgb;
    }
    vec3 color = sum / 9.0;
    color = mix(color, color * vec3(1.06, 0.97, 0.9), amount * 0.6); // leicht warm
    fragColor = vec4(color, 1.0);
}
