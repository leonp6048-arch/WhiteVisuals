#version 330

// Weiches Leuchten des Bildlooks, in halber Auflösung berechnet: 64 Proben für ein Viertel der Bildpunkte.
// Das Ergebnis ist ohnehin weich; grade.fsh legt es gestreckt über das volle Bild.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

// Weiches Leuchten in zwei Größen: nah und kräftig, weit und zart
vec3 bloom(vec2 size, float threshold) {
    vec3 glow = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 64; i++) {
        float t = (float(i) + 0.5) / 64.0;
        float wide = i % 2 == 0 ? 0.03 : 0.085;
        float radius = sqrt(t) * size.y * wide;
        float angle = float(i) * 2.39996;
        vec3 s = texture(InSampler, texCoord + vec2(cos(angle), sin(angle)) * radius / size).rgb;
        float weight = (1.0 - t * 0.75) * (i % 2 == 0 ? 1.0 : 0.6);
        glow += s * smoothstep(threshold, 1.0, luma(s)) * weight;
        total += weight;
    }
    return glow / total;
}

void main() {
    int mode = int(texelFetch(ParamsSampler, ivec2(0, 0), 0).r * 255.0 + 0.5);
    if (mode != 0 && mode != 4) { // nur „Leuchten“ und „Glas“ brauchen es
        fragColor = vec4(0.0);
        return;
    }
    fragColor = vec4(bloom(vec2(textureSize(InSampler, 0)), mode == 0 ? 0.55 : 0.7), 1.0);
}
