#version 330

// Leuchten und Feuer am Umriss von Spielern und Mobs. Eingang: das Umriss-Bild des Spiels (siehe body.glsl).
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D NearSampler; // grobe Maske aus entity_mask/entity_spread
uniform sampler2D DepthSampler;
uniform sampler2D MainSampler; // fertige Welt, das Feuer leuchtet darüber wie an der Hand
uniform sampler2D FireSampler; // brennende Gestalten, 640x360
uniform sampler2D SoftSampler; // brennende Gestalten, weich
uniform sampler2D GlowSampler; // leuchtende Gestalten, weich

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:body.glsl>
#moj_import <whitevisuals:reach.glsl>
#moj_import <whitevisuals:aura.glsl>

/** gehört der Bildpunkt zu einer brennenden Gestalt; die Maske erspart hunderte Tiefenprüfungen je Bildpunkt */
float hand(vec2 uv) {
    return step(0.5, texture(FireSampler, uv).a);
}

float solid(vec2 uv) {
    vec4 s = body(uv);
    return s.a > 0.5 && isFire(s.rgb) ? 1.0 : 0.0;
}

/** weiche Maske für Opal */
float veil(vec2 uv) {
    return texture(SoftSampler, uv).a;
}

#moj_import <whitevisuals:classic.glsl>

float wide16(float high, float low) {
    return (high * 255.0 * 256.0 + low * 255.0) / 65535.0 * 5.0 - 2.0; // −2…3 Bildbreiten
}

void main() {
    if (texture(NearSampler, texCoord).g < 0.01) {
        fragColor = vec4(0.0);
        return;
    }
    vec3 glowSetup = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb; // Breite, Weichheit, Helligkeit
    vec3 fireSetup = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb; // Größe, Stärke, Höhe der Gestalt im Bild
    vec3 clock = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb;
    vec3 styles = texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb;    // Leuchten weich (1) oder Linie (0), Feuer-Stil
    vec3 core = texelFetch(ParamsSampler, ivec2(4, 0), 0).rgb;
    vec3 tune = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;      // Einblenden, Höhe, Tempo
    float time = (clock.r * 255.0 * 256.0 + clock.g * 255.0) / 65535.0 * 60.0;
    vec2 size = vec2(textureSize(InSampler, 0));
    float aspect = size.x / size.y;
    vec4 here = body(texCoord);
    vec4 result = vec4(0.0); // vormultipliziert

    // Leuchten
    vec4 glow = texture(GlowSampler, texCoord);
    if (glow.a > 0.002 || (here.a > 0.5 && !isFire(here.rgb))) {
        vec3 color = here.a > 0.5 ? here.rgb : glow.rgb / max(glow.a, 0.001);
        // Linie: Anteil der Gestalt in einer kleinen Scheibe, dadurch geglättet
        float line = (styles.r > 0.5 ? 1.2 : 1.0 + glowSetup.r * 5.0) * size.y / 720.0, cover = 0.0;
        for (int i = 0; i < 24; i++) {
            float r = sqrt((float(i) + 0.5) / 24.0) * line, a = float(i) * 2.3999632;
            vec4 s = body(texCoord + vec2(cos(a), sin(a)) * r / size);
            if (s.a > 0.5 && !isFire(s.rgb)) cover += 1.0 / 24.0;
        }
        float alpha = here.a > 0.5 ? 0.0 : smoothstep(0.0, 0.16, cover);
        if (styles.r > 0.5) {
            float soft = clamp(glow.a * 2.0, 0.0, 1.0);
            float halo = pow(soft, mix(3.2, 1.1, glowSetup.g)) * (0.35 + glowSetup.b * 0.65);
            alpha = here.a > 0.5 ? (1.0 - smoothstep(0.5, 0.95, glow.a)) * 0.35 * glowSetup.b : max(alpha * 0.8, halo);
            color = mix(color, vec3(1.0), 0.35 * soft * soft);
        }
        // Davor liegt etwas Näheres (Wand, Flügel, Umhang): dort kein Schein
        if (here.a < 0.5 && glow.a > 0.002 && hiddenBehind(texCoord, bodyDistance(texture(InSampler, texCoord).rgb))) alpha = 0.0;
        result = vec4(color * alpha, alpha);
    }

    // Feuer-Aura: dasselbe Programm wie an der Hand, im Maßstab der Gestalt
    if (tune.r > 0.0 && (here.a < 0.5 || isFire(here.rgb))) {
        vec3 place = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb, wind = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb;
        vec3 tip = texelFetch(ParamsSampler, ivec2(8, 0), 0).rgb;
        auraAnchor = vec2(wide16(place.r, place.g), wide16(place.b, wind.r));
        auraScale = bodyScale();
        auraTune = vec3(tune.gb, 0.0);
        auraLean = wind.gb * 2.0 - 1.0;
        auraTip = tip.rg * 2.0 - 1.0;
        auraPace = tip.b;
        vec4 fire = texture(SoftSampler, texCoord), sum = fire;
        // Farbe der nächsten Gestalt, auch oberhalb von ihr; weiter weg die eingestellte
        for (int i = 1; i <= 6; i++) sum += texture(SoftSampler, texCoord - vec2(0.0, bodyRise() * 1.35 * float(i) / 6.0));
        vec3 outer = mix(texelFetch(ParamsSampler, ivec2(10, 0), 0).rgb, sum.rgb / max(sum.a, 0.001), smoothstep(0.0, 0.05, sum.a));
        vec3 world = texture(MainSampler, texCoord).rgb, base = mix(world, result.rgb / max(result.a, 0.001), result.a);
        float halo = here.a > 0.5 ? 1.0 - smoothstep(0.5, 0.95, fire.a) : smoothstep(0.0, 0.5, fire.a);
        vec3 goal = fireAura(int(styles.g * 255.0 + 0.5), base, here.a, halo, time, bodyWidth(), fireSetup.g, 0.12, size, bodyRise(), outer, core);
        goal = clamp(mix(base, goal, tune.r), 0.0, 1.0);
        // Das Spiel blendet dieses Bild über die Welt: kleinste Deckkraft, mit der genau goal herauskommt
        vec3 need = mix((world - goal) / max(world, 0.001), (goal - world) / max(1.0 - world, 0.001), step(world, goal));
        float alpha = clamp(max(need.r, max(need.g, need.b)), 0.0, 1.0);
        fragColor = alpha < 0.004 ? vec4(0.0) : vec4(clamp((goal - world * (1.0 - alpha)) / alpha, 0.0, 1.0), alpha);
        return;
    }
    fragColor = vec4(result.rgb / max(result.a, 0.001), clamp(result.a, 0.0, 1.0));
}
