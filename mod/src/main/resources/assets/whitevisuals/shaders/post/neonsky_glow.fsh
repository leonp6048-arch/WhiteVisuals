#version 330

#moj_import <whitevisuals:neonsky.glsl>

// Neon-Himmel, Durchgang 1: die teuren weichen Flächen in kleiner Auflösung. Das Schwarze Loch hat scharfe Kanten und entsteht erst in neonsky.fsh.
in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 d = skyRay(texCoord);
    int mode = skyMode();
    float size = skyShare(3), time = skyTime();
    vec3 sky = vec3(0.0);
    if (mode == 4) sky = sunset(d, size);
    else if (mode == 8) sky = auroraDay(d, size, time);
    else if (mode > 8) sky = flow(d, size, time, mode - 9);
    else if (mode == 0 || d.y < -0.16) sky = vec3(0.0); // unter dem Horizont ist jeder Himmel schwarz
    else if (mode == 1) sky = aurora(d, size, time);
    else if (mode == 2) sky = nebula(d, time);
    else if (mode == 3) sky = galaxy(d, size, time);
    else if (mode == 5) sky = lava(d, size, time);
    else if (mode == 6) sky = cosmos(d, size, time);
    else sky = halloween(d, size, time);
    fragColor = vec4(develop(sky) + (hash(gl_FragCoord.xy + fract(time) * 61.0) - 0.5) / 255.0, 1.0);
}
