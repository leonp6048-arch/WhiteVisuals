// Genaue Kommazahlen aus der Parametertextur (je Zahl zwei Bildpunkte) und Orte in der Welt aus der Tiefe
uniform sampler2D ParamsSampler;

float num(int i) {
    vec3 a = texelFetch(ParamsSampler, ivec2(i * 2, 0), 0).rgb * 255.0, b = texelFetch(ParamsSampler, ivec2(i * 2 + 1, 0), 0).rgb * 255.0;
    return uintBitsToFloat((uint(a.r + 0.5) << 24) | (uint(a.g + 0.5) << 16) | (uint(b.r + 0.5) << 8) | uint(b.g + 0.5));
}

vec3 three(int i) { return vec3(num(i), num(i + 1), num(i + 2)); }

// Zahlen 0 bis 15: Umkehrung der Blickmatrix
mat4 unview() {
    mat4 m;
    for (int i = 0; i < 16; i++) m[i / 4][i % 4] = num(i);
    return m;
}

float hash(vec2 p) {
    vec3 a = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    a += dot(a, a.yzx + 33.33);
    return fract((a.x + a.y) * a.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + 1.0), f.x), f.y);
}
