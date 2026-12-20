#version 330

// Maske ausweiten, erst waagerecht, dann senkrecht. Rot: Reichweite von Rand und Leuchten; Grün: zusätzlich Aura/Feuer.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D ScreenSampler; // nur für das Seitenverhältnis des Bildes

layout(std140) uniform SpreadConfig {
    vec2 Axis;
};

out vec4 fragColor;

void main() {
    vec2 screen = vec2(textureSize(ScreenSampler, 0));
    vec3 setup = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb;
    float width = texelFetch(ParamsSampler, ivec2(3, 0), 0).b * 10.0;
    vec3 extra = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;
    int mode = int(setup.r * 255.0 + 0.5);

    float aspect = screen.x / screen.y;
    // Weiteste Ringprobe im Hand-Shader (7,4 × Radius), Radius = Breite × Höhe / 720
    float ring = width * 7.4 / 720.0; // Anteil der Bildhöhe
    ivec2 reach = ivec2(ceil(ring / aspect * 192.0), ceil(ring * 108.0)) + 1;
    ivec2 side = reach;
    int below = reach.y, above = reach.y;
    if (mode == 3 || mode == 7) { // Aura/Feuer tastet so hoch nach unten, wie die Flammen reichen (Pixel 6), seitlich Neigung, Biegung und Streuung
        vec3 tune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
        float height = mode == 3 ? 0.12 + 0.5 * tune.r : (extra.b > 0.5 ? 0.3 : 0.22);
        float sideways = 0.24 * abs(extra.r - 0.5) * 2.0 + 0.1;
        if (mode == 3 && tune.b > 0.2 && tune.b < 0.5) {
            vec3 wake = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb;
            sideways = (0.25 * max(abs(extra.r * 2.0 - 1.0), abs(wake.r * 2.0 - 1.0)) + 0.09) / aspect;
            height = max(height, (0.085 + 0.27 * tune.r) * 1.36 + 0.072);
            above = max(above, 6);
        }
        side.x = max(side.x, int(ceil(sideways * 192.0)) + 1);
        below = max(below, int(ceil(height * 108.0)) + 1);
        if (mode == 3 && texelFetch(ParamsSampler, ivec2(6, 0), 0).b > 0.5) above = below; // Clean-Schein: rundum statt nur nach oben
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
