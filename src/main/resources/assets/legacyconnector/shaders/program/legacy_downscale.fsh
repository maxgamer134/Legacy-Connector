#version 150

// Legacy Connector: box filter of a 2x2 texel block.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec4 at(vec2 texels) {
    return texture(DiffuseSampler, texCoord + texels * oneTexel);
}

void main() {
    fragColor = vec4(0.25 * (at(vec2(0.0)) + at(vec2(1.0, 0.0)) + at(vec2(0.0, 1.0)) + at(vec2(1.0))).rgb, 1.0);
}
