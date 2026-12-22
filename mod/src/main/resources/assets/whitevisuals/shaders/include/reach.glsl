// Reichweiten in Anteilen der Bildhöhe, gemeinsam für Weichzeichner, Suchmaske und Shader (braucht ParamsSampler)
bool classicStyle(int style) { // Lichter, Klar, Opal: alte Form (classic.glsl)
    return style == 0 || style == 2 || style == 3;
}

/** Lichtschein der alten Form um Gestalten */
float classicGlow() {
    return (8.0 + texelFetch(ParamsSampler, ivec2(1, 0), 0).r * 60.0) / 720.0;
}

float softRadius(int kind) {
    if (kind == 1) { // Feuer: wächst mit der Gestalt im Bild (Blau = ihre Höhe), sonst verschmilzt sie weit weg zu einem Fleck
        vec3 fire = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
        return clamp(fire.b * (0.05 + fire.r * 0.12), 0.004, 0.07);
    }
    if (kind == 2) return (3.0 + texelFetch(ParamsSampler, ivec2(0, 0), 0).r * 40.0) / 720.0;
    int mode = int(texelFetch(ParamsSampler, ivec2(2, 0), 0).r * 255.0 + 0.5);
    float width = texelFetch(ParamsSampler, ivec2(3, 0), 0).b * 10.0;
    return mode == 3 || mode == 7 ? 0.022 + 0.016 * min(width, 3.5) : (4.0 + width * 5.0) / 720.0;
}

/** Wie hoch Flammen, Schleier und Rauch über die Hand steigen */
float handRise() {
    return 0.07 + 0.2 * texelFetch(ParamsSampler, ivec2(6, 0), 0).r;
}

/** Wie hoch sie über eine Gestalt steigen */
float bodyRise() {
    vec3 fire = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
    return min(0.2, max(0.01, fire.b * (0.1 + fire.r * 0.25) * (0.5 + texelFetch(ParamsSampler, ivec2(5, 0), 0).g)));
}
