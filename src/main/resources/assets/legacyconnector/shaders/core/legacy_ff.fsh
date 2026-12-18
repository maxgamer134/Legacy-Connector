#version 150

// Fixed-function stand-in for legacy (1.7.10 / 1.12.2) geometry whose GL state the modern render types cannot express: the alpha test
// with any comparison and reference (or none), and GL fog (none, the frame's fog, or the legacy code's own linear / exp / exp2 fog by
// eye depth), projective texture coordinates divided per fragment, and user clip planes. Texture, vertex colour, overlay and lightmap combine as in the vanilla entity shaders. See LegacyFixedFunction.

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
// x: alpha comparison (GL function - GL_NEVER), y: reference, z: 1 when textured
uniform vec4 LegacyAlpha;
// x: fog mode (0 none, 1 frame fog, 2 frame fog fading to nothing, 3 linear, 4 exp, 5 exp2), y: start, z: end, w: density
uniform vec4 LegacyFog;
uniform vec4 LegacyFogColor;

in float vertexDistance;
in float eyeDepth;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec4 texProj;
// signed distances to the legacy clip planes (glClipPlane): GL dropped what lies on the negative side
in vec4 clipA;
in vec2 clipB;

out vec4 fragColor;

bool alphaPasses(float a) {
    int f = int(LegacyAlpha.x + 0.5);
    float r = LegacyAlpha.y;
    if (f == 7) return true;
    if (f == 0) return false;
    if (f == 1) return a < r;
    if (f == 2) return abs(a - r) < 0.5 / 255.0;
    if (f == 3) return a <= r;
    if (f == 4) return a > r;
    if (f == 5) return abs(a - r) >= 0.5 / 255.0;
    return a >= r;
}

void main() {
    if (any(lessThan(clipA, vec4(0.0))) || any(lessThan(clipB, vec2(0.0)))) discard;
    vec4 color = vertexColor * ColorModulator;
    if (LegacyAlpha.z > 0.5) color *= texture(Sampler0, texProj.xy / texProj.w);
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;
    if (!alphaPasses(color.a)) discard;
    int mode = int(LegacyFog.x + 0.5);
    if (mode == 1) {
        color = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
    } else if (mode == 2) {
        color *= linear_fog_fade(vertexDistance, FogStart, FogEnd);
    } else if (mode >= 3) {
        float f;
        if (mode == 3) f = LegacyFog.z == LegacyFog.y ? 1.0 : (LegacyFog.z - eyeDepth) / (LegacyFog.z - LegacyFog.y);
        else if (mode == 4) f = exp(-LegacyFog.w * eyeDepth);
        else f = exp(-(LegacyFog.w * eyeDepth) * (LegacyFog.w * eyeDepth));
        color.rgb = mix(LegacyFogColor.rgb, color.rgb, clamp(f, 0.0, 1.0));
    }
    fragColor = color;
}
