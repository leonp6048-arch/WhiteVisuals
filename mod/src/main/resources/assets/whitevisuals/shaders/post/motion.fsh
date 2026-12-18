#version 330

// Bewegungsunschärfe aus der Kameradrehung: für jedes Pixel wird berechnet, wo es im letzten Bild lag,
// und das aktuelle Bild weich entlang dieser Strecke gemittelt. Kein Verlauf alter Bilder: keine Doppelkanten, keine Schlieren.
// Texel 0–2: Drehung seit dem letzten Bild (Achse × Winkel, auf 1/60 s umgerechnet, ±0,25 rad), Texel 3: tan(FOV/2), Texel 4: Seitenverhältnis.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float value(int i) {
    vec3 c = texelFetch(ParamsSampler, ivec2(i, 0), 0).rgb;
    return (c.r * 255.0 * 256.0 + c.g * 255.0) / 65535.0;
}

void main() {
    vec3 turn = (vec3(value(0), value(1), value(2)) * 2.0 - 1.0) * 0.25;
    float tanHalf = value(3) * 4.0, aspect = value(4) * 4.0;
    vec2 ndc = texCoord * 2.0 - 1.0;
    vec3 ray = vec3(ndc.x * tanHalf * aspect, ndc.y * tanHalf, -1.0);
    vec3 before = ray + cross(turn, ray); // kleine Drehung: erste Ordnung reicht
    vec2 then = vec2(before.x / (-before.z) / (tanHalf * aspect), before.y / (-before.z) / tanHalf);
    vec2 step = (then - ndc) * 0.5;
    float len = length(step);
    if (len > 0.04) step *= 0.04 / len; // sehr schnelle Drehungen nicht endlos verwischen
    vec4 now = texture(InSampler, texCoord);
    if (len * float(textureSize(InSampler, 0).x) < 0.75) {
        fragColor = now;
        return;
    }
    // versetzter Start je Pixel statt Stufen, weiche Dreiecks-Gewichte: Mitte zählt am meisten
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    vec3 sum = vec3(0.0);
    float weights = 0.0;
    // 16 Proben, glockenförmige Gewichte: weicher Verlauf ohne sichtbare Stufen
    for (int i = 0; i < 16; i++) {
        float f = (float(i) + jitter) / 16.0 - 0.5;
        float w = 0.5 + 0.5 * cos(f * 6.2831853);
        sum += texture(InSampler, texCoord + step * f).rgb * w;
        weights += w;
    }
    fragColor = vec4(sum / weights, now.a);
}
