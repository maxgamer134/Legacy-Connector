#version 150

// Legacy Connector: the edge pass for post chains that name the vanilla "sobel" program, which the modern game no longer ships.
// Despite its name the 1.7.10-1.20.1 program was a clamped four-neighbour difference (the pixel minus each direct neighbour, summed):
// bright edges on black, coloured by the channel that changes. Written for the layer to give the same picture.

uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec4 c = texture(DiffuseSampler, texCoord);
    vec4 neighbours = texture(DiffuseSampler, texCoord - vec2(oneTexel.x, 0.0)) + texture(DiffuseSampler, texCoord + vec2(oneTexel.x, 0.0))
                    + texture(DiffuseSampler, texCoord - vec2(0.0, oneTexel.y)) + texture(DiffuseSampler, texCoord + vec2(0.0, oneTexel.y));
    fragColor = vec4(clamp(4.0 * c - neighbours, 0.0, 1.0).rgb, 1.0);
}
