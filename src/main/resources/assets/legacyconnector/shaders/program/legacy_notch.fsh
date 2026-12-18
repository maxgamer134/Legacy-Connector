#version 150

// Legacy Connector: half resolution with an ordered dither and a 3-3-2 bit palette.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform sampler2D DitherSampler;
uniform vec2 InSize;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec2 cells = InSize * 0.5;
    vec2 uv = floor(texCoord * cells) / cells;
    vec4 dither = texture(DitherSampler, uv * cells * 0.25);
    vec4 c = texture(DiffuseSampler, uv) + dither * vec4(1.0 / 12.0, 1.0 / 12.0, 1.0 / 6.0, 1.0);
    vec3 levels = vec3(8.0, 8.0, 4.0);
    fragColor = vec4(floor(c.rgb * levels) / levels, 1.0);
}
