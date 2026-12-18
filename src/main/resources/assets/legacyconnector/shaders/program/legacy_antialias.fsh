#version 150

// Legacy Connector: soft anti-aliasing: each pixel blended towards its neighbours one and two texels away on both axes.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec4 at(vec2 texels) {
    return texture(DiffuseSampler, texCoord + texels * oneTexel);
}

vec4 towards(vec4 c, vec2 dir) {
    return mix(c, mix(at(dir), at(dir * 2.0), 0.667), 0.75);
}

void main() {
    vec4 c = at(vec2(0.0));
    vec4 horizontal = mix(towards(c, vec2(-1.0, 0.0)), towards(c, vec2(1.0, 0.0)), 0.5);
    vec4 vertical = mix(towards(c, vec2(0.0, -1.0)), towards(c, vec2(0.0, 1.0)), 0.5);
    fragColor = vec4(mix(horizontal, vertical, 0.5).rgb, 1.0);
}
