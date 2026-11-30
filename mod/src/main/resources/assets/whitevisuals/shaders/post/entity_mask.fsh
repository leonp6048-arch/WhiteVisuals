#version 330

// Grobe Maske 192×108: liegt in diesem Block eine umrandete Gestalt? Nur in ihrer Nähe gibt es etwas zu zeichnen.
uniform sampler2D InSampler;

out vec4 fragColor;

void main() {
    ivec2 size = textureSize(InSampler, 0), grid = ivec2(192, 108), cell = ivec2(gl_FragCoord.xy);
    ivec2 from = cell * size / grid, to = min(size, ((cell + 1) * size + grid - 1) / grid);
    float found = 0.0;
    for (int y = from.y; y < to.y && found == 0.0; y++) {
        for (int x = from.x; x < to.x; x++) {
            if (texelFetch(InSampler, ivec2(x, y), 0).a > 0.5) {
                found = 1.0;
                break;
            }
        }
    }
    fragColor = vec4(found, found, 0.0, 1.0);
}
