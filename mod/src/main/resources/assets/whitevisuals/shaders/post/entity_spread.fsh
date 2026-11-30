#version 330

// Maske ausweiten, erst waagerecht, dann senkrecht. Rot: Reichweite des Leuchtrands; Grün: zusätzlich die Flammen darüber.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D ScreenSampler; // nur für das Seitenverhältnis des Bildes

layout(std140) uniform SpreadConfig {
    vec2 Axis;
};

out vec4 fragColor;

void main() {
    vec2 screen = vec2(textureSize(ScreenSampler, 0));
    float aspect = screen.x / screen.y;
    float width = (2.0 + texelFetch(ParamsSampler, ivec2(0, 0), 0).r * 28.0) / 720.0; // Anteil der Bildhöhe
    ivec2 reach = ivec2(ceil(width / aspect * 192.0), ceil(width * 108.0)) + 1;
    int side = max(reach.x, int(ceil(0.016 * 192.0)) + 1); // Flammen biegen sich bis 0,015 zur Seite
    int below = max(reach.y, int(ceil((0.07 + texelFetch(ParamsSampler, ivec2(1, 0), 0).r * 0.13) * 108.0)) + 1);

    ivec2 cell = ivec2(gl_FragCoord.xy), last = ivec2(191, 107);
    vec2 found = vec2(0.0);
    if (Axis.x > 0.5) {
        for (int d = -side; d <= side; d++) {
            float v = texelFetch(InSampler, clamp(cell + ivec2(d, 0), ivec2(0), last), 0).r;
            if (abs(d) <= reach.x) found.r = max(found.r, v);
            found.g = max(found.g, v);
        }
    } else {
        for (int d = -below; d <= reach.y; d++) {
            vec2 v = texelFetch(InSampler, clamp(cell + ivec2(0, d), ivec2(0), last), 0).rg;
            if (abs(d) <= reach.y) found.r = max(found.r, v.r);
            found.g = max(found.g, v.g);
        }
    }
    fragColor = vec4(found, 0.0, 1.0);
}
