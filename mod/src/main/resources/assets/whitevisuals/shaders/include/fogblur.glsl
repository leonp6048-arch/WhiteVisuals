// Fog Blur: Anteil der Unschärfe nach Entfernung (0 scharf, 1 voll), gemeinsam für alle Schritte
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

vec3 blurSetup() {
    return texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb; // Beginn, Länge (Anteile der Sichtweite), Stärke
}

float blurShare(vec2 uv) {
    vec3 setup = blurSetup(), world = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb; // Himmel, Far (×4096), Sichtweite (×1024)
    float depth = texture(InDepthSampler, uv).r;
    if (depth >= 1.0) return world.r;
    float far = max(16.0, world.g * 4096.0), near = 0.05, view = max(16.0, world.b * 1024.0);
    float away = (2.0 * near * far) / (far + near - (depth * 2.0 - 1.0) * (far - near));
    return smoothstep(setup.r, setup.r + max(0.02, setup.g), away / view);
}
