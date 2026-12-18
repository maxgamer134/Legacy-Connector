#version 150

// Legacy Connector: darkening blobs: the minimum of the pixel and its neighbours within two texels.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec4 at(vec2 texels) {
    return texture(DiffuseSampler, texCoord + texels * oneTexel);
}

void main() {
    vec4 m = at(vec2(0.0));
    for (int dy = -1; dy <= 1; dy++)
        for (int dx = -1; dx <= 1; dx++)
            m = min(m, at(vec2(dx, dy)));
    m = min(m, min(min(at(vec2(0.0, -2.0)), at(vec2(0.0, 2.0))), min(at(vec2(-2.0, 0.0)), at(vec2(2.0, 0.0)))));
    fragColor = vec4(m.rgb, 1.0);
}
