#version 330

// Bewegungsunschärfe: das neue Bild wird mit dem gespeicherten Verlauf gemischt.
// Texel 0: Anteil des Verlaufs je Bild (16 Bit, schon an die Bildrate angepasst, siehe Visuals.motionKeep).
// Wo sich etwas bewegt, wird der Verlauf beim Lesen leicht weichgezeichnet: Nachzieher laufen als weicher Schleier aus
// statt als harte Doppelkanten. Ruhige Stellen bleiben scharf.
uniform sampler2D InSampler;
uniform sampler2D PrevSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 setup = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;
    float keep = (setup.r * 255.0 * 256.0 + setup.g * 255.0) / 65535.0;
    vec2 px = 1.0 / vec2(textureSize(PrevSampler, 0));
    vec3 centre = texture(PrevSampler, texCoord).rgb;
    vec3 soft = centre * 0.4
        + (texture(PrevSampler, texCoord + vec2(px.x, 0.0)).rgb + texture(PrevSampler, texCoord - vec2(px.x, 0.0)).rgb
        + texture(PrevSampler, texCoord + vec2(0.0, px.y)).rgb + texture(PrevSampler, texCoord - vec2(0.0, px.y)).rgb) * 0.15;
    vec4 now = texture(InSampler, texCoord);
    float change = smoothstep(0.015, 0.12, length(now.rgb - centre));
    vec3 before = mix(centre, soft, change);
    fragColor = vec4(mix(now.rgb, before, keep * mix(0.35, 1.0, change)), now.a);
}
