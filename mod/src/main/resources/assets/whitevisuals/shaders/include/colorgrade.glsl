// Farbkorrektur eines Bildpunkts, gemeinsam für colorgrade.fsh und die gemeinsame Kette (looks_*.fsh)
uniform sampler2D ColorSampler; // Werte 0..1, 0,5 = unverändert (außer Schärfe und Vignette: 0 = aus)

float colorLuma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec3 colorgrade(vec3 base, vec2 uv, bool sharpen) {
    float strength = texelFetch(ColorSampler, ivec2(3, 0), 0).r;
    if (strength < 0.002) return base;
    vec3 a = texelFetch(ColorSampler, ivec2(0, 0), 0).rgb; // Belichtung, Kontrast, Sättigung
    vec3 b = texelFetch(ColorSampler, ivec2(1, 0), 0).rgb; // Lebendigkeit, Gamma, Temperatur
    vec3 c = texelFetch(ColorSampler, ivec2(2, 0), 0).rgb; // Tönung, Schärfe, Vignette
    vec3 color = base;
    // Schärfe: Mitte minus Umgebung (Unschärfemaske)
    if (sharpen && c.g > 0.002) {
        vec2 px = 1.0 / vec2(textureSize(InSampler, 0));
        vec3 around = (texture(InSampler, uv + vec2(px.x, 0.0)).rgb + texture(InSampler, uv - vec2(px.x, 0.0)).rgb
            + texture(InSampler, uv + vec2(0.0, px.y)).rgb + texture(InSampler, uv - vec2(0.0, px.y)).rgb) * 0.25;
        color += (color - around) * c.g * 2.5;
    }
    color *= exp2((a.r - 0.5) * 4.0);                                 // ±2 Blenden
    color = pow(max(color, 0.0), vec3(exp2((0.5 - b.g) * 2.0)));      // Gamma
    // Temperatur (warm/kalt) und Tönung (grün/magenta)
    color *= vec3(1.0 + (b.b - 0.5) * 0.5, 1.0 - (c.r - 0.5) * 0.4, 1.0 - (b.b - 0.5) * 0.5);
    color = (color - 0.5) * (a.g * 2.0) + 0.5;                        // Kontrast
    float l = colorLuma(color);
    color = mix(vec3(l), color, a.b * 2.0);                            // Sättigung
    float sat = max(color.r, max(color.g, color.b)) - min(color.r, min(color.g, color.b));
    color = mix(vec3(l), color, 1.0 + (b.r - 0.5) * 2.0 * (1.0 - sat)); // Lebendigkeit: blasse Farben stärker
    if (c.b > 0.002) {
        vec2 d = uv - 0.5;
        color *= 1.0 - c.b * smoothstep(0.25, 0.85, length(d * vec2(1.2, 1.0)));
    }
    return mix(base, clamp(color, 0.0, 1.0), strength);
}
