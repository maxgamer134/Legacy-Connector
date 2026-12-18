#version 150

// Legacy Connector: full-screen pass vertex stage (texture coordinate from the quad, one texel of the input).
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

in vec4 Position;

uniform mat4 ProjMat;
uniform vec2 InSize;
uniform vec2 OutSize;

out vec2 texCoord;
out vec2 oneTexel;

void main() {
    vec4 clip = ProjMat * vec4(Position.xy, 0.0, 1.0);
    gl_Position = vec4(clip.xy, 0.2, 1.0);
    texCoord = clip.xy * 0.5 + 0.5;
    oneTexel = 1.0 / InSize;
}
