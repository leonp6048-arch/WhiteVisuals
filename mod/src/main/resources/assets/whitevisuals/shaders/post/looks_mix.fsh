#version 330

// Gemeinsame Kette, letzter Schritt: Farbkorrektur, dann der Schein von Bloom; Schein ins Bild; „Screen“ statt Addition, damit Helles nicht ausbrennt
uniform sampler2D InSampler;
uniform sampler2D GlowSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:colorgrade.glsl>

void main() {
    vec4 base = texture(InSampler, texCoord);
    base.rgb = colorgrade(base.rgb, texCoord, true);
    vec3 glow = clamp(texture(GlowSampler, texCoord).rgb * texelFetch(ParamsSampler, ivec2(0, 0), 0).r * 1.8, 0.0, 1.0);
    float grain = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5; // gegen Farbstufen im Himmel
    fragColor = vec4(1.0 - (1.0 - min(base.rgb, 1.0)) * (1.0 - glow) + grain / 255.0, base.a);
}
