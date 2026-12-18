#version 150

// Legacy Connector: the "downscale" vertex stage of the vanilla post programs (Minecraft 1.7.10 to 1.20.1), which 1.21.1 dropped.
// Mods' own program definitions name it; written for the layer (same outputs as the old stage).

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
