#version 330

// Gemeinsame Kette, Schritt 1: wie bloom_pick.fsh, aber mit der Farbkorrektur auf jeder Probe. nur helle Stellen, in ein Viertel der Auflösung. 16 bilineare Proben decken das Feld ganz ab, damit nichts flimmert.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:colorgrade.glsl>

void main() {
    float threshold = texelFetch(ParamsSampler, ivec2(0, 0), 0).g;
    vec2 cell = 1.0 / vec2(480.0, 270.0);
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) {
        vec2 uv = texCoord + (vec2(x, y) - 1.5) * 0.25 * cell;
        vec3 c = colorgrade(texture(InSampler, uv).rgb, uv, false);
        float light = max(c.r, max(c.g, c.b));
        float weight = 1.0 / (1.0 + light); // einzelne grelle Bildpunkte dämpfen
        sum += c * smoothstep(threshold - 0.12, threshold + 0.18, light) * weight;
        total += weight;
    }
    fragColor = vec4(sum / total, 1.0);
}
