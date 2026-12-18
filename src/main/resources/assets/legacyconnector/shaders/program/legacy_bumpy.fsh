#version 150

// Legacy Connector: embossed look: brightness scaled by how the colour direction differs from the neighbours above and to the right.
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
    vec4 n = normalize(c);
    float slope = dot(n, normalize(at(vec2(0.0, -1.0)))) - dot(n, normalize(at(vec2(0.0, 1.0))))
                + dot(n, normalize(at(vec2(1.0, 0.0)))) - dot(n, normalize(at(vec2(-1.0, 0.0))));
    fragColor = vec4((c * clamp(1.0 + 64.0 * slope, 0.5, 2.0)).rgb, 1.0);
}
