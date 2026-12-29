#version 330

// Neuen Himmel zurück ins Bild: nur wo Himmel ist, die Welt davor bleibt unberührt
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    if (texture(InDepthSampler, texCoord).r < 1.0) discard;
    fragColor = texture(InSampler, texCoord);
}
