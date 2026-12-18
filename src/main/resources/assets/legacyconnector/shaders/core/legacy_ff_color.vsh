#version 150

// Untextured legacy geometry in the position / colour format (see legacy_ff.fsh).

#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
// eye-space clip planes (glClipPlane) as columns, four in A and two in B; a disabled plane is (0, 0, 0, 1)
uniform mat4 LegacyClipA;
uniform mat4 LegacyClipB;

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
    texProj = vec4(0.0, 0.0, 0.0, 1.0);
}
