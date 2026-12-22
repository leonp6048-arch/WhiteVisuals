#version 330

// Bloom, Schritt 2: Gauß in einer Richtung (die andere macht der Zwilling)
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float sigma = 2.0 + texelFetch(ParamsSampler, ivec2(0, 0), 0).b * 11.0;
    vec2 direction = vec2(1.0, 0.0) / vec2(textureSize(InSampler, 0));
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = -20; i <= 20; i++) {
        float at = float(i) * sigma / 8.0;
        float weight = exp(-0.5 * at * at / (sigma * sigma)) + 0.6 * exp(-2.0 * at * at / (sigma * sigma)); // weiter Schein und heller Kern
        sum += texture(InSampler, texCoord + direction * at).rgb * weight;
        total += weight;
    }
    fragColor = vec4(sum / total, 1.0);
}
