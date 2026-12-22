#version 330

// Maske ausweiten, erst waagerecht, dann senkrecht. Rot: Reichweite von Rand und Leuchten; Grün: zusätzlich Aura/Feuer.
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
    int mode = int(texelFetch(ParamsSampler, ivec2(2, 0), 0).r * 255.0 + 0.5);
    float aspect = screen.x / screen.y, wide = softRadius(0);
    ivec2 reach = ivec2(ceil(wide / aspect * 192.0), ceil(wide * 108.0)) + 1;
    ivec2 side = reach;
    int below = reach.y, above = reach.y;
    if (mode == 3 || mode == 7) { // Flammen, Schleier und Rauch steigen auf und wehen zur Seite
        side.x += int(ceil(0.32 / aspect * 192.0));
        below += int(ceil(handRise() * 1.35 * 108.0)) + 1;
        above += int(ceil(0.06 * 108.0));
    }

    ivec2 cell = ivec2(gl_FragCoord.xy), last = ivec2(191, 107);
    vec2 found = vec2(0.0);
    if (Axis.x > 0.5) {
        for (int d = -side.x; d <= side.x; d++) {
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
