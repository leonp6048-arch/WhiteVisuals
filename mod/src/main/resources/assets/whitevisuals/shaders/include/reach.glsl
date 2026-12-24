// Reichweiten in Anteilen der Bildhöhe, gemeinsam für Weichzeichner, Suchmaske und Shader (braucht ParamsSampler)
bool classicStyle(int style) { // Lichter, Klar, Opal: alte Form (classic.glsl)
    return style == 0 || style == 2 || style == 3;
}

/** Maßstab des Feuers an einer Gestalt gegenüber der Hand: wächst mit ihrer Höhe im Bild (Pixel 1 und 9, 16 Bit) */
float bodyScale() {
    float high = texelFetch(ParamsSampler, ivec2(1, 0), 0).b + texelFetch(ParamsSampler, ivec2(9, 0), 0).b / 255.0;
    return clamp(high * 1.4, 0.03, 0.999);
}

/** Größe des Feuers wie an der Hand (HandShader: Größe in Prozent mal 3,5) */
float bodyWidth() {
    return texelFetch(ParamsSampler, ivec2(1, 0), 0).r * 7.0;
}

/** So weit reicht das Feuer der Hand: zur Seite, nach oben, nach unten; rise = handRise(), Luftzug wie in aura.glsl. Grenzen der Wege in classic.glsl */
vec3 fireReach(int style, float width, float height, float rise, vec2 lean, vec2 tip, float pace) {
    if (!classicStyle(style)) return vec3(0.1 + 0.23 * abs(lean.x), rise * 1.35, 0.06); // Flammen, Schleier und Rauch steigen auf und wehen zur Seite
    if (style == 0) return vec3(0.15 + 0.22 * abs(lean.x), 0.07 + 0.24 * height, 0.06);
    if (style == 2) return vec3((0.07 + 0.12 * height) * clamp(width / 3.5, 0.5, 2.0));
    vec2 drag = max(abs(lean), abs(tip));
    float around = 0.075 + 0.039 * clamp(width / 3.5, 0.5, 2.0) + 0.03; // Wirbel, Streuung, weiche Maske
    float up = (0.105 + 0.26 * height) * 1.32;
    return vec3(around + 0.024 + 0.11 * pace + 0.31 * drag.x, around + up * 0.64 + 0.2 * drag.y, around + up * 0.31 * pace + 0.2 * drag.y);
}

float softRadius(int kind) {
    if (kind == 1) return max(0.003, (0.022 + 0.016 * min(bodyWidth(), 3.5)) * bodyScale()); // wächst mit der Gestalt, sonst verschmilzt sie weit weg zu einem Fleck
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
    return (0.07 + 0.2 * texelFetch(ParamsSampler, ivec2(5, 0), 0).g) * bodyScale();
}
