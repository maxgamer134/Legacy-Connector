#version 150

// Legacy Connector: colour channels shifted and scaled apart (misconverged CRT guns).
// Written for the layer; stands in for the program of the same name that Minecraft 1.7.10 to 1.20.1 shipped and 1.21.1 dropped.

uniform sampler2D DiffuseSampler;
uniform vec3 ConvergeX;
uniform vec3 ConvergeY;
uniform vec3 RadialConvergeX;
uniform vec3 RadialConvergeY;

in vec2 texCoord;
in vec2 oneTexel;

out vec4 fragColor;

void main() {
    vec3 xs = texCoord.x * RadialConvergeX + ConvergeX * oneTexel.x - (RadialConvergeX - 1.0) * 0.5;
    vec3 ys = texCoord.y * RadialConvergeY + ConvergeY * oneTexel.y - (RadialConvergeY - 1.0) * 0.5;
    fragColor = vec4(texture(DiffuseSampler, vec2(xs.r, ys.r)).r,
                     texture(DiffuseSampler, vec2(xs.g, ys.g)).g,
                     texture(DiffuseSampler, vec2(xs.b, ys.b)).b, 1.0);
}
