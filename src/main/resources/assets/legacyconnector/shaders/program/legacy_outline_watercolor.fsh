#version 150

// Legacy Connector: watercolour outlines: grey level of the summed luma differences within two texels.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec4 at(vec2 texels) {
    return texture(DiffuseSampler, texCoord + texels * oneTexel);
}

uniform float LumaRamp;

const vec4 GRAY = vec4(0.3, 0.59, 0.11, 0.0);

void main() {
    vec4 c = at(vec2(0.0));
    vec2 taps[12] = vec2[](vec2(0.0, -1.0), vec2(1.0, 0.0), vec2(-1.0, 0.0), vec2(0.0, 1.0),
                           vec2(0.0, -2.0), vec2(2.0, 0.0), vec2(-2.0, 0.0), vec2(0.0, 2.0),
                           vec2(-1.0, -1.0), vec2(1.0, -1.0), vec2(-1.0, 1.0), vec2(1.0, 1.0));
    float sum = 0.0;
    for (int t = 0; t < 12; t++) sum += dot(abs(c - at(taps[t])), GRAY);
    fragColor = vec4(vec3(clamp(sum, 0.0, 1.0)), 1.0);
}
