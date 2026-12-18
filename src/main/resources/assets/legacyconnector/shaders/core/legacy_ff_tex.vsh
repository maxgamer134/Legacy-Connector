#version 150

// Legacy geometry in the position / texture / colour format (see legacy_ff.fsh).

#moj_import <fog.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
// eye-space clip planes (glClipPlane) as columns, four in A and two in B; a disabled plane is (0, 0, 0, 1)
uniform mat4 LegacyClipA;
uniform mat4 LegacyClipB;
// texture coordinates generated per fragment: (s, t, r, q) = LegacyTexA * (u, v, 0, 1) + LegacyTexB * (position, 1), divided by q
// in the fragment shader as GL does (texgen planes and the texture matrix; identity and zero for plain texturing)
uniform mat4 LegacyTexA;
uniform mat4 LegacyTexB;

out float vertexDistance;
out float eyeDepth;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec4 texProj;
out vec4 clipA;
out vec2 clipB;

void main() {
    vec4 eye = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * eye;
    clipA = eye * LegacyClipA;
    clipB = (eye * LegacyClipB).xy;
    vertexDistance = fog_distance(Position, FogShape);
    eyeDepth = abs(eye.z);
    vertexColor = Color;
    lightMapColor = vec4(1.0);
    overlayColor = vec4(1.0);
    texProj = LegacyTexA * vec4(UV0, 0.0, 1.0) + LegacyTexB * vec4(Position, 1.0);
}
