#version 330

#moj_import <whitevisuals:neonsky.glsl>

// Neon-Himmel, Durchgang 2: Black Hole, Sterne und Farbe in voller Auflösung hinter der Welt.
// Gerechnet wird mit Licht über 1, erst am Ende sättigt es weich: helle Stellen brennen weiß aus und behalten einen farbigen Saum.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D GlowSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 base = texture(InSampler, texCoord);
    if (texture(InDepthSampler, texCoord).r < 1.0) discard; // sky_copy lässt die Welt ebenfalls aus
    vec3 d = skyRay(texCoord);
    float time = skyTime(), hidden = 0.0;
    vec3 sky = skyMode() == 0 ? develop(blackHole(d, skyShare(3), time, hidden)) : texture(GlowSampler, texCoord).rgb;
    if (skyMode() == 1) { // Polarlicht ist weich: vier Nachbarn glätten das Korn der wenigen Schichten
        vec2 o = 1.5 / vec2(textureSize(GlowSampler, 0));
        sky = 0.25 * (texture(GlowSampler, texCoord + o).rgb + texture(GlowSampler, texCoord - o).rgb + texture(GlowSampler, texCoord + vec2(o.x, -o.y)).rgb + texture(GlowSampler, texCoord + vec2(-o.x, o.y)).rgb);
    }
    float cover = max(hidden, clamp(max(sky.r, max(sky.g, sky.b)) * 1.2, 0.0, 1.0));
    if (skyMode() == 8) cover = smoothstep(0.3, 0.75, sky.r); // Tag: Sterne stehen im Blau, nicht in den weißen Bändern
    if (skyMode() > 8) { // ziehende Wolken decken Sonne, Mond und Sterne zu; davor zucken Blitze
        cover = hidden = 1.0;
        sky += bolt(d, time, length(fwidth(d))) * vec3(0.88, 0.92, 1.0);
    }
    sky += stars(d, skyShare(4), skyShare(5), time, length(fwidth(d))) * (1.0 - cover) * smoothstep(0.0, 0.12, d.y) * min(skyShare(1), 1.0);
    sky = mix(vec3(dot(sky, vec3(0.299, 0.587, 0.114))), sky, skyShare(6));
    sky = mix(sky, sky * raw(12) * 1.15, skyShare(7));
    sky += (hash(gl_FragCoord.xy + fract(time) * 61.0) - 0.5) / 255.0; // gegen Streifen in weichen Verläufen
    // Sonne und Mond des Spiels bleiben (der Himmel darunter ist schwarz); ein Shaderpack bringt einen eigenen Himmel mit, der wird ersetzt
    vec3 done = (int(raw(8).b * 255.0 + 0.5) & 2) != 0 ? sky : sky + base.rgb * (1.0 - hidden);
    fragColor = vec4(mix(base.rgb, done, raw(13).r), base.a);
}
