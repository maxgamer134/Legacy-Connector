#version 150

// Legacy Connector: brightening blobs: the maximum over a disc of the given radius.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec4 at(vec2 texels) {
    return texture(DiffuseSampler, texCoord + texels * oneTexel);
}

uniform float Radius;

void main() {
    vec4 m = at(vec2(0.0));
    for (float u = 0.0; u <= Radius; u += 1.0) {
        for (float v = 0.0; v <= Radius; v += 1.0) {
            if (length(vec2(u, v)) > Radius) continue;
            m = max(m, max(max(at(vec2(-u, -v)), at(vec2(u, v))), max(at(vec2(-u, v)), at(vec2(u, -v)))));
        }
    }
    fragColor = vec4(m.rgb, 1.0);
}
