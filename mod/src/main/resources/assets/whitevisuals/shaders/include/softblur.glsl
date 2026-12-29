// Weichzeichner der Masken für aura.glsl, erst waagerecht, dann senkrecht. Farbe ist mit der Deckkraft vormultipliziert.
uniform sampler2D InSampler;
uniform sampler2D ParamsSampler;
uniform sampler2D ScreenSampler; // nur für das Seitenverhältnis

layout(std140) uniform SoftConfig {
    vec2 Axis;
    float Kind; // 0 Hand, 1 Feuer an Gestalten, 2 Leuchten an Gestalten
};

in vec2 texCoord;

out vec4 fragColor;

#moj_import <whitevisuals:reach.glsl>

#ifdef MASKED
uniform sampler2D NearSampler;
#moj_import <whitevisuals:handarea.glsl>
#endif

void main() {
#ifdef MASKED
    if (!handArea(NearSampler, texCoord)) { // so weit reicht der Weichzeichner nicht
        fragColor = vec4(0.0);
        return;
    }
#endif
    vec2 screen = vec2(textureSize(ScreenSampler, 0));
    float radius = softRadius(int(Kind + 0.5));
    vec2 go = Axis * vec2(screen.y / screen.x, 1.0) * radius / 14.0;
    vec4 sum = vec4(0.0);
    float total = 0.0;
    for (int i = -14; i <= 14; i++) {
        float x = float(i) / 14.0, weight = exp(-x * x * 3.2) - 0.04;
        sum += texture(InSampler, texCoord + go * float(i)) * weight;
        total += weight;
    }
    fragColor = sum / total;
}
