#version 330

// Kill-Edit: kurzer Moment wie in einem Anime-Edit. Fast schwarz-weiß mit hartem Kontrast, nur die Akzentfarbe bleibt,
// dunkle Vignette, Farbversatz an den Rändern, Körnung und kurze helle Blitze auf den Schlag der Musik.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec3 setup = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb; // Stärke (ein- und ausgeblendet), Blitz, Körnung-Phase
    vec3 accent = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb;
    float k = setup.r, flash = setup.g;
    // Farbversatz: zur Seite hin stärker
    vec2 d = texCoord - 0.5;
    float shift = 0.006 * k * (0.3 + length(d) * 2.0);
    vec3 base = vec3(texture(InSampler, texCoord + d * shift * 4.0).r, texture(InSampler, texCoord).g, texture(InSampler, texCoord - d * shift * 4.0).b);
    float l = dot(base, vec3(0.299, 0.587, 0.114));
    l = smoothstep(0.08, 0.85, l); // harter Kontrast
    // Akzentfarbe bleibt erhalten, wo das Bild ihr ähnelt (z. B. Blut, Rüstung), sonst Grau
    float keep = smoothstep(0.55, 0.15, distance(normalize(base + 0.001), normalize(accent + 0.001)));
    vec3 edit = mix(vec3(l), base * 1.25, keep * 0.9);
    edit *= 1.0 - smoothstep(0.25, 0.85, length(d * vec2(1.3, 1.0))) * 0.85; // Vignette
    edit += (hash(texCoord * 913.0 + setup.b * 61.0) - 0.5) * 0.08; // Körnung
    edit = mix(edit, vec3(1.0), flash * 0.7); // Blitz auf den Schlag
    fragColor = vec4(mix(base, clamp(edit, 0.0, 1.0), k), 1.0);
}
