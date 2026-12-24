#version 330

// Maske ausweiten, erst waagerecht, dann senkrecht. Rot: Reichweite des Leuchtrands; Grün: zusätzlich die Flammen darüber.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D ScreenSampler; // nur für das Seitenverhältnis des Bildes

layout(std140) uniform SpreadConfig {
    vec2 Axis;
};

out vec4 fragColor;

#moj_import <whitevisuals:reach.glsl>

void main() {
    vec2 screen = vec2(textureSize(ScreenSampler, 0));
    float aspect = screen.x / screen.y;
    float wide = max(softRadius(1), softRadius(2)); // Anteil der Bildhöhe
    ivec2 reach = ivec2(ceil(wide / aspect * 192.0), ceil(wide * 108.0)) + 1;
    int style = int(texelFetch(ParamsSampler, ivec2(3, 0), 0).g * 255.0 + 0.5);
    vec3 tip = texelFetch(ParamsSampler, ivec2(8, 0), 0).rgb;
    vec3 far = fireReach(style, bodyWidth(), texelFetch(ParamsSampler, ivec2(5, 0), 0).g, bodyRise() / bodyScale(),
        texelFetch(ParamsSampler, ivec2(7, 0), 0).gb * 2.0 - 1.0, tip.rg * 2.0 - 1.0, tip.b) * bodyScale();
    int side = reach.x + int(ceil(far.x / aspect * 192.0));
    int below = reach.y + int(ceil(far.y * 108.0)) + 1, above = reach.y + int(ceil(far.z * 108.0));

    ivec2 cell = ivec2(gl_FragCoord.xy), last = ivec2(191, 107);
    vec2 found = vec2(0.0);
    if (Axis.x > 0.5) {
        for (int d = -side; d <= side; d++) {
            float v = texelFetch(InSampler, clamp(cell + ivec2(d, 0), ivec2(0), last), 0).r;
            if (abs(d) <= reach.x) found.r = max(found.r, v);
            found.g = max(found.g, v);
        }
    } else {
        for (int d = -below; d <= above; d++) {
            vec2 v = texelFetch(InSampler, clamp(cell + ivec2(0, d), ivec2(0), last), 0).rg;
            if (abs(d) <= reach.y) found.r = max(found.r, v.r);
            found.g = max(found.g, v.g);
        }
    }
    fragColor = vec4(found, 0.0, 1.0);
}
