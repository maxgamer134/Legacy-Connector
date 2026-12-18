#version 150

// Legacy Connector: sharpened outlines: the pixel minus the sum of its differences to four neighbours.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec4 at(vec2 texels) {
    return texture(DiffuseSampler, texCoord + texels * oneTexel);
}

void main() {
    vec4 c = at(vec2(0.0));
    vec4 diff = 4.0 * c - at(vec2(0.0, -1.0)) - at(vec2(1.0, 0.0)) - at(vec2(-1.0, 0.0)) - at(vec2(0.0, 1.0));
    fragColor = vec4(clamp(c.rgb - diff.rgb, 0.0, 1.0), 1.0);
}
