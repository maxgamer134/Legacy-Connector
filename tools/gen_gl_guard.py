#!/usr/bin/env python3
"""Generates GL11Guard: an intermediate base class of the shim's GL11 that overrides every public static gl* function of
LWJGL 3's GL11 so it does nothing (returning a default) when it is not called on the render thread.

Legacy mods call OpenGL while loading (JourneyMap, iChunUtil, ... create textures in preInit) on a mod-loading thread,
where no GL context is current; on macOS LWJGL aborts the whole JVM instead of failing the call.

usage: gen_gl_guard.py <lwjgl-opengl jar> <java home> [GL11 (guard base class of the shim GL11) | GL12 | GL13 | GL14 | GL30]
       > src/main/java/legacyconnector/v1_7_10/org/lwjgl/opengl/<GL11Guard | GL12 | ...>.java
"""
import re, subprocess, sys

jar, java_home = sys.argv[1], sys.argv[2]
cls = sys.argv[3] if len(sys.argv) > 3 else "GL11"
name_out = "GL11Guard" if cls == "GL11" else cls
out = subprocess.run([java_home + "/bin/javap", "-cp", jar, "org.lwjgl.opengl." + cls], capture_output=True, text=True, check=True).stdout
# Fixed-function entry points that LWJGL 3 exposes but a core-profile context (Minecraft 1.21) does not provide: calling
# them aborts the JVM ("function that is not available in the current context"), so they are always no-ops.
COMPAT_ONLY = re.compile(r"gl(TexEnv|TexGen|Light|LightModel|Material|ColorMaterial|Fog|ClipPlane|AlphaFunc|ShadeModel|MatrixMode|"
                         r"LoadMatrix|MultMatrix|LoadIdentity|Push|Pop|Rotate|Translate|Scale|Ortho|Frustum|Begin|End|Vertex\d|Color\d|"
                         r"Normal\d|TexCoord\d|EdgeFlag|Index|RasterPos|Rect|EvalCoord|EvalMesh|EvalPoint|Map\d|MapGrid|NewList|EndList|"
                         r"CallList|GenLists|DeleteLists|ListBase|IsList|Bitmap|DrawPixels|CopyPixels|PixelTransfer|PixelMap|PixelZoom|"
                         r"PolygonStipple|LineStipple|PassThrough|FeedbackBuffer|SelectBuffer|RenderMode|InitNames|LoadName|PushName|PopName|"
                         r"InitNames|Accum|ClearAccum|ClearIndex|IndexMask|IndexPointer|InterleavedArrays|ArrayElement|EnableClientState|"
                         r"DisableClientState|ColorPointer|VertexPointer|NormalPointer|TexCoordPointer|EdgeFlagPointer|PrioritizeTextures|"
                         r"AreTexturesResident|GetLight|GetMaterial|GetTexEnv|GetTexGen|GetClipPlane|GetMap|GetPixelMap|GetPolygonStipple|"
                         r"CallLists|MultiTexCoord|ClientActiveTexture|LoadTransposeMatrix|MultTransposeMatrix|FogCoord|SecondaryColor|WindowPos|FogCoordPointer|SecondaryColorPointer)")
# The render oracle's recorder hooks (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace, see docs/wiki/Development.md,
# "Rendering oracle"): a regenerated file keeps them. Hand-written bodies of these files (GL14.glBlendFuncSeparate, GL13.glActiveTexture and
# everything below "written by hand": texture units, secondary colour, fog coordinates, window position)
# are not generated and must be merged back by hand after a regeneration.
TRACE = "org.kylebeep.legacyconnector.client.renderoracle.RenderTrace"
TRACED = {"GL11": {"glClearColor", "glClearDepth", "glCullFace", "glFrontFace", "glScissor", "glLineWidth", "glTexEnvi", "glTexEnvf",
                   "glViewport", "glLogicOp", "glColorMaterial"},
          "GL13": {"glActiveTexture", "glMultiTexCoord2f"},
          "GL14": {"glBlendColor", "glBlendEquation", "glBlendFuncSeparate"},
          "GL30": {"glBindFramebuffer"}}
