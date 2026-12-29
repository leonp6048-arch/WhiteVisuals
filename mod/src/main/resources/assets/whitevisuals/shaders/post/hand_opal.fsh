#version 330

// Opal-Feuer der Hand in 960x540: es ist überall weich, 24 Proben je Bildpunkt lohnen sich in voller Auflösung nicht
uniform sampler2D ParamsSampler;
uniform sampler2D NearSampler;
uniform sampler2D SoftSampler;
uniform sampler2D ScreenSampler; // nur für das Seitenverhältnis

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:handarea.glsl>
#moj_import <whitevisuals:reach.glsl>
#moj_import <whitevisuals:aura.glsl>

float hand(vec2 uv) {
    return 0.0;
}

float solid(vec2 uv) {
    return 0.0;
}

float veil(vec2 uv) {
    return texture(NearSampler, uv).b;
}

#moj_import <whitevisuals:classic.glsl>

void main() {
    auraTune = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;
    fragColor = vec4(0.0);
    if (int(auraTune.b * 255.0 + 0.5) != 3 || !handArea(NearSampler, texCoord)) return;
    vec3 clock = texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb, history = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb;
    auraLean = texelFetch(ParamsSampler, ivec2(5, 0), 0).rg * 2.0 - 1.0;
    auraTip = history.rg * 2.0 - 1.0;
    auraPace = history.b;
    fragColor = opalAura((clock.r * 255.0 * 256.0 + clock.g * 255.0) / 65535.0 * 60.0, clock.b * 10.0, texelFetch(ParamsSampler, ivec2(2, 0), 0).b,
        vec2(textureSize(ScreenSampler, 0)), texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb, texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb);
}
