#version 150

// Legacy Connector: the picture brightened where the outline input is bright.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform sampler2D OutlineSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec3 base = texture(DiffuseSampler, texCoord).rgb;
    vec3 outline = texture(OutlineSampler, texCoord).rgb;
    fragColor = vec4(base * (1.0 + 0.75 * outline), 1.0);
}
