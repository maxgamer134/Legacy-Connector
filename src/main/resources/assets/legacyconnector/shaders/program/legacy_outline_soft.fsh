#version 150

// Legacy Connector: pencil look: quantised grey levels darkened along edges (differences within two texels).
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec4 at(vec2 texels) {
    return texture(DiffuseSampler, texCoord + texels * oneTexel);
}

uniform float LumaRamp;
uniform float LumaLevel;

const vec4 GRAY = vec4(0.3, 0.59, 0.11, 0.0);

void main() {
    vec4 c = at(vec2(0.0));
    vec4 edges = vec4(0.0);
    // the four directions the 1.x program sampled, one and two steps out
    vec2 dirs[4] = vec2[](vec2(0.0, -1.0), vec2(1.0, 0.0), vec2(-1.0, 0.0), vec2(0.0, 1.0));
    for (int d = 0; d < 4; d++)
        edges += abs(c - at(dirs[d])) + abs(c - at(dirs[d] * 2.0));
    float edge = 1.0 - dot(clamp(edges, 0.0, 1.0), GRAY);
    float luma = dot(c + (c - pow(c, vec4(LumaRamp))), GRAY);
    luma -= fract(luma * LumaLevel) / LumaLevel;
    luma *= LumaLevel / (LumaLevel - 1.0);
    luma *= edge;
    fragColor = vec4(vec3(luma), 1.0);
}
