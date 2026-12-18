#version 150

// Legacy Connector: NTSC composite encoding: YIQ modulated onto the colour subcarrier, four samples per texel packed into RGBA.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

const float TAU = 6.283185307;
// colour subcarrier frequency (MHz) and active line time (microseconds) of NTSC; the composite range the encoded signal is packed into
const float CARRIER = 3.59754545;
const float LINE_TIME = 52.6;
const float SIGNAL_MIN = -1.1183;
const float SIGNAL_RANGE = 3.2366;

void main() {
    vec4 signal;
    for (int i = 0; i < 4; i++) {
        vec2 uv = texCoord + vec2(oneTexel.x * 0.25 * float(i), 0.0);
        vec3 rgb = texture(DiffuseSampler, uv).rgb;
        float y = dot(rgb, vec3(0.299, 0.587, 0.114));
        float iC = dot(rgb, vec3(0.595716, -0.274453, -0.321263));
        float qC = dot(rgb, vec3(0.211456, -0.522591, 0.31135));
        float phase = (uv.y * InSize.y + 0.5 + uv.x) * TAU * LINE_TIME * CARRIER;
        signal[i] = y + iC * cos(phase) + qC * sin(phase);
    }
    fragColor = (signal - SIGNAL_MIN) / SIGNAL_RANGE;
}
