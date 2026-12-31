#version 330

// Farbkorrektur: Belichtung, Kontrast, Sättigung, Lebendigkeit, Gamma, Temperatur, Tönung, Schärfe und Vignette; Stärke mischt mit dem Original
uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:colorgrade.glsl>

void main() {
    vec4 base = texture(InSampler, texCoord);
    fragColor = vec4(colorgrade(base.rgb, texCoord, true), base.a);
}
