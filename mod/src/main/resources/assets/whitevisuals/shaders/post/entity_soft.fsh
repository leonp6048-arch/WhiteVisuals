#version 330

// Deckung der leuchtenden (Kind 2) oder brennenden (Kind 1) Gestalten in 640x360, Farbe vormultipliziert
uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D ParamsSampler;

layout(std140) uniform SoftConfig {
    vec2 Axis;
    float Kind;
};

out vec4 fragColor;

#moj_import <whitevisuals:body.glsl>

void main() {
    vec4 sum = vec4(0.0);
    for (int i = 0; i < 9; i++) {
        vec4 s = body((gl_FragCoord.xy + (vec2(float(i % 3), float(i / 3)) - 1.0) / 3.0) / vec2(640.0, 360.0));
        if (s.a > 0.5 && isFire(s.rgb) == (Kind < 1.5)) sum += s;
    }
    fragColor = sum / 9.0;
}
