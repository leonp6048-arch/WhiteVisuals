#version 330

// Deckung der Ego-Hand in 640x360: Anteil der Hand je Zelle, Grundlage für alle weichen Ränder
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

out vec4 fragColor;

void main() {
    float limit = texelFetch(ParamsSampler, ivec2(4, 0), 0).r > 0.5 ? 0.62 : 0.99999;
    vec2 size = vec2(textureSize(InDepthSampler, 0));
    float sum = 0.0;
    for (int i = 0; i < 9; i++) {
        vec2 at = (gl_FragCoord.xy + (vec2(float(i % 3), float(i / 3)) - 1.0) / 3.0) / vec2(640.0, 360.0);
        sum += texelFetch(InDepthSampler, ivec2(at * size), 0).r < limit ? 1.0 : 0.0;
    }
    fragColor = vec4(sum / 9.0);
}
