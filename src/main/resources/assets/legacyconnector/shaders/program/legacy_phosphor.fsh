#version 150

// Legacy Connector: phosphor persistence: the brighter of the new frame and the previous one faded by the persistence factor.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;
uniform vec3 Phosphor;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec3 now = texture(DiffuseSampler, texCoord).rgb;
    vec3 before = texture(PrevSampler, texCoord).rgb;
    fragColor = vec4(max(before * Phosphor, now), 1.0);
}
