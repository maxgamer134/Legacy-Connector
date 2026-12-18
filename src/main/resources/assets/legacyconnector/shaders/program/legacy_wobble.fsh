#version 150

// Legacy Connector: wobbling picture whose hues cycle with time.
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform float Time;
uniform vec2 Frequency;
uniform vec2 WobbleAmount;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

vec3 toHsv(vec3 c) {
    float hi = max(c.r, max(c.g, c.b));
    float span = hi - min(c.r, min(c.g, c.b));
    if (span == 0.0) return vec3(0.0, 0.0, hi);
    float h;
    if (c.r >= hi) h = (c.g - c.b) / span;
    else if (c.g >= hi) h = 2.0 + (c.b - c.r) / span;
    else h = 4.0 + (c.r - c.g) / span;
    return vec3(fract(h / 6.0), span / hi, hi);
}

vec3 toRgb(vec3 hsv) {
    vec3 pure = clamp(abs(fract(hsv.x + vec3(0.0, 2.0, 1.0) / 3.0) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
    return ((pure - 1.0) * hsv.y + 1.0) * hsv.z;
}

void main() {
    float t = Time * 6.283185307;
    vec2 offset = vec2(sin(texCoord.y * Frequency.x + t), cos(texCoord.x * Frequency.y + t)) * WobbleAmount;
    vec3 hsv = toHsv(texture(DiffuseSampler, texCoord + offset).rgb);
    hsv.x = fract(hsv.x + Time);
    fragColor = vec4(toRgb(hsv), 1.0);
}
