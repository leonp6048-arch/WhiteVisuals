#version 330

// Atmosphäre: tiefer Dunst über dem Boden (nach Blickhöhe und Tiefe) und Sonnenstrahlen vom Himmel um die Sonne.
uniform sampler2D InSampler;
uniform sampler2D InDepthSampler;
uniform sampler2D ParamsSampler;

in vec2 texCoord;

out vec4 fragColor;

float decode(vec3 v) {
    return (v.r * 255.0 * 256.0 + v.g * 255.0) / 65535.0;
}

float hash21(vec2 p) {
    vec3 a = fract(p.xyx * vec3(0.1031,0.1030,0.0973));
    a += dot(a, a.yzx + 33.33);
    return fract((a.x + a.y) * a.z);
}

float lunarNoise(vec2 p) {
    vec2 i = floor(p), f = smoothstep(vec2(0), vec2(1), fract(p));
    return mix(mix(hash21(i), hash21(i+vec2(1,0)), f.x),
               mix(hash21(i+vec2(0,1)), hash21(i+1.0), f.x), f.y);
}

// One drifting particle per cell. Periodic coordinates keep the minute and yaw wraps seamless.
float dust(vec2 uv, float grid, float yaw, float cycles, float time, float pixel, bool closeUp) {
    vec2 p = uv * grid + vec2(yaw * cycles, time * (closeUp ? 7.0 : 13.0));
    vec2 id = mod(floor(p), vec2(cycles, closeUp ? 7.0 : 13.0));
    float a = hash21(id), b = hash21(id + 81.7);
    float phase = 6.2831853 * (time * 3.0 + a);
    vec2 offset = (vec2(hash21(id+17.3),hash21(id+52.0))-0.5) * 0.48 + vec2(sin(phase), cos(phase*2.0)) * 0.076;
    float d = length(fract(p)-0.5-offset);
    float r = closeUp ? 0.037 + 0.119*b*b : 0.013 + 0.044*b;
    float blur = max(pixel * grid * 0.82, r * 0.25);
    float disc = 1.0 - smoothstep(r-blur, r+blur, d);
    float ring = 1.0 - smoothstep(0.0, blur*1.35, abs(d-r*0.83));
    return (closeUp ? disc*0.39 + ring*0.57 : disc + 0.21*exp(-d*19.0))
        * smoothstep(0.08,0.57,a) * (0.73+0.27*sin(phase+b*31.0));
}

// Ort im Blickraum (x rechts, y oben, z nach vorn negativ)
vec3 place(vec2 uv, vec2 slope, float far) {
    float z = texture(InDepthSampler, uv).r * 2.0 - 1.0;
    return vec3((uv - 0.5) * 2.0 * slope, -1.0) * (0.1 * far) / (far + 0.05 - z * (far - 0.05));
}

// 1 = Fläche zeigt nach oben
float upward(vec2 uv, vec2 slope, float far, float tilt) {
    vec2 px = 1.0 / vec2(textureSize(InDepthSampler, 0));
    vec3 p = place(uv, slope, far);
    vec3 l = p - place(uv - vec2(px.x, 0.0), slope, far), r = place(uv + vec2(px.x, 0.0), slope, far) - p;
    vec3 d = p - place(uv - vec2(0.0, px.y), slope, far), u = place(uv + vec2(0.0, px.y), slope, far) - p;
    vec3 n = normalize(cross(dot(l, l) < dot(r, r) ? l : r, dot(d, d) < dot(u, u) ? d : u));
    return smoothstep(0.75, 0.92, dot(n, vec3(0.0, sqrt(max(0.0, 1.0 - tilt * tilt)), -tilt)));
}

float ghost(vec2 v, float r) {
    return 1.0 - smoothstep(0.65*r, r, length(v));
}

