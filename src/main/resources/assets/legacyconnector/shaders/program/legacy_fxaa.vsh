#version 150

// Legacy Connector: FXAA vertex stage (centre and shifted corner coordinates).
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

in vec4 Position;

uniform mat4 ProjMat;
uniform vec2 OutSize;
uniform float SubPixelShift;

out vec2 texCoord;
out vec4 posPos;

void main() {
    vec4 clip = ProjMat * vec4(Position.xy, 0.0, 1.0);
    gl_Position = vec4(clip.xy, 0.2, 1.0);
    texCoord = Position.xy / OutSize;
    posPos = vec4(texCoord, texCoord - (0.5 + SubPixelShift) / OutSize);
}
