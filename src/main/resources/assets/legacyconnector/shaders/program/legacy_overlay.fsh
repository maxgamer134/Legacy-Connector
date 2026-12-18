#version 150

// Legacy Connector: a mosaic of the picture through a colour matrix, under an overlay texture.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform sampler2D OverlaySampler;
uniform vec2 InSize;
uniform float MosaicSize;
uniform vec3 RedMatrix;
uniform vec3 GreenMatrix;
uniform vec3 BlueMatrix;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 cells = InSize / MosaicSize;
    vec3 base = texture(DiffuseSampler, texCoord - fract(texCoord * cells) / cells).rgb;
    vec3 mapped = vec3(dot(base, RedMatrix), dot(base, GreenMatrix), dot(base, BlueMatrix));
    vec3 overlay = texture(OverlaySampler, vec2(texCoord.x, 1.0 - texCoord.y)).rgb;
    // the 1.x program forced the overlay's alpha to 1 before mixing, so the overlay covers the mapped picture
    fragColor = vec4(mix(mapped, overlay, 1.0), 1.0);
}
