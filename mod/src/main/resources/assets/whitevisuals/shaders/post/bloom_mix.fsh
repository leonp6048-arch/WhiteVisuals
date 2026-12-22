#version 330

// Bloom, Schritt 3: Schein ins Bild; „Screen“ statt Addition, damit Helles nicht ausbrennt
uniform sampler2D InSampler;
uniform sampler2D GlowSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 glow = clamp(texture(GlowSampler, texCoord).rgb * texelFetch(ParamsSampler, ivec2(0, 0), 0).r * 1.8, 0.0, 1.0);
    float grain = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5; // gegen Farbstufen im Himmel
    fragColor = vec4(1.0 - (1.0 - min(base.rgb, 1.0)) * (1.0 - glow) + grain / 255.0, base.a);
}