void main() {
    vec4 base = texture(InSampler, texCoord);
    vec3 haze = texelFetch(ParamsSampler, ivec2(0, 0), 0).rgb;     // Dunstfarbe
    vec3 rayColor = texelFetch(ParamsSampler, ivec2(1, 0), 0).rgb; // Farbe der Strahlen
    float sunX = decode(texelFetch(ParamsSampler, ivec2(2, 0), 0).rgb) * 3.0 - 1.0;
    float sunY = decode(texelFetch(ParamsSampler, ivec2(3, 0), 0).rgb) * 3.0 - 1.0;
    vec3 setup = texelFetch(ParamsSampler, ivec2(4, 0), 0).rgb;    // Dichte, Höhe, Strahlen
    vec3 view = texelFetch(ParamsSampler, ivec2(5, 0), 0).rgb;     // Blick nach oben (sin Neigung), tan halbes Sichtfeld, Sonne sichtbar
    vec3 setup2 = texelFetch(ParamsSampler, ivec2(6, 0), 0).rgb;   // Far (×4096), Sättigung, Weichheit
    vec3 extra = texelFetch(ParamsSampler, ivec2(7, 0), 0).rgb; // Sichtweite (×1024), Sonnenhof, Horizont-Tönung
    float viewDist = max(16.0, extra.r * 1024.0);
    float depth = texture(InDepthSampler, texCoord).r;
    float far = max(16.0, setup2.r * 4096.0), near = 0.05, z = depth * 2.0 - 1.0;
    float linear = depth >= 1.0 ? far : (2.0 * near * far) / (far + near - z * (far - near));

    vec3 color = base.rgb;
    // Dunst: Höhe des Blickstrahls über dem Horizont (aus Neigung und Bildzeile), tief und weit = dicht
    float tilt = (view.r * 2.0 - 1.0);
    float elevation = tilt + (texCoord.y - 0.5) * 2.0 * view.g * 2.0;
    float low = 1.0 - smoothstep(-0.05, 0.05 + setup.g * 0.45, elevation);
    float dist = smoothstep(0.0, 0.6 + setup2.b, min(linear, viewDist) / viewDist);
    float h = clamp(low * dist * setup.r * 1.3, 0.0, 0.85);
    color = mix(color, haze, h);

    // Strahlen: radial zur Sonne helle Himmelsstellen sammeln
    if (view.b > 0.5 && setup.b > 0.002) {
        vec2 sun = vec2(sunX, sunY) * 0.5 + 0.5;
        vec2 step = (texCoord - sun) / 20.0;
        vec2 uv = texCoord;
        float light = 0.0, decay = 1.0;
        for (int i = 0; i < 20; i++) {
            uv -= step;
            float sky = texture(InDepthSampler, uv).r >= 1.0 ? 1.0 : 0.0;
            vec3 s = texture(InSampler, uv).rgb;
            light += sky * smoothstep(0.55, 1.0, dot(s, vec3(0.299, 0.587, 0.114))) * decay;
            decay *= 0.924;
        }
        light /= 20.0;
        float fall = 1.0 - smoothstep(0.0, 1.2, distance(texCoord * vec2(1.6, 1.0), sun * vec2(1.6, 1.0)));
        color += rayColor * light * setup.b * 1.35 * fall;
    }
    // Hof um die Sonne und warmes Band über dem Horizont
    if (extra.b > 0.002) color += rayColor * extra.b * 0.35 * (1.0 - smoothstep(0.0, 0.12, abs(elevation))) * (depth >= 1.0 ? 1.0 : 0.4);
    int encoded = int(texelFetch(ParamsSampler, ivec2(2, 0), 0).b * 255.0 + 0.5);
    int season = encoded & 7;
    bool night = encoded >= 8;
    if (season != 0) {
        float ground = texelFetch(ParamsSampler, ivec2(3, 0), 0).b;
        vec3 zenith = vec3(0.32, 0.58, 0.91);
        vec3 horizon = vec3(0.94, 0.98, 1.0);
        vec3 foliage = vec3(0.95, 0.97, 1.0);
        if (season == 2) {
            zenith = vec3(0.48, 0.58, 0.95);
            horizon = vec3(1.0, 0.81, 0.90);
            foliage = vec3(0.56, 0.91, 0.42);
        } else if (season == 3) {
            zenith = vec3(0.20, 0.56, 0.98);
            horizon = vec3(1.0, 0.93, 0.68);
            foliage = vec3(0.57, 0.88, 0.22);
        } else if (season == 4) {
            zenith = vec3(0.54, 0.60, 0.73);
            horizon = vec3(1.0, 0.73, 0.40);
            // dunkle Stellen rot, helle golden: Laub und Gras bekommen Tiefe statt einer Farbe
            foliage = mix(vec3(0.98, 0.33, 0.09), vec3(1.0, 0.68, 0.20), smoothstep(0.12, 0.48, dot(base.rgb, vec3(0.299, 0.587, 0.114))));
        } else if (season == 5) {
            zenith = vec3(0.115, 0.06, 0.25);
            horizon = vec3(0.88, 0.37, 0.17);
            foliage = vec3(0.47, 0.20, 0.54);
        }
        if (depth >= 0.999999) {
            vec3 sky = mix(horizon, zenith, smoothstep(-0.06, 0.62, elevation));
            if (night) sky *= vec3(0.12, 0.18, 0.36);
            float detail = dot(base.rgb, vec3(0.299, 0.587, 0.114));
            color = mix(color, sky, (season == 5 ? 0.87 : 0.66) * (1.0 - 0.50 * smoothstep(0.8, 1.0, detail)));
        } else {
            float green = smoothstep(0.01, 0.11, base.g - max(base.r * 0.90, base.b));
            float brightness = dot(base.rgb, vec3(0.299, 0.587, 0.114));
            color = mix(color, foliage * brightness * 1.48, ground * green * 0.88);
            if (season == 1) {
                // jenseits des Schneefelds liegt weiter Schnee: Grün wird mit der Entfernung weiß, nah nur bereift
                float reach = texelFetch(ParamsSampler, ivec2(10, 0), 0).b * 255.0;
                float beyond = smoothstep(reach * 0.4, reach * 0.75, linear);
                vec2 slope = vec2(float(textureSize(InSampler, 0).x) / float(textureSize(InSampler, 0).y), 1.0) * view.g * 2.0;
                float blue = base.b - mix(base.r, max(base.r, base.g), smoothstep(24.0, 56.0, linear)); // fern färbt der Nebel auch Gras bläulich
                float top = upward(texCoord, slope, far, tilt) * (1.0 - smoothstep(0.02, 0.12, blue)); // Wasser bleibt Wasser
                // ganz fern wird die Neigung aus der Tiefe zu ungenau: dort zählt nur noch der Grünton im Nebel
                float meadow = smoothstep(0.0, 0.03, base.g - base.r) * (1.0 - smoothstep(0.0, 0.07, base.b - base.g));
                top = max(top, meadow * smoothstep(reach * 0.5, reach * 0.9, linear));
                vec3 snow = min(vec3(0.97, 0.98, 1.0), vec3(brightness * 3.0));
                color = mix(color, snow, min(1.0, ground * 1.35) * max(top * beyond, green * (0.16 + 0.8 * beyond)));
            }
            if (season == 5) color = color * vec3(0.88, 0.72, 0.95) + (night ? vec3(0.016, 0.010, 0.032) : vec3(0.0));
        }
    }
    vec3 timing = texelFetch(ParamsSampler, ivec2(8,0),0).rgb;
    vec3 optics = texelFetch(ParamsSampler, ivec2(9,0),0).rgb;
    vec2 screen = vec2(textureSize(InSampler,0));
    vec2 aspect = vec2(screen.x/screen.y,1.0);
    vec2 p = (texCoord-0.5)*aspect;
    vec2 source = vec2(sunX,sunY)*0.5*aspect;
    vec2 delta = p-source;
    float d = length(delta);
    bool moon = night || season == 1;
    vec3 lightColor = moon ? (night ? vec3(0.62,0.82,1.0) : vec3(0.90,0.95,1.0)) : mix(rayColor,vec3(1.0,0.95,0.8),0.60);
    float glare = 0.0;
    if (view.b > 0.5) {
        vec2 center = source/aspect + 0.5;
        float edge = 1.0-smoothstep(0.94,1.36,max(abs(sunX),abs(sunY)));
        float openSky = 0.0;
        for(int i=0;i<5;i++){
            float a = float(i)*2.39996;
            vec2 tap = center + vec2(cos(a),sin(a))*sqrt(float(i))*0.013/aspect;
            openSky += step(0.999999,texture(InDepthSampler,clamp(tap,vec2(0.001),vec2(0.999))).r)*0.2;
        }
        glare = edge * openSky * (night ? 0.31 : 1.0);
        vec2 local = delta * max(0.55,view.g*4.0) / (moon ? 0.069 : 0.058);
        float r = length(local);
        if (depth >= 0.999999 && r < 1.1) {
            vec3 disc = vec3(1.0,0.79,0.53) + vec3(0.1,0.19,0.34)*sqrt(max(0.0,1.0-r*r));
            if(moon){
                vec3 normal = vec3(local,sqrt(max(0.0,1.0-r*r)));
                float relief = lunarNoise(local*4.2) * 0.58 + lunarNoise(local*13.0) * 0.29 + lunarNoise(local*37.0) * 0.13;
                float lighting = clamp(dot(normal,vec3(-0.3,0.32,0.9)),0.0,1.0);
                disc = mix(vec3(0.25,0.49,0.81),vec3(0.96,0.99,1.0),0.70*lighting + 0.46*relief);
                disc += vec3(0.39,0.38,0.32)*smoothstep(0.81,1.0,r);
            }
            color = mix(color,disc,1.0-smoothstep(0.95,1.035,r));
        }
        float halo = (exp(-d*6.0)*0.65+exp(-abs(r-1.0)*0.78)*0.80)*extra.g;
        color += lightColor * halo * openSky * edge * smoothstep(0.84,1.1,r);
        float angle = atan(delta.y,delta.x+0.00001);
        float streak = pow(abs(cos(5.0*angle+0.16)),22.0)*exp(-d*10.0);
        float veil = (0.45*exp(-d*2.9)+0.28*streak)*glare*optics.b;
        color = mix(color,lightColor,veil*0.7)+lightColor*veil*0.38;
        color += optics.b*glare*smoothstep(0.04,0.28,length(source))*
            (vec3(0.10,0.075,0.04)*ghost(p+source*0.32,0.046)
            +vec3(0.024,0.059,0.072)*ghost(p+source*0.84,0.092)
            +vec3(0.12,0.088,0.056)*ghost(p-source*0.44,0.023));
    }
    // Restrict lens dust to the visible light source and fade it as the camera turns away.
    float alignment = 1.0-smoothstep(0.09,0.46,length(source)*max(0.55,view.g*4.0));
    float lens = alignment * (1.0-smoothstep(0.12,0.55,d)) * clamp(glare*(night ? 3.2258 : 1.0),0.0,1.0);
    if(timing.b>0.0 && lens>0.001){
        float time = decode(timing), yaw = decode(optics);
        vec2 plane = p + vec2(0.0,tilt*0.58);
        float fine = dust(plane,31.0,yaw,97.0,time,1.0/screen.y,false);
        float nearDust = dust(plane,12.0,yaw,31.0,time,1.0/screen.y,true);
        float hazeLight = glare*exp(-d*1.9);
        float opacity = (fine*1.04+nearDust*0.86)*timing.b*(0.62+0.72*hazeLight);
        opacity *= lens*smoothstep(0.9,6.0,linear)*(night ? 0.62 : 1.0);
        vec3 points = mix(lightColor,vec3(1.0),0.73);
        color = min(color,vec3(1.0));
        float luminance = dot(color,vec3(0.299,0.587,0.114));
        points *= 1.0 - 0.30*smoothstep(0.79,0.98,luminance);
        color = mix(color,max(color,points),clamp(opacity,0.0,0.92)); // auf Schnee sonst graue Punkte
    }
    float l = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(vec3(l), color, setup2.g * 2.0);
    fragColor = vec4(color, base.a);
}
