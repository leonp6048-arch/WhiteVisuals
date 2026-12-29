#version 330

// Ergebnis der Hand-Effekte zurück ins Bild, nur ihr Bereich: der Rest ist unverändert und kostet so nichts
uniform sampler2D InSampler;
uniform sampler2D NearSampler;
uniform sampler2D FirstSampler;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:handarea.glsl>

void main() {
    if (!handArea(NearSampler, texCoord) && !handArea(FirstSampler, texCoord)) discard;
    fragColor = texture(InSampler, texCoord);
}
