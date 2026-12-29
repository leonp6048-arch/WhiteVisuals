/** Bereich um die Hand, in dem ein Hand-Effekt etwas ändern kann (grobe Maske aus hand_spread) */
bool handArea(sampler2D mask, vec2 uv) {
    vec2 near = texture(mask, uv).rg;
    return max(near.r, near.g) >= 0.01;
}
