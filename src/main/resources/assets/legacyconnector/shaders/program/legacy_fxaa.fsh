#version 150

// Legacy Connector: fast approximate anti-aliasing (luma edge search along the local gradient).
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float SpanMax;
uniform float ReduceMul;

in vec2 texCoord;
in vec4 posPos;

out vec4 fragColor;

const float REDUCE_MIN = 1.0 / 128.0;
const vec3 LUMA = vec3(0.299, 0.587, 0.114);

void main() {
    vec2 texel = 1.0 / OutSize;
    float nw = dot(texture(DiffuseSampler, posPos.zw).rgb, LUMA);
    float ne = dot(texture(DiffuseSampler, posPos.zw + vec2(texel.x, 0.0)).rgb, LUMA);
    float sw = dot(texture(DiffuseSampler, posPos.zw + vec2(0.0, texel.y)).rgb, LUMA);
    float se = dot(texture(DiffuseSampler, posPos.zw + texel).rgb, LUMA);
    float m = dot(texture(DiffuseSampler, posPos.xy).rgb, LUMA);
    float lo = min(m, min(min(nw, ne), min(sw, se)));
    float hi = max(m, max(max(nw, ne), max(sw, se)));

    vec2 dir = vec2(-((nw + ne) - (sw + se)), (nw + sw) - (ne + se));
    float reduce = max((nw + ne + sw + se) * 0.25 * ReduceMul, REDUCE_MIN);
    float scale = 1.0 / (min(abs(dir.x), abs(dir.y)) + reduce);
    dir = clamp(dir * scale, vec2(-SpanMax), vec2(SpanMax)) * texel;

    vec3 a = 0.5 * (texture(DiffuseSampler, posPos.xy + dir * (1.0 / 3.0 - 0.5)).rgb
                  + texture(DiffuseSampler, posPos.xy + dir * (2.0 / 3.0 - 0.5)).rgb);
    vec3 b = a * 0.5 + 0.25 * (texture(DiffuseSampler, posPos.xy - dir * 0.5).rgb
                             + texture(DiffuseSampler, posPos.xy + dir * 0.5).rgb);
    float lb = dot(b, LUMA);
    fragColor = vec4((lb < lo || lb > hi) ? a : b, 1.0);
}
