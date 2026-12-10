#version 330

// Atmosphäre: tiefer Dunst über dem Boden (nach Blickhöhe und Tiefe) und Sonnenstrahlen vom Himmel um die Sonne.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float decode(vec3 v) {
    return (v.r * 255.0 * 256.0 + v.g * 255.0) / 65535.0;
}

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 haze = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;     // Dunstfarbe
    vec3 rayColor = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb; // Farbe der Strahlen
    float sunX = decode(texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb) * 3.0 - 1.0;
    float sunY = decode(texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb) * 3.0 - 1.0;
    vec3 setup = texelFetch(ParamsSampler, ivec2(4, 0), 0).rgb;    // Dichte, Höhe, Strahlen
    vec3 view = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;     // Blick nach oben (sin Neigung), tan halbes Sichtfeld, Sonne sichtbar
    vec3 setup2 = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;   // Far (×4096), Sättigung, Weichheit
    vec3 extra = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb; // Sichtweite (×1024), Sonnenhof, Horizont-Tönung
    float viewDist = max(16.0, extra.r * 1024.0);
    float depth = texture(InDepthSampler, texCoord).r;
    float far = max(16.0, setup2.r * 4096.0), near = 0.05, z = depth * 2.0 - 1.0;
    float linear = depth >= 1.0 ? far : (2.0 * near * far) / (far + near - z * (far - near));

    vec3 color = base.rgb;
    // Dunst: Höhe des Blickstrahls über dem Horizont (aus Neigung und Bildzeile), tief und weit = dicht
    float tilt = (view.r * 2.0 - 1.0);
    float elevation = tilt + (texCoord.y - 0.5) * 2.0 * view.g * 2.0;
    float low = 1.0 - smoothstep(-0.05, 0.05 + setup.g * 0.45, elevation);
    float dist = smoothstep(0.0, 0.6 + setup2.b, min(linear, viewDist) / viewDist);
    float h = clamp(low * dist * setup.r * 1.3, 0.0, 0.85);
    color = mix(color, haze, h);

    // Strahlen: radial zur Sonne helle Himmelsstellen sammeln
    if (view.b > 0.5 && setup.b > 0.002) {
        vec2 sun = vec2(sunX, sunY) * 0.5 + 0.5;
        vec2 step = (texCoord - sun) / 32.0;
        vec2 uv = texCoord;
        float light = 0.0, decay = 1.0;
        for (int i = 0; i < 32; i++) {
            uv -= step;
            float sky = texture(InDepthSampler, uv).r >= 1.0 ? 1.0 : 0.0;
            vec3 s = texture(InSampler, uv).rgb;
            light += sky * smoothstep(0.55, 1.0, dot(s, vec3(0.299, 0.587, 0.114))) * decay;
            decay *= 0.955;
        }
        light /= 32.0;
        float fall = 1.0 - smoothstep(0.0, 1.2, distance(texCoord * vec2(1.6, 1.0), sun * vec2(1.6, 1.0)));
        color += rayColor * light * setup.b * 2.6 * fall;
    }
    // Hof um die Sonne und warmes Band über dem Horizont
    if (view.b > 0.5 && extra.g > 0.002) {
        vec2 sun2 = vec2(sunX, sunY) * 0.5 + 0.5;
        float d = distance(texCoord * vec2(1.6, 1.0), sun2 * vec2(1.6, 1.0));
        color += rayColor * exp(-d * 9.0) * extra.g * 0.8;
    }
    if (extra.b > 0.002) color += rayColor * extra.b * 0.35 * (1.0 - smoothstep(0.0, 0.12, abs(elevation))) * (depth >= 1.0 ? 1.0 : 0.4);
    float l = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(vec3(l), color, setup2.g * 2.0);
    fragColor = vec4(color, base.a);
}
