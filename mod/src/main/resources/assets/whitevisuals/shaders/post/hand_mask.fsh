#version 330

// Grobe Maske 192×108: liegt in diesem Block irgendein Bildpunkt der Ego-Hand? Der Hand-Shader rechnet dann nur dort,
// wo Rand, Leuchten oder Flammen ankommen können, statt in jedem Bildpunkt danach zu suchen.
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

out vec4 fragColor;

void main() {
    float limit = texelFetch(ParamsSampler, ivec2(4, 0), 0).r > 0.5 ? 0.62 : 0.99999;
    ivec2 size = textureSize(InDepthSampler, 0), grid = ivec2(192, 108), cell = ivec2(gl_FragCoord.xy);
    ivec2 from = cell * size / grid, to = min(size, ((cell + 1) * size + grid - 1) / grid);
    float found = 0.0;
    for (int y = from.y; y < to.y && found == 0.0; y++) {
        for (int x = from.x; x < to.x; x++) {
            if (texelFetch(InDepthSampler, ivec2(x, y), 0).r < limit) {
                found = 1.0;
                break;
            }
        }
    }
    fragColor = vec4(found, found, 0.0, 1.0);
}
