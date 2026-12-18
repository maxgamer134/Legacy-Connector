#version 150

// Legacy Connector: CRT look: pincushion distortion (outside the tube discarded), scanlines and a raised black level.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

const float PINCUSHION = 0.02;
const float SCANLINE_STRENGTH = 0.8;
const vec3 BLACK_FLOOR = vec3(0.05);
const vec3 GAMMA = vec3(0.8);

void main() {
    vec3 c = texture(DiffuseSampler, texCoord).rgb;
    vec2 centred = texCoord * 2.0 - 1.0;
    float r2 = dot(centred, centred);
    vec2 tube = texCoord * (1.0 - PINCUSHION * 0.2) + PINCUSHION * 0.1 + centred * PINCUSHION * r2;
    if (any(lessThan(tube, vec2(0.0))) || any(greaterThan(tube, vec2(1.0)))) discard;
    float wave = sin(tube.y * InSize.y * 0.25 * 3.1415926535);
    float scan = mix(1.0, (wave * wave + 1.0) * 0.5, SCANLINE_STRENGTH);
    vec3 lit = BLACK_FLOOR + (1.0 - BLACK_FLOOR) * (c * scan);
    fragColor = vec4(pow(lit, GAMMA), 1.0);
}
