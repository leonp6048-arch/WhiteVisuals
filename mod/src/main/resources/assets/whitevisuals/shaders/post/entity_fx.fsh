#version 330

// Leuchten und Feuer am echten Umriss von Spielern und Mobs.
// Eingang: das Umriss-Bild des Spiels (jede Gestalt in ihrer Farbe, Alpha 1 innen).
// Farbe mit ungeradem Rot-Wert = Feuer, gerade = Leuchtrand.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D NearSampler; // grobe Maske aus entity_mask/entity_spread
uniform sampler2D DepthSampler; // Tiefe der Welt: was vor der Gestalt liegt (Flügel, Umhang), bekommt keinen Rand

in vec2 texCoord;

out vec4 fragColor;

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = fract(sin(dot(i, vec2(127.1, 311.7))) * 43758.5453);
    float b = fract(sin(dot(i + vec2(1.0, 0.0), vec2(127.1, 311.7))) * 43758.5453);
    float c = fract(sin(dot(i + vec2(0.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    float d = fract(sin(dot(i + vec2(1.0, 1.0), vec2(127.1, 311.7))) * 43758.5453);
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

bool fire(vec3 color) {
    return mod(floor(color.r * 255.0 + 0.5), 2.0) > 0.5;
}

void main() {
    vec3 glowSetup = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    vec3 fireSetup = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
    vec3 clock = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb;
    bool crisp = texelFetch(ParamsSampler, ivec2(3, 0), 0).r < 0.5;
    bool fireGlow = texelFetch(ParamsSampler, ivec2(3, 0), 0).g > 0.5; // Feuer-Aura als weicher Glüh-Schein statt Flammen
    float fireShow = texelFetch(ParamsSampler, ivec2(5, 0), 0).r; // Feuer-Aura weich ein- und ausblenden
    vec3 core = texelFetch(ParamsSampler, ivec2(4, 0), 0).rgb; // Feuer-Aura: Farbe der Flammenkerne // Stil „Umriss“: harte, dünne Linie statt Leuchten
    float time = (clock.r * 255.0 * 256.0 + clock.g * 255.0) / 65535.0 * 60.0;
    vec2 size = vec2(textureSize(InSampler, 0));
    vec2 px = 1.0 / size;
    float scale = size.y / 720.0; // gleiche Breite bei jeder Auflösung

    vec4 here = texture(InSampler, texCoord);
    float inside = here.a > 0.5 ? 1.0 : 0.0;

    // Weit weg von jeder Gestalt: nichts zu zeichnen
    vec2 near = texture(NearSampler, texCoord).rg;
    if (inside < 0.5 && near.g < 0.5) {
        fragColor = vec4(here.rgb, 0.0);
        return;
    }

    // Nächste Gestalt in Ringen suchen: Abstand zum Umriss und ihre Farbe
    float width = (crisp ? 1.0 + glowSetup.r * 5.0 : 2.0 + glowSetup.r * 28.0) * scale;
    float glowWidth = (8.0 + fireSetup.r * 60.0) * scale; // Reichweite des Glüh-Scheins (Größe der Feuer-Aura)
    float search = fireGlow ? max(width, glowWidth) : width;
    float found = 99.0;
    vec2 foundAt = texCoord;
    vec3 color = here.rgb;
    // weiche Stile: Ringabstand je Pixel leicht versetzt, sonst sieht man im Schein Stufen
    float jitter = crisp && !fireGlow ? 0.0 : fract(sin(dot(texCoord * size, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
    for (int ring = 1; ring <= 8 && (inside > 0.5 || near.r > 0.5); ring++) {
        float r = search * max(0.25, float(ring) + jitter) / 8.0;
        for (int step = 0; step < 12; step++) {
            float a = 6.2831853 * (float(step) + 0.5 * float(ring)) / 12.0;
            vec4 s = texture(InSampler, texCoord + vec2(cos(a), sin(a)) * r * px);
            if ((s.a > 0.5) != (inside > 0.5) && found > 90.0) {
                found = r;
                foundAt = texCoord + vec2(cos(a), sin(a)) * r * px;
                if (inside < 0.5) color = s.rgb;
            }
        }
    }
    bool isFire = fire(color);

    // Glüh-Aura: weicher, flackernder Schein um die Gestalt, Kern in der zweiten Farbe, Körper leicht getönt
    if (fireGlow && isFire) {
        float flicker = 0.75 + 0.25 * noise(texCoord * vec2(40.0, 18.0) + vec2(0.0, time * 2.5));
        if (inside > 0.5) {
            float rim = found < 90.0 ? exp(-found / (2.5 * scale)) : 0.0;
            fragColor = vec4(mix(color, core, 0.4), clamp(0.18 + rim * 0.6, 0.0, 1.0) * (0.5 + fireSetup.g * 0.5) * fireShow);
            return;
        }
        if (found < 90.0) {
            float k = found / glowWidth;
            // weicher Kern, läuft zum Rand ganz auf null aus (keine sichtbare Kante)
            float alpha = exp(-k * 3.2) * (1.0 - smoothstep(0.55, 1.0, k)) * flicker * (0.55 + fireSetup.g * 0.9) * fireShow;
            fragColor = vec4(mix(core, color, smoothstep(0.0, 0.35, k)), clamp(alpha, 0.0, 1.0));
            return;
        }
    }

    // Feuer: Flammen steigen vom Umriss auf, wellen sich und laufen spitz aus
    float flame = 0.0;
    if (!fireGlow && inside < 0.5 && (isFire || found > 90.0)) {
        // Flammenhöhe folgt der Größe der Gestalt im Bild (Blau = ihre Höhe); fest in Bildanteilen stiegen sie weit weg turmhoch auf
        float reach = min(0.07 + fireSetup.r * 0.13, max(0.012, fireSetup.b * (0.22 + fireSetup.r * 0.4)));
        float dither = fract(sin(dot(texCoord * size, vec2(12.9898, 78.233))) * 43758.5453);
        vec3 flameColor = vec3(0.0);
        for (int i = 1; i <= 10; i++) {
            float k = (float(i) - dither) / 10.0;
            float bend = (noise(vec2(texCoord.y * 14.0 - time * 3.6, float(i) * 1.7 + texCoord.x * 3.0)) - 0.5) * 0.03 * k;
            vec2 at = texCoord - vec2(bend, k * reach); // unterhalb tasten: über der Gestalt steigen Flammen auf
            vec4 s = texture(InSampler, at);
            if (s.a > 0.5 && fire(s.rgb)) {
                flame += 1.0 - k;
                flameColor = s.rgb;
            }
        }
        if (flame > 0.0) {
            color = flameColor;
            isFire = true;
            // dünne, verwirbelte Flammenfäden (Grate im Rauschen) statt weicher Flecken, oben ausgefranst
            float aspect = size.x / size.y;
            vec2 q = texCoord * vec2(aspect, 1.0);
            float warp = noise(q * vec2(18.0, 7.0) + vec2(0.0, -time * 1.4));
            vec2 f = vec2(q.x * 46.0 + (warp - 0.5) * 6.0, q.y * 16.0 - time * 4.2);
            float r1 = 1.0 - abs(noise(f) * 2.0 - 1.0), r2 = 1.0 - abs(noise(f * 2.2 + 4.3) * 2.0 - 1.0);
            float wisps = pow(r1, 3.5) * 0.75 + pow(r2, 5.0) * 0.45;
            float lift = smoothstep(0.0, 1.0, flame / 2.2);
            flame = clamp(lift * (wisps * 1.5 + lift * 0.25), 0.0, 1.0) * (0.85 + 0.15 * noise(vec2(time * 3.3, texCoord.x * 9.0)));
        }
    }

    float alpha = 0.0;
    vec3 outColor = color;
    if (isFire && flame > 0.0) {
        alpha = clamp(flame * (0.5 + fireSetup.g * 1.1), 0.0, 0.92) * fireShow; // durchscheinend, nie wie eine feste Masse
        outColor = mix(color, core, clamp(flame * 1.2 - 0.4, 0.0, 1.0) * 0.7); // Kern in der zweiten Farbe
    } else if (found < 90.0 && crisp) {
        // Umriss: nur außen, volle Deckkraft bis zur Breite, ein Pixel weich auslaufend; kein Schein nach außen, keine Innenkante.
        // Liegt an dieser Stelle etwas näher zur Kamera als die Gestalt (Flügel, Umhang, Hut), bleibt es unberührt.
        float front = texture(DepthSampler, texCoord).r, body = texture(DepthSampler, foundAt).r;
        if (inside < 0.5 && front >= body - 0.000004) {
            alpha = clamp(width + scale - found, 0.0, scale) / scale;
            outColor = color;
        }
    } else if (found < 90.0) {
        float edge = found <= 1.5 * scale ? 1.0 : 0.0;
        if (inside > 0.5) {
            // innen: nur eine feine helle Kante
            alpha = edge * 0.85;
            outColor = mix(color, vec3(1.0), 0.35);
        } else {
            float soft = 0.15 + glowSetup.g * 0.85;
            float fall = exp(-found / (width * soft * 0.55 + 0.001)) * (1.0 - smoothstep(0.5, 1.0, found / width));
            alpha = max(edge * 0.95, min(1.0, fall * (0.45 + glowSetup.b * 1.1)));
            outColor = mix(color, vec3(1.0), edge * 0.45);
        }
    }
    fragColor = vec4(outColor, alpha);
}