# Calls that change what batched legacy geometry is drawn under: what was batched is drawn first, under the state it was batched with
# (found by the render oracle). A legacy bind of framebuffer 0 means the window, which is the main target here.
FLUSH = "org.kylebeep.legacyconnector.v1_7_10.client.RenderContext"
CUSTOM = {("GL11", "glCullFace"): f"{FLUSH}.mcc$cullFace(p0);",
          ("GL11", "glFrontFace"): f"{FLUSH}.mcc$frontFace(p0);",
          ("GL11", "glViewport"): f"{FLUSH}.mcc$beforeTargetChange();\n            org.lwjgl.opengl.GL11.glViewport(p0, p1, p2, p3);",
          ("GL14", "glBlendColor"): f"{FLUSH}.mcc$beforeGlChange(0x8009);\n            org.lwjgl.opengl.GL14.glBlendColor(p0, p1, p2, p3);",
          ("GL14", "glBlendEquation"): f"{FLUSH}.mcc$beforeGlChange(0x8009);\n            org.lwjgl.opengl.GL14.glBlendEquation(p0);",
          # a legacy framebuffer's depthBuffer is a texture today
          ("GL30", "glBindRenderbuffer"): "org.kylebeep.legacyconnector.client.SharedDepth.bind(p0, p1);",
          ("GL30", "glFramebufferRenderbuffer"): "org.kylebeep.legacyconnector.client.SharedDepth.attach(p0, p1, p2, p3);",
          # depth and stencil between formats the driver refuses to blit
          ("GL30", "glBlitFramebuffer"): f"{FLUSH}.mcc$beforeTargetChange();\n            org.kylebeep.legacyconnector.client.WorldLastDepth.using();\n"
                                         "            org.kylebeep.legacyconnector.client.DepthBlits.blit(p0, p1, p2, p3, p4, p5, p6, p7, p8, p9);",
          ("GL30", "glBindFramebuffer"): "legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.func_153171_g(p0, p1);"}
# glBegin geometry that gives its texture coordinates per unit: unit 0's are the ones the emulated immediate mode draws with (glTexCoord2*)
UNIT0_COORDS = {f"glMultiTexCoord2{t}": f"glTexCoord2{t}" for t in "fdis"}
UNGUARDED = {("GL30", "glBindFramebuffer")}
# Calls that read what has been drawn (pixels, a texture, a framebuffer): the geometry batched so far is drawn first, or the read misses
# it (The Betweenlands' depth copy for its god rays, glCopyTexImage2D of GL_DEPTH_COMPONENT right after its sky clip plane).
READS = re.compile(r"gl(ReadPixels|ReadnPixels|GetTexImage|GetnTexImage|GetCompressedTexImage|GetnCompressedTexImage|CopyTex(Sub)?Image[123]D|"
                   r"BlitFramebuffer|CopyBufferSubData|GetBufferSubData|CopyImageSubData)$")
# What draws, clears or reads back a framebuffer: a RenderWorldLastEvent handler that does it gets the depth it was drawn against in 1.7.10 to 1.14.4
DEPTH = re.compile(r"gl(ReadPixels|ReadnPixels|CopyTex(Sub)?Image[123]D|BlitFramebuffer|Draw(Range)?(Arrays|Elements)\w*|MultiDraw\w+|ClearBuffer\w+|Clear)$")
# A copy of the framebuffer into a texture goes through glPixelTransfer while a mod has set it: the arguments of PixelDraws.copyTexture
COPY = {"glCopyTexImage1D": "1, true, p0, p1, p2, 0, 0, 0, p3, p4, p5, 1, p6",
        "glCopyTexImage2D": "2, true, p0, p1, p2, 0, 0, 0, p3, p4, p5, p6, p7",
        "glCopyTexSubImage1D": "1, false, p0, p1, 0, p2, 0, 0, p3, p4, p5, 1, 0",
        "glCopyTexSubImage2D": "2, false, p0, p1, 0, p2, p3, 0, p4, p5, p6, p7, 0",
        "glCopyTexSubImage3D": "3, false, p0, p1, 0, p2, p3, p4, p5, p6, p7, p8, 0"}
# What reads or changes the bound texture itself: a legacy bind by name only lives in the render context, so it is made real first. The names GL11 (the
# shim) hides bind there: they are also replayed into a texture bound by the replay (PendingTextures).
BOUND = re.compile(r"gl(GetTexImage|GetTexLevelParameter\w+|GetTexParameter\w+|TexParameter\w+v|TexImage2D|TexSubImage2D|GenerateMipmap)$")
BINDS_ITSELF = {("glTexImage2D", "java.nio.ByteBuffer"), ("glTexImage2D", "java.nio.IntBuffer"),
                ("glTexSubImage2D", "java.nio.ByteBuffer"), ("glTexSubImage2D", "java.nio.IntBuffer")}
