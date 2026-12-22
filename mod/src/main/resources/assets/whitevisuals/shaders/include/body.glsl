// Umriss-Bild des Spiels lesen. Rot-Bit 0: Feuer; Rot-Bit 1: eigene Farbe mit Entfernung in den unteren drei Bits von Grün und Blau.
// Liegt an dieser Stelle etwas deutlich näher als die Gestalt (Wand, Block, Hand), zählt der Bildpunkt nicht: kein Leuchten durch Wände.
float bodyDistance(vec3 color) {
    ivec3 c = ivec3(color * 255.0 + 0.5);
    if ((c.r & 2) == 0) return -1.0; // Leuchten des Spiels selbst (Spektralpfeil): bleibt, wie es ist
    return 0.5 * exp2(float(((c.g & 7) << 3) | (c.b & 7)) / 63.0 * 7.0);
}

float sceneDistance(vec2 uv) {
    float d = texture(DepthSampler, uv).r, far = max(16.0, texelFetch(ParamsSampler, ivec2(3, 0), 0).b * 4096.0), near = 0.05;
    return d >= 1.0 ? far : (2.0 * near * far) / (far + near - (d * 2.0 - 1.0) * (far - near));
}

bool hiddenBehind(vec2 uv, float distance) {
    return distance > 0.0 && sceneDistance(uv) < distance * 0.95 - 0.75;
}

vec4 body(vec2 uv) {
    vec4 s = texture(InSampler, uv);
    if (s.a <= 0.5 || hiddenBehind(uv, bodyDistance(s.rgb))) return vec4(0.0);
    return vec4(s.rgb, 1.0);
}

bool isFire(vec3 color) {
    return (int(color.r * 255.0 + 0.5) & 1) == 1;
}
