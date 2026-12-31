// Fog Blur: Anteil der Unschärfe nach Dichte des Nebels (0 scharf, 1 voll), gemeinsam für alle Schritte.
// Ohne Nebel an dieser Stelle bleibt das Bild scharf; gleiche Rechnung wie total_fog_value in minecraft:fog.glsl
#moj_import <whitevisuals:exact.glsl>
uniform sampler2D InDepthSampler;

float blurStrength() { return num(18); }

float fogValue(float away, float from, float to) { return clamp((away - from) / max(0.001, to - from), 0.0, 1.0); }

float blurShare(vec2 uv) {
    float depth = texture(InDepthSampler, uv).r;
    if (depth >= 1.0) return num(19); // Himmel
    vec4 at = unview() * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    vec3 pos = at.xyz / at.w;
    float fog = max(fogValue(length(pos), num(20), num(21)), fogValue(max(length(pos.xz), abs(pos.y)), num(22), num(23)));
    return smoothstep(num(16), num(16) + max(0.02, num(17)), fog);
}
