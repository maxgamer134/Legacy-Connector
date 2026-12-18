#version 150

// Legacy Connector: NTSC composite decoding: windowed-sinc filters split luma (notch around the subcarrier) and the I/Q chroma back out.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform sampler2D BaseSampler;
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

const float NOTCH_HALF_WIDTH = 2.0;
const float LUMA_CUTOFF = 6.0;
const float I_CUTOFF = 1.2;
const float Q_CUTOFF = 0.6;
const float TAPS = 83.0;

// sin(x)/x with its limit at 0
vec4 sinc(vec4 x) {
    // a selection, not a blend: sin(0)/0 is NaN, and NaN times a zero weight stays NaN
    return mix(sin(x) / x, vec4(1.0), equal(x, vec4(0.0)));
}

void main() {
    float dt = LINE_TIME / (InSize.x * 4.0);
    float lowNotch = (CARRIER - NOTCH_HALF_WIDTH) * dt, highNotch = (CARRIER + NOTCH_HALF_WIDTH) * dt;
    float lumaF = LUMA_CUTOFF * dt, iF = I_CUTOFF * dt, qF = Q_CUTOFF * dt;
    vec4 y = vec4(0.0), i = vec4(0.0), q = vec4(0.0);
    for (float n = -41.0; n < 42.0; n += 4.0) {
        vec4 k = n + vec4(0.0, 1.0, 2.0, 3.0);
        vec4 xs = texCoord.x + oneTexel.x * 0.25 * k;
        vec4 composite = texture(DiffuseSampler, vec2(xs.x, texCoord.y)) * SIGNAL_RANGE + SIGNAL_MIN;
        vec4 phase = TAU * CARRIER * LINE_TIME * (xs + texCoord.y * InSize.y + 0.5);
        vec4 window = 0.54 + 0.46 * cos(TAU / TAPS * k);
        vec4 lumaKernel = 2.0 * lowNotch * sinc(TAU * lowNotch * k) - 2.0 * highNotch * sinc(TAU * highNotch * k) + 2.0 * lumaF * sinc(TAU * lumaF * k);
        y += composite * window * lumaKernel;
        i += composite * cos(phase) * window * 2.0 * iF * sinc(TAU * iF * k);
        q += composite * sin(phase) * window * 2.0 * qF * sinc(TAU * qF * k);
    }
    vec3 yiq = vec3(dot(y, vec4(1.0)), 2.0 * dot(i, vec4(1.0)), 2.0 * dot(q, vec4(1.0)));
    fragColor = vec4(dot(yiq, vec3(1.0, 0.956, 0.621)), dot(yiq, vec3(1.0, -0.272, -0.647)), dot(yiq, vec3(1.0, -1.106, 1.703)), 1.0);
}
