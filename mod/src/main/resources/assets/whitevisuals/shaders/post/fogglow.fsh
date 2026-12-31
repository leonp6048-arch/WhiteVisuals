#version 330

// Milchiger Neon-Nebel: die Ferne läuft weich in die Nebelfarbe, am Horizont hell und milchig, nach oben satter und durchsichtig in den Himmel.
// So gibt es keine Kante zwischen Welt und Himmel; helle Stellen glühen im Nebel.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:exact.glsl>

// Zahlen ab 16: Beginn und Ende in Blöcken, Leuchten, Weichheit, Farbe (3), Sichtweite in Blöcken, Zeit in Sekunden, Stärke am Himmel
void main() {
    vec4 base = texture(InSampler, texCoord);
    float depth = texture(InDepthSampler, texCoord).r;
    vec4 at = unview() * vec4(vec3(texCoord, min(depth, 0.99999)) * 2.0 - 1.0, 1.0);
    vec3 pos = at.xyz / at.w, dir = normalize(pos);
    float view = num(23), away = max(length(pos.xz), abs(pos.y));
    bool sky = depth >= 1.0 || away > view * 1.15; // Wolken hinter der Sichtweite wie Himmel
    float soft = num(19), k, time = num(24);
    // Schwaden: langsam ziehendes Rauschen rund um den Blick
    float wisp = 0.0;
    if (sky || away > num(16)) {
        vec2 p = vec2(dir.x, dir.z) / max(0.001, length(dir.xz)) * 2.6;
        wisp = noise(p + vec2(time * 0.018, dir.y * 7.0)) * 0.65 + noise(p * 2.7 - vec2(time * 0.03, dir.y * 15.0)) * 0.35;
    }
    if (sky) {
        float high = 0.10 + 0.20 * soft + 0.10 * wisp;
        k = num(25) * (dir.y <= 0.0 ? 1.0 : exp(-dir.y * dir.y / (high * high)) * 0.72 + exp(-dir.y / (high * 0.55)) * 0.28);
    } else {
        float t = clamp((away - num(16)) / max(1.0, num(17) - num(16)), 0.0, 1.0);
        k = t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
        k = clamp(k * (1.0 + (wisp - 0.5) * 0.5 * (1.0 - k)), 0.0, 1.0);
    }
    if (k <= 0.002) {
        fragColor = base;
        return;
    }
    vec3 fog = three(20);
    float light = dot(fog, vec3(0.299, 0.587, 0.114));
    vec3 neon = clamp(mix(vec3(light), fog, 1.55), 0.0, 1.0); // satter Saum
    vec3 milk = mix(fog, vec3(1.0), 0.34 * smoothstep(0.02, 0.35, light)); // dunkler Nebel bleibt dunkel
    float band = exp(-abs(dir.y) * (9.0 - 4.0 * soft)); // am Horizont am hellsten
    vec3 color = mix(neon, milk, clamp(band * (0.35 + 0.65 * k) + (wisp - 0.5) * 0.35, 0.0, 1.0));
    // Leuchten: helle Umgebung weich verwischt, nur im Nebel
    vec2 size = vec2(textureSize(InSampler, 0));
    float radius = (8.0 + soft * 34.0) / 1080.0;
    vec3 glow = vec3(0.0);
    for (int i = 0; i < 10; i++) {
        float a = float(i) * 2.39996, r = radius * sqrt((float(i) + 0.5) / 10.0);
        vec3 s = texture(InSampler, texCoord + vec2(cos(a) * r * size.y / size.x, sin(a) * r)).rgb;
        glow += s * smoothstep(0.45, 1.0, dot(s, vec3(0.299, 0.587, 0.114)));
    }
    color = mix(base.rgb, color, k * 0.96);
    vec3 shine = glow / 10.0 * num(18) * 0.7 * k + neon * num(18) * 0.42 * band * k;
    color = 1.0 - (1.0 - min(color, 1.0)) * (1.0 - min(shine, 1.0));
    color += (hash(gl_FragCoord.xy) - 0.5) / 255.0 * 1.5; // gegen Farbstufen
    fragColor = vec4(color, base.a);
}
