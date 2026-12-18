#version 150

// Legacy Connector: the "fxaa" vertex stage of the vanilla post programs (Minecraft 1.7.10 to 1.20.1), which 1.21.1 dropped.
// Mods' own program definitions name it; written for the layer (same outputs as the old stage).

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
