#version 330

// Fog Blur, Schritt 1: nur die Ferne, mit ihrem Gewicht vormultipliziert, damit nahe Dinge nicht in die Unschärfe laufen
uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:fogblur.glsl>

void main() {
    float weight = smoothstep(0.0, 0.12, blurShare(texCoord));
    fragColor = vec4(texture(InSampler, texCoord).rgb * weight, weight);
}
