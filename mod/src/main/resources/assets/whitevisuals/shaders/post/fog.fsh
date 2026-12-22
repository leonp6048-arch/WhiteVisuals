#version 330

// Nebel und Nebel-Entfernung für Shaderpacks: Packs berechnen ihren Nebel selbst und lesen die Werte des Spiels nicht.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 fog = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    vec3 setup = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb; // Beginn, Ende (Anteil der Sichtweite), eigene Farbe
    vec3 view = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb;  // Far (x4096), Sichtweite (x1024), Horizont-Höhe im Bild
    float depth = texture(InDepthSampler, texCoord).r;
    if (depth < 0.62) { // Hand
        fragColor = base;
        return;
    }
    if (setup.b < 0.5) { // keine eigene Farbe: die des Himmels nehmen, damit die Ferne im Horizont verschwindet
        vec3 sum = vec3(0.0);
        float count = 0.0;
        for (int i = 0; i < 24; i++) {
            vec2 at = vec2((float(i % 8) + 0.5) / 8.0, 0.55 + 0.17 * float(i / 8));
            if (texture(InDepthSampler, at).r >= 1.0) {
                sum += texture(InSampler, at).rgb;
                count += 1.0;
            }
        }
        fog = count > 0.0 ? sum / count : fog;
    }
    float far = max(16.0, view.r * 4096.0), near = 0.05, z = depth * 2.0 - 1.0;
    float linear = (2.0 * near * far) / (far + near - z * (far - near));
    float range = max(16.0, view.g * 1024.0);
    float k = depth >= 1.0
        ? setup.b * 0.85 * (1.0 - smoothstep(0.0, 0.35, texCoord.y - (view.b * 3.0 - 1.0))) // Himmel nur über dem Horizont
        : smoothstep(setup.r * range, max(setup.g, setup.r + 0.02) * range, linear);
    fragColor = vec4(mix(base.rgb, fog, k * k * (3.0 - 2.0 * k)), base.a);
}
