#version 330

// Fog Blur, Schritt 3: unscharfe Ferne über das scharfe Bild
uniform sampler2D InSampler;
uniform sampler2D SoftSampler;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:fogblur.glsl>

void main() {
    vec4 base = texture(InSampler, texCoord), soft = texture(SoftSampler, texCoord);
    float share = smoothstep(0.0, 0.3, blurShare(texCoord)) * smoothstep(0.0, 0.1, soft.a);
    fragColor = vec4(mix(base.rgb, soft.rgb / max(soft.a, 0.001), share), base.a);
}
