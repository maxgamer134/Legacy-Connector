#version 150

// Legacy Connector: the core program of the POSITION_TEX_LIGHTMAP_COLOR vertex format, which 1.20.5 dropped together with its getter.
// 1.16.5 immediate-mode draws in that format use it. Written for the layer; like the 1.17-1.20.4 program it takes the texture and the
// vertex colour, and reads but does not apply the lightmap coordinates.

in vec3 Position;
in vec2 UV0;
in ivec2 UV2;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord0;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    vertexColor = Color;
}
