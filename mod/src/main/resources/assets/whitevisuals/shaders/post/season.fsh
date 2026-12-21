#version 330

// Jahreszeit: Licht in der Farbe der Jahreszeit tönen und den Kontrast anpassen.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 tint = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    float contrast = texelFetch(ParamsSampler, ivec2(1, 0), 0).r;

    float light = dot(base.rgb, vec3(0.299, 0.587, 0.114));
    // Tönung wirkt vor allem in hellen Bereichen, Schatten bleiben neutral
    vec3 tinted = mix(base.rgb, base.rgb * tint / max(0.35, dot(tint, vec3(0.299, 0.587, 0.114))), 0.35 * smoothstep(0.05, 0.8, light));
    float k = 0.75 + contrast * 0.6; // 50 % = 1.05
    vec3 color = (tinted - 0.5) * k + 0.5;
    fragColor = vec4(clamp(color, 0.0, 1.0), base.a);
}
