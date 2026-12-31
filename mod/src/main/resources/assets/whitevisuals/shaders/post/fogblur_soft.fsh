#version 330

// Fog Blur, Schritt 2: weichzeichnen, erst waagerecht, dann senkrecht; weiter weg mit größerem Radius
uniform sampler2D InSampler;

layout(std140) uniform BlurConfig {
    vec2 Axis;
};

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:fogblur.glsl>

void main() {
    float radius = (0.15 + 0.85 * blurShare(texCoord)) * (0.003 + 0.025 * blurStrength()); // Anteil der Bildhöhe
    vec2 size = vec2(textureSize(InDepthSampler, 0)), go = Axis * vec2(size.y / size.x, 1.0) * radius / 10.0;
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int i = -10; i <= 10; i++) {
        float x = float(i) / 10.0, weight = exp(-x * x * 3.0);
        sum += texture(InSampler, texCoord + go * float(i)) * weight;
        total += weight;
    }
    fragColor = sum / total;
}
