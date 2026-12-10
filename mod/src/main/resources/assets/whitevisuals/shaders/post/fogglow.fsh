#version 330

// Nebel mit weichem Leuchten nach Tiefe: ab Nebelbeginn läuft die Welt in die Nebelfarbe, helle Stellen glühen im Nebel.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 fog = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    vec3 setup = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;   // Beginn, Länge (Anteil der Sichtweite), Leuchten
    vec3 setup2 = texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb;  // Weichheit, Far (×4096), Sichtweite (×1024)
    float depth = texture(InDepthSampler, texCoord).r;
    float far = max(16.0, setup2.g * 4096.0), near = 0.05;
    float z = depth * 2.0 - 1.0;
    float linear = depth >= 1.0 ? far : (2.0 * near * far) / (far + near - z * (far - near));
    float view = max(16.0, setup2.b * 1024.0); // Anteile beziehen sich auf die Sichtweite, nicht auf die Far-Plane
    float k = smoothstep(setup.r, min(1.0, setup.r + max(0.02, setup.g)), min(linear, view) / view);
    if (depth >= 1.0) k *= 0.35 * (1.0 - smoothstep(0.45, 0.85, texCoord.y)); // Himmel nur am Horizont leicht einfärben
    if (k <= 0.001) {
        fragColor = base;
        return;
    }
    // Leuchten: helle Umgebung weich verwischt, nur im Nebel
    vec2 size = vec2(textureSize(InSampler, 0));
    float radius = (4.0 + setup2.r * 28.0) / size.y;
    vec3 glow = vec3(0.0);
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 2.39996;
        float r = radius * sqrt((float(i) + 0.5) / 12.0);
        vec3 s = texture(InSampler, texCoord + vec2(cos(a) * r * size.y / size.x, sin(a) * r)).rgb;
        glow += s * smoothstep(0.45, 1.0, dot(s, vec3(0.299, 0.587, 0.114)));
    }
    glow /= 12.0;
    vec3 color = mix(base.rgb, fog, k * 0.92) + glow * setup.b * 1.6 * k;
    fragColor = vec4(color, base.a);
}
