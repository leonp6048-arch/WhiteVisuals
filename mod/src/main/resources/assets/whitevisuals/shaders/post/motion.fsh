#version 330

// Bewegungsunschärfe: das neue Bild wird mit den vorigen gemischt.
uniform sampler2D InSampler;
uniform sampler2D PrevSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float keep = texelFetch(ParamsSampler, ivec2(0, 0), 0).r * 0.92;
    vec4 now = texture(InSampler, texCoord);
    vec4 before = texture(PrevSampler, texCoord);
    fragColor = vec4(mix(now.rgb, before.rgb, keep), now.a);
}
