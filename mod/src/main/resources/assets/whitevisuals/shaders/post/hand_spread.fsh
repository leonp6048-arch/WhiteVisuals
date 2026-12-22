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

    vec3 tune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
    int style = mode == 3 ? int(tune.b * 255.0 + 0.5) : -1;
    if (classicStyle(style)) { // so weit tastet classic.glsl
        float width = texelFetch(ParamsSampler, ivec2(3, 0), 0).b * 10.0;
        float height = style == 3 ? 0.45 + 0.25 * tune.r : style == 2 ? (0.07 + 0.12 * tune.r) * clamp(width / 3.5, 0.5, 2.0) : 0.12 + 0.5 * tune.r;
        side.x = max(side.x, int(ceil((style == 2 ? height : 0.57) / aspect * 192.0)) + 1);
        below = max(below, int(ceil(height * 108.0)) + 2);
        if (style != 0) above = max(above, below);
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
    float soft = 0.0; // Blau: weiche Maske, nur für Opal
    if (style == 3) {
        const float weights[4] = float[4](20.0, 15.0, 6.0, 1.0);
        for (int d = -3; d <= 3; d++) {
            vec3 s = texelFetch(InSampler, clamp(cell + ivec2(Axis) * d, ivec2(0), last), 0).rgb;
            soft += (Axis.x > 0.5 ? s.r : s.b) * weights[abs(d)] / 64.0;
        }
    }
    fragColor = vec4(found, soft, 1.0);
}