BIND = f"{FLUSH}.mcc$bindForGl(p0);"
USING = "org.kylebeep.legacyconnector.client.WorldLastDepth.using();"
DEFAULT = {"void": None, "int": "0", "long": "0L", "float": "0F", "double": "0D", "boolean": "false", "short": "(short) 0", "byte": "(byte) 0"}
lines = []
seen = set()
for line in out.splitlines():
    m = re.match(r"\s*public static (?:native )?(\S+) (gl[A-Za-z0-9_]+)\((.*)\);", line)
    if not m:
        continue
    ret, name, params = m.groups()
    ptypes = [p.strip() for p in params.split(",")] if params.strip() else []
    key = (name, tuple(ptypes))
    if key in seen:
        continue
    seen.add(key)
    decl = ", ".join(f"{t} p{i}" for i, t in enumerate(ptypes))
    call = ", ".join(f"p{i}" for i in range(len(ptypes)))
    bound = BOUND.match(name) and (name, ptypes[-1]) not in BINDS_ITSELF
    if name in UNIT0_COORDS and len(ptypes) == 3:
        body = f"        if (p0 == GL_TEXTURE0) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.{UNIT0_COORDS[name]}(p1, p2);"
    elif COMPAT_ONLY.match(name):
        d = DEFAULT.get(ret, "null")
        body = "        // not in the core profile"
        if ret != "void":
            body += f"\n        return {d};"
    elif ret == "void" and (cls, name) in UNGUARDED:
        body = "        " + CUSTOM[(cls, name)]  # checks the thread itself
    elif ret == "void" and (cls, name) in CUSTOM:
        body = "        if (RenderSystem.isOnRenderThread()) {\n            " + CUSTOM[(cls, name)] + "\n        }"
    elif ret == "void" and READS.match(name):
        body = f"        if (RenderSystem.isOnRenderThread()) {{\n            {FLUSH}.mcc$beforeTargetChange();\n"
        body += f"            {USING}\n" if DEPTH.match(name) else ""
        body += f"            {BIND}\n" if bound else ""
        copied = f"if (!org.kylebeep.legacyconnector.v1_7_10.client.PixelDraws.copyTexture({COPY[name]})) " if name in COPY else ""
        body += f"            {copied}org.lwjgl.opengl.{cls}.{name}({call});\n        }}"
    elif ret == "void" and DEPTH.match(name):
        body = f"        if (RenderSystem.isOnRenderThread()) {{\n            {USING}\n            org.lwjgl.opengl.{cls}.{name}({call});\n        }}"
    elif ret == "void" and bound:
        body = f"        if (RenderSystem.isOnRenderThread()) {{\n            {BIND}\n            org.lwjgl.opengl.{cls}.{name}({call});\n        }}"
    elif bound:
        body = f"        if (!RenderSystem.isOnRenderThread()) return {DEFAULT.get(ret, 'null')};\n        {BIND}\n        return org.lwjgl.opengl.{cls}.{name}({call});"
    elif ret == "void":
        body = f"        if (RenderSystem.isOnRenderThread()) org.lwjgl.opengl.{cls}.{name}({call});"
    else:
        d = DEFAULT.get(ret, "null")
        body = f"        return RenderSystem.isOnRenderThread() ? org.lwjgl.opengl.{cls}.{name}({call}) : {d};"
    if ret == "void" and name in TRACED.get(cls, ()):
        args = "".join(f", p{i}" for i in range(len(ptypes)))
        body = f'        if ({TRACE}.on) {TRACE}.op("{cls}.{name}"{args});\n' + body
    lines.append(f"    public static {ret} {name}({decl}) {{\n{body}\n    }}\n")
print("// GENERATED by tools/gen_gl_guard.py; do not edit.")
print("package legacyconnector.v1_7_10.org.lwjgl.opengl;")
print()
print("import com.mojang.blaze3d.systems.RenderSystem;")
print()
print(f"/** Every {cls} function, a no-op off the render thread (see tools/gen_gl_guard.py). */")
print(f"public class {name_out} extends org.lwjgl.opengl.{cls} {{")
print(f"    protected {name_out}() {{")
print("    }")
print()
print("\n".join(lines))
print("}")
