#version 330

// Kill-Moment (Modul „killcards“): das Bild wirkt kurz verlangsamt. Leichter Zoom-Schleier zur Mitte, weniger Farbe,
// die gewählte Farbe kriecht von den Seiten herein, dunklere Ecken. Stärke wird von der HUD-Animation ein- und ausgeblendet.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 setup = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb; // Stärke, Seitenfarbe-Anteil
    vec3 tint = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
    float k = setup.r, side = setup.g;
    vec2 d = texCoord - 0.5;
    // Schleier zur Mitte: 10 Proben entlang des Strahls, außen stärker, die Mitte bleibt scharf
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    float reach = 0.045 * k * smoothstep(0.05, 0.6, length(d));
    for (int i = 0; i < 10; i++) {
        float f = float(i) / 9.0, w = 1.0 - f * 0.6;
        sum += texture(InSampler, texCoord - d * reach * f).rgb * w;
        weights += w;
    }
    vec3 base = sum / weights;
    float l = dot(base, vec3(0.299, 0.587, 0.114));
    vec3 color = mix(base, vec3(l) * vec3(0.96, 0.98, 1.04), 0.55 * k); // weniger Farbe, leicht kühl
    // Farbe von links und rechts (und ein Hauch von oben/unten), weich verlaufend
    float edge = smoothstep(0.18, 0.5, abs(d.x)) * 0.9 + smoothstep(0.32, 0.5, abs(d.y)) * 0.35;
    color = mix(color, tint * (0.55 + l * 0.8), clamp(edge * side * k, 0.0, 0.75));
    color *= 1.0 - smoothstep(0.35, 0.9, length(d * vec2(1.2, 1.0))) * 0.45 * k; // Ecken dunkler
    fragColor = vec4(color, 1.0);
}
